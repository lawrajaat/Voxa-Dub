import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { URL } from "node:url";
import { jobManager } from "./jobs.ts";
import { verifyFFmpeg } from "./ffmpeg.ts";
import { TargetLanguage } from "./types.ts";

const HOST = process.env.HOST || "127.0.0.1";
const PORT = parseInt(process.env.PORT || "8787", 10);

/**
 * Checks if local Ollama daemon is reachable on 127.0.0.1:11434.
 */
async function checkOllama(): Promise<boolean> {
  return new Promise((resolve) => {
    const req = http.get("http://127.0.0.1:11434/api/tags", { timeout: 1500 }, (res) => {
      resolve(res.statusCode === 200);
    });
    req.on("error", () => resolve(false));
    req.on("timeout", () => {
      req.destroy();
      resolve(false);
    });
  });
}

/**
 * Parses JSON request bodies with a 1MB payload limit.
 */
async function parseJsonBody<T>(req: http.IncomingMessage): Promise<T> {
  return new Promise((resolve, reject) => {
    let raw = "";
    req.on("data", (chunk) => {
      raw += chunk.toString();
      if (raw.length > 1024 * 1024) {
        reject(new Error("Request body exceeds limit"));
      }
    });
    req.on("end", () => {
      try {
        resolve(raw ? JSON.parse(raw) : ({} as T));
      } catch (err) {
        reject(new Error("Invalid JSON payload"));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res: http.ServerResponse, statusCode: number, data: unknown): void {
  const json = JSON.stringify(data);
  res.writeHead(statusCode, {
    "Content-Type": "application/json",
    "Content-Length": Buffer.byteLength(json),
    "Access-Control-Allow-Origin": "http://127.0.0.1:5173",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type"
  });
  res.end(json);
}

const server = http.createServer(async (req, res) => {
  // Enforce localhost-only access for security
  const clientIp = req.socket.remoteAddress;
  if (clientIp !== "127.0.0.1" && clientIp !== "::1" && clientIp !== "::ffff:127.0.0.1") {
    res.writeHead(403);
    res.end("Forbidden: Access restricted to localhost only.");
    return;
  }

  // Handle CORS preflight
  if (req.method === "OPTIONS") {
    res.writeHead(204, {
      "Access-Control-Allow-Origin": "http://127.0.0.1:5173",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type"
    });
    res.end();
    return;
  }

  const parsedUrl = new URL(req.url || "/", `http://${HOST}:${PORT}`);
  const pathname = parsedUrl.pathname;
  const method = req.method;

  try {
    // Health & dependency status probe
    if (pathname === "/api/health" && method === "GET") {
      const [ffmpegOk, ollamaOk] = await Promise.all([verifyFFmpeg(), checkOllama()]);
      sendJson(res, 200, {
        status: "ok",
        ffmpeg: ffmpegOk,
        ollama: ollamaOk,
        mode: "offline"
      });
      return;
    }

    // List active / resumable jobs
    if (pathname === "/api/jobs" && method === "GET") {
      const active = jobManager.getActiveJobs();
      sendJson(res, 200, active);
      return;
    }

    // Submit new dubbing job
    if (pathname === "/api/jobs" && method === "POST") {
      const body = await parseJsonBody<{ inputPath?: string; targetLang?: TargetLanguage }>(req);
      if (!body.inputPath) {
        sendJson(res, 400, { error: "Missing required parameter 'inputPath'" });
        return;
      }
      const lang = body.targetLang || "bn";
      const record = jobManager.createJob(body.inputPath, lang);

      // Start asynchronous dubbing pipeline in background
      jobManager.startJob(record.id).catch((err) => {
        console.error(`[Server] Pipeline failure on job ${record.id}:`, err.message);
      });

      sendJson(res, 201, { jobId: record.id, status: record.status });
      return;
    }

    // Job detail status
    const matchJob = pathname.match(/^\/api\/jobs\/([a-zA-Z0-9-]+)$/);
    if (matchJob && method === "GET") {
      const jobId = matchJob[1];
      const job = jobManager.getJob(jobId);
      if (!job) {
        sendJson(res, 404, { error: "Job not found" });
        return;
      }
      sendJson(res, 200, job);
      return;
    }

    // Server-Sent Events (SSE) progress stream
    const matchEvents = pathname.match(/^\/api\/jobs\/([a-zA-Z0-9-]+)\/events$/);
    if (matchEvents && method === "GET") {
      const jobId = matchEvents[1];
      const job = jobManager.getJob(jobId);
      if (!job) {
        sendJson(res, 404, { error: "Job not found" });
        return;
      }

      res.writeHead(200, {
        "Content-Type": "text/event-stream",
        "Cache-Control": "no-cache",
        "Connection": "keep-alive",
        "Access-Control-Allow-Origin": "http://127.0.0.1:5173"
      });
      res.write("\n");

      // Send initial state immediately
      res.write(`data: ${JSON.stringify({
        jobId: job.id,
        progress: job.progress,
        step: job.step,
        stepName: job.stepName,
        message: `Current status: ${job.status}`,
        transcript: job.transcript,
        outputPath: job.outputPath
      })}\n\n`);

      const unsubscribe = jobManager.subscribe(jobId, (event) => {
        res.write(`data: ${JSON.stringify(event)}\n\n`);
      });

      req.on("close", () => {
        unsubscribe();
      });
      return;
    }

    // Save job and trigger background worker
    const matchSave = pathname.match(/^\/api\/jobs\/([a-zA-Z0-9-]+)\/save$/);
    if (matchSave && method === "POST") {
      const jobId = matchSave[1];
      const response = await jobManager.saveJob(jobId);
      sendJson(res, 200, response);
      return;
    }

    // Discard job
    const matchDiscard = pathname.match(/^\/api\/jobs\/([a-zA-Z0-9-]+)\/discard$/);
    if (matchDiscard && method === "POST") {
      const jobId = matchDiscard[1];
      await jobManager.discardJob(jobId);
      sendJson(res, 200, { jobId, status: "discarded" });
      return;
    }

    // Stream rendered output video
    const matchOutput = pathname.match(/^\/api\/output\/([a-zA-Z0-9-]+)$/);
    if (matchOutput && method === "GET") {
      const jobId = matchOutput[1];
      const job = jobManager.getJob(jobId);
      if (!job || !job.outputPath || !fs.existsSync(job.outputPath)) {
        sendJson(res, 404, { error: "Output file not ready or missing" });
        return;
      }

      const stat = fs.statSync(job.outputPath);
      const range = req.headers.range;

      if (range) {
        const parts = range.replace(/bytes=/, "").split("-");
        const start = parseInt(parts[0], 10);
        const end = parts[1] ? parseInt(parts[1], 10) : stat.size - 1;
        const chunksize = end - start + 1;
        const fileStream = fs.createReadStream(job.outputPath, { start, end });

        res.writeHead(206, {
          "Content-Range": `bytes ${start}-${end}/${stat.size}`,
          "Accept-Ranges": "bytes",
          "Content-Length": chunksize,
          "Content-Type": "video/mp4",
          "Access-Control-Allow-Origin": "http://127.0.0.1:5173"
        });
        fileStream.pipe(res);
      } else {
        res.writeHead(200, {
          "Content-Length": stat.size,
          "Content-Type": "video/mp4",
          "Access-Control-Allow-Origin": "http://127.0.0.1:5173"
        });
        fs.createReadStream(job.outputPath).pipe(res);
      }
      return;
    }

    sendJson(res, 404, { error: "Endpoint not found" });
  } catch (err: any) {
    console.error("[Server Error]", err);
    sendJson(res, 500, { error: err.message || "Internal server error" });
  }
});

server.listen(PORT, HOST, () => {
  console.log(`[VoxaDub Server] Bound strictly to http://${HOST}:${PORT}`);
  console.log("[VoxaDub Server] 100% offline local AI dubbing pipeline ready.");
});
