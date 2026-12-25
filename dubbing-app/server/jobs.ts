import { spawn } from "node:child_process";
import crypto from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { sanitizePath } from "./ffmpeg.ts";
import {
  JobRecord,
  JobsDatabase,
  ProgressEvent,
  SaveJobResponse,
  TargetLanguage
} from "./types.ts";
import { VoxaRunner } from "./voxa.ts";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const STATE_FILE = path.resolve(
  process.env.JOBS_STORE || path.join(__dirname, "state", "jobs.json")
);
const DATA_DIR = path.resolve(
  (process.env.DATA_DIR || path.join(os.homedir(), ".dubbing-app")).replace("~", os.homedir())
);
const FINAL_OUTPUT_DIR = path.resolve(
  (process.env.OUTPUT_DIR || path.join(DATA_DIR, "output")).replace("~", os.homedir())
);
const WORK_CHECKPOINT_DIR = path.resolve(
  (process.env.TEMP_DIR || path.join(DATA_DIR, "tmp")).replace("~", os.homedir())
);

export class JobManager {
  private db: JobsDatabase = { jobs: {} };
  private listeners: Map<string, Set<(event: ProgressEvent) => void>> = new Map();
  private runners: Map<string, VoxaRunner> = new Map();
  private recentSubmissions: Map<string, number> = new Map();

  constructor() {
    this.ensureDirectories();
    this.loadState();
    this.recoverInterruptedJobs();
  }

  private ensureDirectories(): void {
    fs.mkdirSync(path.dirname(STATE_FILE), { recursive: true });
    fs.mkdirSync(FINAL_OUTPUT_DIR, { recursive: true, mode: 0o700 });
    fs.mkdirSync(WORK_CHECKPOINT_DIR, { recursive: true, mode: 0o700 });
  }

  /**
   * Loads persisted jobs from server/state/jobs.json.
   */
  private loadState(): void {
    try {
      if (fs.existsSync(STATE_FILE)) {
        const raw = fs.readFileSync(STATE_FILE, "utf-8");
        this.db = JSON.parse(raw);
      } else {
        this.persistState();
      }
    } catch (err) {
      console.error("[JobManager] Failed to load jobs.json, starting with fresh store:", err);
      this.db = { jobs: {} };
    }
  }

  /**
   * Atomic file persistence using temp file + rename to prevent corruption.
   */
  public persistState(): void {
    const tmpFile = `${STATE_FILE}.${Date.now()}.tmp`;
    try {
      fs.writeFileSync(tmpFile, JSON.stringify(this.db, null, 2), "utf-8");
      fs.renameSync(tmpFile, STATE_FILE);
    } catch (err) {
      console.error("[JobManager] Atomic state write failed:", err);
      if (fs.existsSync(tmpFile)) {
        try { fs.unlinkSync(tmpFile); } catch {}
      }
    }
  }

  /**
   * Detects and recovers jobs interrupted by server restart.
   */
  private recoverInterruptedJobs(): void {
    let modified = false;
    for (const job of Object.values(this.db.jobs)) {
      if (job.status === "running" || job.status === "queued") {
        console.log(`[JobManager] Recovering interrupted job ${job.id} at checkpoint ${job.checkpointDir}`);
        job.status = "queued";
        job.stepName = "Queued for resume from checkpoint";
        modified = true;
      }
    }
    if (modified) {
      this.persistState();
    }
  }

  /**
   * Enforces 60-second duplicate submission window.
   */
  private checkDeduplication(inputPath: string): void {
    const hash = crypto.createHash("sha256").update(inputPath).digest("hex");
    const now = Date.now();
    const lastSeen = this.recentSubmissions.get(hash);

    if (lastSeen && now - lastSeen < 60_000) {
      throw new Error("Duplicate job detected for this file. Please wait 60s or discard previous job.");
    }
    this.recentSubmissions.set(hash, now);
  }

  public createJob(inputPath: string, targetLang: TargetLanguage = "bn"): JobRecord {
    const safeInput = sanitizePath(inputPath);
    this.checkDeduplication(safeInput);

    const id = crypto.randomUUID();
    const filename = path.basename(safeInput);
    const checkpointDir = path.join(WORK_CHECKPOINT_DIR, `${id}_work`);
    const outputPath = path.join(FINAL_OUTPUT_DIR, `${id}.mp4`);

    const now = new Date().toISOString();
    const record: JobRecord = {
      id,
      inputPath: safeInput,
      filename,
      targetLang,
      status: "queued",
      progress: 0,
      step: 0,
      stepName: "Queued",
      transcript: "",
      translatedTranscript: "",
      outputPath,
      error: null,
      createdAt: now,
      updatedAt: now,
      checkpointDir
    };

    this.db.jobs[id] = record;
    this.persistState();
    return record;
  }

