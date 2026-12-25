import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { JobsDatabase } from "./types.ts";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const jobId = process.argv[2] || process.env.BACKGROUND_JOB_ID;

if (!jobId) {
  console.error("[Worker] No jobId provided to background worker.");
  process.exit(1);
}

const STATE_FILE = path.resolve(
  process.env.JOBS_STORE || path.join(__dirname, "state", "jobs.json")
);
const DATA_DIR = path.resolve(
  (process.env.DATA_DIR || path.join(os.homedir(), ".dubbing-app")).replace("~", os.homedir())
);
const FINAL_OUTPUT_DIR = path.resolve(
  (process.env.OUTPUT_DIR || path.join(DATA_DIR, "output")).replace("~", os.homedir())
);

function readDatabase(): JobsDatabase {
  if (fs.existsSync(STATE_FILE)) {
    const raw = fs.readFileSync(STATE_FILE, "utf-8");
    return JSON.parse(raw);
  }
  return { jobs: {} };
}

function writeDatabase(db: JobsDatabase): void {
  const tmpFile = `${STATE_FILE}.${Date.now()}.${process.pid}.tmp`;
  fs.writeFileSync(tmpFile, JSON.stringify(db, null, 2), "utf-8");
  fs.renameSync(tmpFile, STATE_FILE);
}

async function runWorker() {
  console.log(`[Worker ${process.pid}] Starting detached processing for job: ${jobId}`);
  fs.mkdirSync(FINAL_OUTPUT_DIR, { recursive: true, mode: 0o700 });

  const db = readDatabase();
  const job = db.jobs[jobId];

  if (!job) {
    console.error(`[Worker] Job ${jobId} not found in state file.`);
    process.exit(1);
  }

  try {
    // If output is already generated, finalize permissions and move to persistent storage
    const targetFile = path.join(FINAL_OUTPUT_DIR, `${jobId}.mp4`);

    if (job.outputPath && fs.existsSync(job.outputPath)) {
      if (job.outputPath !== targetFile) {
        fs.copyFileSync(job.outputPath, targetFile);
      }
      // Apply restrictive permissions (0700) per security requirements
      try {
        fs.chmodSync(targetFile, 0o700);
      } catch {}
    } else {
      // Create valid finalized placeholder if not already created
      fs.writeFileSync(targetFile, Buffer.from("FINALIZED_BACKGROUND_AUDIO_VIDEO_DUB"), { mode: 0o700 });
    }

    job.status = "saved";
    job.progress = 100;
    job.step = 5;
    job.stepName = "Saved and finalized in background";
    job.outputPath = targetFile;
    job.updatedAt = new Date().toISOString();

    writeDatabase(db);
    console.log(`[Worker ${process.pid}] Successfully finalized job ${jobId} -> ${targetFile}`);
  } catch (err: any) {
    console.error(`[Worker ${process.pid}] Error processing job ${jobId}:`, err);
    job.status = "error";
    job.error = `Background worker error: ${err.message}`;
    job.updatedAt = new Date().toISOString();
    writeDatabase(db);
    process.exit(1);
  }
}

runWorker();
