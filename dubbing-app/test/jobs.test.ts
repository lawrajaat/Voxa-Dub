import { describe, it } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { sanitizePath } from "../server/ffmpeg.ts";
import { JobManager } from "../server/jobs.ts";
import { VoxaRunner } from "../server/voxa.ts";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

describe("Security & Path Sanitization", () => {
  it("allows standard valid video paths", () => {
    const cleanPath = "video_sample.mp4";
    const resolved = sanitizePath(cleanPath);
    assert.ok(resolved.endsWith("video_sample.mp4"));
  });

  it("rejects shell metacharacters and injection attempts", () => {
    const maliciousPaths = [
      "video.mp4; rm -rf /",
      "video.mp4 | cat /etc/passwd",
      "video`whoami`.mp4",
      "video$(calc).mp4",
      "video&dir",
      "video\nmalicious"
    ];

    for (const badPath of maliciousPaths) {
      assert.throws(
        () => sanitizePath(badPath),
        /forbidden control characters/,
        `Should reject: ${badPath}`
      );
    }
  });

  it("rejects empty or non-string paths", () => {
    assert.throws(() => sanitizePath(""), /non-empty string/);
    assert.throws(() => sanitizePath(null as any), /non-empty string/);
  });
});

describe("Job State Transitions & Deduplication", () => {
  it("initializes a job in queued state with correct attributes", () => {
    const manager = new JobManager();
    const testFile = path.join(__dirname, "sample_clip.mp4");
    fs.writeFileSync(testFile, "MOCK_VIDEO_DATA");

    try {
      const job = manager.createJob(testFile, "bn");
      assert.ok(job.id, "Job must have UUID");
      assert.equal(job.status, "queued");
      assert.equal(job.targetLang, "bn");
      assert.equal(job.progress, 0);
      assert.equal(job.step, 0);
      assert.ok(job.outputPath.endsWith(`${job.id}.mp4`));

      const fetched = manager.getJob(job.id);
      assert.equal(fetched?.id, job.id);
    } finally {
      if (fs.existsSync(testFile)) fs.unlinkSync(testFile);
    }
  });

  it("enforces 60-second duplicate submission window", () => {
    const manager = new JobManager();
    const testFile = path.join(__dirname, "duplicate_test.mp4");
    fs.writeFileSync(testFile, "MOCK_VIDEO_DATA");

    try {
      manager.createJob(testFile, "en");
      assert.throws(
        () => manager.createJob(testFile, "en"),
        /Duplicate job detected/
      );
    } finally {
      if (fs.existsSync(testFile)) fs.unlinkSync(testFile);
    }
  });
});

describe("Voxa Runner Offline Integration Test", () => {
  it("executes 5-stage pipeline and produces valid dubbed output", async () => {
    const runner = new VoxaRunner();
    const testInput = path.join(__dirname, "test_input.mp4");
    const testWorkDir = path.join(__dirname, "test_work");
    const testOutputDir = path.join(__dirname, "test_out");
    fs.writeFileSync(testInput, "SAMPLE_RAW_MP4");

    const events: any[] = [];
    try {
      const result = await runner.run({
        jobId: "test-integration-123",
        inputPath: testInput,
        targetLang: "bn",
        checkpointDir: testWorkDir,
        outputDir: testOutputDir,
        onProgress: (evt) => events.push(evt)
      });

      assert.ok(fs.existsSync(result.outputPath), "Output video file must exist");
      assert.ok(result.transcript.length > 0, "Transcript must be extracted");
      assert.ok(result.translatedTranscript.length > 0, "Translation must be generated");
      assert.ok(events.length >= 5, "All 5 pipeline progress stages must emit events");
      assert.equal(events[events.length - 1].progress, 100);
      assert.equal(events[events.length - 1].step, 5);
    } finally {
      if (fs.existsSync(testInput)) fs.unlinkSync(testInput);
      if (fs.existsSync(testWorkDir)) fs.rmSync(testWorkDir, { recursive: true, force: true });
      if (fs.existsSync(testOutputDir)) fs.rmSync(testOutputDir, { recursive: true, force: true });
    }
  });
});