  public getJob(id: string): JobRecord | undefined {
    return this.db.jobs[id];
  }

  public getActiveJobs(): JobRecord[] {
    return Object.values(this.db.jobs).filter(
      (j) => j.status === "running" || j.status === "queued" || j.status === "saved"
    );
  }

  public subscribe(jobId: string, listener: (event: ProgressEvent) => void): () => void {
    if (!this.listeners.has(jobId)) {
      this.listeners.set(jobId, new Set());
    }
    this.listeners.get(jobId)!.add(listener);

    return () => {
      const set = this.listeners.get(jobId);
      if (set) {
        set.delete(listener);
        if (set.size === 0) {
          this.listeners.delete(jobId);
        }
      }
    };
  }

  private emitEvent(jobId: string, event: ProgressEvent): void {
    const job = this.db.jobs[jobId];
    if (job) {
      job.progress = event.progress;
      job.step = event.step;
      job.stepName = event.stepName;
      if (event.transcript) {
        job.transcript = event.transcript;
      }
      job.updatedAt = new Date().toISOString();
      this.persistState();
    }

    const set = this.listeners.get(jobId);
    if (set) {
      for (const listener of set) {
        listener(event);
      }
    }
  }

  public async startJob(jobId: string): Promise<void> {
    const job = this.db.jobs[jobId];
    if (!job) {
      throw new Error(`Job not found: ${jobId}`);
    }

    job.status = "running";
    job.updatedAt = new Date().toISOString();
    this.persistState();

    const runner = new VoxaRunner();
    this.runners.set(jobId, runner);

    try {
      const result = await runner.run({
        jobId,
        inputPath: job.inputPath,
        targetLang: job.targetLang,
        checkpointDir: job.checkpointDir,
        outputDir: FINAL_OUTPUT_DIR,
        onProgress: (event) => this.emitEvent(jobId, event)
      });

      job.status = "completed";
      job.progress = 100;
      job.step = 5;
      job.stepName = "Completed";
      job.outputPath = result.outputPath;
      job.transcript = result.transcript;
      job.translatedTranscript = result.translatedTranscript;
      job.updatedAt = new Date().toISOString();
      this.persistState();
    } catch (err: any) {
      job.status = "error";
      job.error = err.message || "Dubbing process failed";
      job.updatedAt = new Date().toISOString();
      this.persistState();
      this.emitEvent(jobId, {
        jobId,
        progress: job.progress,
        step: job.step,
        stepName: "Error",
        message: job.error!
      });
      throw err;
    } finally {
      this.runners.delete(jobId);
    }
  }

  /**
   * Spawns detached background worker that continues work or moves final files,
   * surviving UI and server restarts.
   */
  public async saveJob(jobId: string): Promise<SaveJobResponse> {
    const job = this.db.jobs[jobId];
    if (!job) {
      throw new Error(`Job ${jobId} not found`);
    }

    job.status = "saved";
    job.stepName = "Saved to background";
    job.updatedAt = new Date().toISOString();
    this.persistState();

    // Spawn detached worker process
    const workerScript = path.resolve(__dirname, "worker.ts");
    const child = spawn(
      process.execPath,
      ["--loader", "tsx", workerScript, jobId],
      {
        detached: true,
        stdio: "ignore",
        env: { ...process.env, BACKGROUND_JOB_ID: jobId }
      }
    );

    // Unreference so parent server process can restart independently
    child.unref();

    return {
      jobId,
      status: "saving",
      background: true
    };
  }

  public async discardJob(jobId: string): Promise<void> {
    const job = this.db.jobs[jobId];
    if (!job) {
      throw new Error(`Job ${jobId} not found`);
    }

    const runner = this.runners.get(jobId);
    if (runner) {
      runner.cancel();
      this.runners.delete(jobId);
    }

    job.status = "discarded";
    job.stepName = "Discarded";
    job.updatedAt = new Date().toISOString();
    this.persistState();

    // Clean up temporary checkpoint directory if desired
    if (fs.existsSync(job.checkpointDir)) {
      try {
        fs.rmSync(job.checkpointDir, { recursive: true, force: true });
      } catch {}
    }
  }
}

export const jobManager = new JobManager();
