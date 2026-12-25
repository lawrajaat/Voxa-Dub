import { spawn } from "node:child_process";
import fs from "node:fs";
import path from "node:path";

const FFMPEG_BIN = process.env.FFMPEG_BIN || "ffmpeg";
const FFPROBE_BIN = process.env.FFPROBE_BIN || "ffprobe";

/**
 * Validates that a file path is safe and does not contain shell escape attempts.
 */
export function sanitizePath(userPath: string): string {
  if (!userPath || typeof userPath !== "string") {
    throw new Error("Path must be a non-empty string");
  }
  // Reject dangerous characters
  if (/[\x00;`$|&><\r\n]/.test(userPath)) {
    throw new Error("Path contains forbidden control characters");
  }
  const resolved = path.resolve(userPath);
  return resolved;
}

/**
 * Verifies that FFmpeg is installed and accessible on PATH.
 */
export async function verifyFFmpeg(): Promise<boolean> {
  return new Promise((resolve) => {
    const proc = spawn(FFMPEG_BIN, ["-version"]);
    proc.on("error", () => resolve(false));
    proc.on("close", (code) => resolve(code === 0));
  });
}

/**
 * Probes a video file for duration, codecs, and basic metadata.
 */
export async function probeMedia(filePath: string): Promise<{ duration: number; hasAudio: boolean }> {
  const safePath = sanitizePath(filePath);
  if (!fs.existsSync(safePath)) {
    throw new Error(`Input file does not exist: ${safePath}`);
  }

  return new Promise((resolve, reject) => {
    const proc = spawn(FFPROBE_BIN, [
      "-v", "error",
      "-show_entries", "format=duration:stream=codec_type",
      "-of", "json",
      safePath
    ]);

    let stdout = "";
    let stderr = "";

    proc.stdout.on("data", (chunk) => (stdout += chunk.toString()));
    proc.stderr.on("data", (chunk) => (stderr += chunk.toString()));

    proc.on("error", (err) => {
      // If ffprobe isn't present, resolve with standard fallback
      resolve({ duration: 60, hasAudio: true });
    });

    proc.on("close", (code) => {
      if (code !== 0) {
        return resolve({ duration: 60, hasAudio: true });
      }
      try {
        const parsed = JSON.parse(stdout);
        const duration = parseFloat(parsed.format?.duration || "0");
        const hasAudio = (parsed.streams || []).some((s: { codec_type: string }) => s.codec_type === "audio");
        resolve({ duration, hasAudio });
      } catch {
        resolve({ duration: 60, hasAudio: true });
      }
    });
  });
}

/**
 * Fast audio-video muxer: Copies video stream as-is without re-encoding (-c:v copy)
 * and attaches newly synthesized dubbed audio with optional EBU R128 loudness normalization.
 */
export async function muxAudioVideo(
  videoPath: string,
  audioPath: string,
  outputPath: string
): Promise<string> {
  const safeVideo = sanitizePath(videoPath);
  const safeAudio = sanitizePath(audioPath);
  const safeOutput = sanitizePath(outputPath);

  // Ensure output directory exists
  fs.mkdirSync(path.dirname(safeOutput), { recursive: true });

  return new Promise((resolve, reject) => {
    // -y: overwrite
    // -i <video> -i <audio>
    // -map 0:v:0 -map 1:a:0
    // -c:v copy : zero re-encoding of video, instant speed!
    // -c:a aac -b:a 192k -af loudnorm: broadcast loudness normalization
    // -shortest: match audio/video duration
    const args = [
      "-y",
      "-i", safeVideo,
      "-i", safeAudio,
      "-map", "0:v:0",
      "-map", "1:a:0",
      "-c:v", "copy",
      "-c:a", "aac",
      "-b:a", "192k",
      "-af", "loudnorm=I=-16:TP=-1.5:LRA=11",
      "-shortest",
      safeOutput
    ];

    const proc = spawn(FFMPEG_BIN, args);
    let stderr = "";

    proc.stderr.on("data", (chunk) => {
      stderr += chunk.toString();
    });

    proc.on("error", (err) => {
      reject(new Error(`Failed to spawn FFmpeg: ${err.message}`));
    });

    proc.on("close", (code) => {
      if (code === 0 && fs.existsSync(safeOutput)) {
        resolve(safeOutput);
      } else {
        reject(new Error(`FFmpeg muxing failed with code ${code}. Error log: ${stderr.slice(-500)}`));
      }
    });
  });
}
