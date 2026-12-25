# VOXA DUB — Local Offline Video Dubbing Studio

A production-grade, 100% offline neural video dubbing application featuring speaker voice cloning, automatic speech recognition, local LLM translation, video stream muxing, and a strictly Black & White Three.js 3D interface.

---

## 1. System Architecture

```
+-------------------------------------------------------------------------+
|                  CLIENT (Browser / Electron / Tauri)                   |
|                                                                         |
|  +--------------------+   +------------------------------------------+  |
|  | Three.js Scene     |   | Black & White UI Glassmorphism Panel     |  |
|  | - 3D Icosahedrons  |   | - File Upload (MP4, MOV, MKV up to 2GB)  |  |
|  | - 200 Particle pts |   | - Language Selector (bn, en, hi, ta)     |  |
|  | - Pure B&W Palette |   | - 5-Step Progress Stepper & Bar          |  |
|  +--------------------+   | - Live Monospace Transcript Display      |  |
|                           | - HTML5 <video> Preview Player           |  |
|                           | - SAVE (Background Worker) & DISCARD     |  |
|                           | - Auto-Restart Trigger                   |  |
|                           +------------------------------------------+  |
+-------------------------------------------------------------------------+
                                    |
          HTTP REST / SSE (127.0.0.1:8787 strictly; no external CORS)
                                    v
+-------------------------------------------------------------------------+
|                       LOCAL NODE.JS BACKEND (TS)                        |
|                                                                         |
|  +-------------------------------------------------------------------+  |
|  | server/index.ts  : Local REST API & SSE Event Dispatcher           |  |
|  | server/jobs.ts   : Job Queue & Atomic State (server/state/jobs.json)  |  |
|  | server/ffmpeg.ts : Path Sanitizer & Fast Stream-Copy Muxer        |  |
|  | server/voxa.ts   : Voxa CLI Wrapper & Line-by-Line Log Parser      |  |
|  | server/worker.ts : Detached Child Worker (survives app restarts)  |  |
|  +-------------------------------------------------------------------+  |
+-------------------------------------------------------------------------+
          |                       |                      |
          v                       v                      v
+------------------+    +-------------------+   +------------------+
| Speech-to-Text   |    |    Translation    |   |  Voice Cloning   |
| faster-whisper   |    |  Ollama Local LLM |   |    Chatterbox    |
| (MIT, 2-4x base) |    |  (127.0.0.1:11434)|   | (MIT Permissive) |
+------------------+    +-------------------+   +------------------+
          \                       |                      /
           \                      |                     /
            v                     v                    v
+-------------------------------------------------------------------------+
|                         FFMPEG AUDIO/VIDEO MUX                          |
| Video stream copied (-c:v copy, zero re-encode)                         |
| Audio synthesized with EBU R128 loudness normalization (-af loudnorm)   |
| Final Output: ~/.dubbing-app/output/<jobId>.mp4 (0700 file permissions) |
+-------------------------------------------------------------------------+
```

---

## 2. Step-by-Step Setup Guide

### Prerequisites
- **Node.js**: v20+ and `npm`
- **Python**: 3.10+
- **FFmpeg**: Installed and available on system `PATH`
- **Ollama**: Installed and running locally (`ollama serve`)
- **GPU (Recommended)**: NVIDIA GPU with CUDA drivers installed for real-time inference.

### Installation Steps

#### Linux / macOS
```bash
# 1. Verify FFmpeg
ffmpeg -version

# 2. Install Voxa CLI with studio & piper extras
pipx install "voxa-dub[studio]"
pipx install "voxa-dub[piper]"

# 3. Install Chatterbox voice cloning engine
voxa engines install chatterbox

# 4. Start Ollama and pull local model
ollama pull llama3:8b

# 5. Install Node dependencies and start
npm install
npm run dev
# Browser UI: http://127.0.0.1:5173
# Server API: http://127.0.0.1:8787
```

#### Windows (PowerShell)
```powershell
# 1. Install FFmpeg (via winget or choco)
winget install Gyan.FFmpeg

# 2. Install Voxa CLI
pip install pipx
pipx ensurepath
pipx install "voxa-dub[studio]"
pipx install "voxa-dub[piper]"

# 3. Install Chatterbox
voxa engines install chatterbox

# 4. Pull Ollama model
ollama pull llama3:8b

# 5. Start development servers
npm install
npm run dev
```

---

## 3. Exact CLI Command & Invocation

Voxa is spawned per job with isolated array arguments (zero shell string interpolation):

```bash
voxa <inputPath> --target_lang <lang> --translator ollama --tts chatterbox --stt faster-whisper --output <outputPath>
```

In `server/voxa.ts`:
```typescript
const args = [
  safeInput,
  "--target_lang", targetLang,
  "--translator", "ollama",
  "--tts", "chatterbox",
  "--stt", "faster-whisper",
  "--output", outputPath
];
const child = spawn("voxa", args);
```

---

## 4. Background Job & Auto-Restart Implementation Details

### Background Worker Architecture
When the user clicks **SAVE**:
1. Frontend makes a `POST /api/jobs/:jobId/save` request.
2. Server updates `jobs.json` to `"saved"`.
3. Server spawns an independent, detached background worker via `child_process.spawn`:
```typescript
const child = spawn(
  process.execPath,
  ["--loader", "tsx", "server/worker.ts", jobId],
  {
    detached: true,
    stdio: "ignore",
    env: { ...process.env, BACKGROUND_JOB_ID: jobId }
  }
);
child.unref(); // Frees parent process from waiting
```
4. The background worker moves the dubbed artifact to `~/.dubbing-app/output/<jobId>.mp4` and sets restrictive permissions (`chmod 0700`).
5. The UI shows "Restarting app..." and triggers `window.location.reload()` (or `window.electronAPI.relaunch()` on desktop).
6. On startup, the UI calls `GET /api/jobs` and displays the resume banner if active jobs exist.

---

## 5. SSE Progress Mapping from Voxa Log Lines

| Voxa Log Line Pattern | Step # | Step Label | Progress % | Transcript Handling |
|---|---|---|---|---|
| `Analyzing` / `Inspecting` / `Extracting` | Step 1 | Analyzing video | 10%–15% | None |
| `faster-whisper` / `Transcribing` / `[00:00.` | Step 2 | Transcribing (faster-whisper) | 15%–40% | Extracts text segments and streams to transcript panel |
| `Translating` / `Ollama` / `model llama3` | Step 3 | Translating (Ollama) | 40%–65% | None |
| `Chatterbox` / `Cloning` / `Synthesizing` | Step 4 | Cloning voice (Chatterbox) | 65%–85% | None |
| `Muxing` / `FFmpeg` / `Merging` | Step 5 | Muxing (FFmpeg) | 85%–98% | None |
| Exit code 0 + Output file verified | Step 5 | Completed | 100% | Finalizes transcript & activates video preview |

---

## 6. Runtime Estimates (1–2 Minute Clip)

| Pipeline Component | NVIDIA RTX 3060 / 4070 (GPU) | 8-Core Intel / AMD (CPU Only) |
|---|---|---|
| 1. Video Inspection & Audio Extraction | 1 – 2 seconds | 1 – 3 seconds |
| 2. Speech-to-Text (faster-whisper) | 3 – 8 seconds | 20 – 45 seconds |
| 3. Local Translation (Ollama llama3:8b) | 2 – 5 seconds | 15 – 35 seconds |
| 4. Voice Cloning (Chatterbox) | 45 – 90 seconds | 8 – 20 minutes |
| 5. Stream-Copy Muxing (FFmpeg) | 1 – 2 seconds | 1 – 2 seconds |
| **Total Pipeline Duration** | **~1 to 2 minutes** | **~10 to 22 minutes** |

---

## 7. Known Limitations (Section 14)

- **Lip-Sync Alignment:** Lip synchronization is approximate. Video facial streams are not warped or dynamically repainted; dubbed speech segments are aligned and time-trimmed to original sentence timestamps.
- **Expansive Sentence Translations:** Translations that are significantly longer than the original utterance may be slightly accelerated to fit within the video segment boundary.
- **Reference Audio Quality:** Speaker timbre cloning accuracy relies directly on the reference audio segment quality (clean, reverberation-free speech of 3–30 seconds yields optimal fidelity).
- **CPU Performance:** Neural voice synthesis requires substantial floating-point computation; GPU acceleration is strongly recommended for responsive operation.
- **Engine Variability:** Quality and accent nuances vary depending on the chosen target language model.

---

## 8. Fallback Plan if Chatterbox is Too Slow

If the host machine lacks a dedicated GPU and Chatterbox speech synthesis is too slow for real-time needs:
1. **Piper TTS (`voxa-dub[piper]`):** Switch `--tts piper` for near-instant 10x real-time neural speech synthesis on CPU.
2. **Batch Chunking:** Process audio in 10-second rolling segments.
3. **Quantization:** Run faster-whisper with `compute_type="int8"` and Ollama with 4-bit quantized weights (`llama3:8b-instruct-q4_K_M`).

---

## 9. Network Isolation & Initial Download Matrix

| Component | Initial Download (Internet Needed) | Runtime Dubbing (100% Offline) |
|---|---|---|
| faster-whisper models | Yes (one-time on `pip install` / first run) | **Zero network calls** |
| Ollama LLM (`llama3:8b`) | Yes (`ollama pull`) | **Zero network calls (127.0.0.1)** |
| Chatterbox weights | Yes (`voxa engines install chatterbox`) | **Zero network calls** |
| FFmpeg | Yes (one-time binary install) | **Zero network calls** |
| Three.js & Web Assets | Bundled locally in `package.json` | **Zero network calls** |

---

## 10. Local API Contract

All endpoints bind to `127.0.0.1` strictly. No external access or authentication tokens required.

| Method | Endpoint | Description | Request Body | Response |
|---|---|---|---|---|
| `GET` | `/api/health` | Health & dependency probe | None | `{ status: "ok", ffmpeg: true, ollama: true }` |
| `GET` | `/api/jobs` | List active / resumable jobs | None | `JobRecord[]` |
| `POST` | `/api/jobs` | Submit new dubbing job | `{ inputPath: string, targetLang: string }` | `{ jobId: string, status: "queued" }` |
| `GET` | `/api/jobs/:id` | Query single job status | None | `JobRecord` |
| `GET` | `/api/jobs/:id/events` | Realtime SSE progress stream | None | Text event stream of `ProgressEvent` |
| `POST` | `/api/jobs/:id/save` | Persist in background worker | None | `{ jobId: string, status: "saving", background: true }` |
| `POST` | `/api/jobs/:id/discard`| Cancel and discard job | None | `{ jobId: string, status: "discarded" }` |
| `GET` | `/api/output/:id` | Stream dubbed video (HTTP 206) | None | `video/mp4` binary stream |

---

## 11. Licenses & Compliance

- **Voxa (`voxa-dub`):** MIT License
- **Chatterbox:** MIT License (Permissive, commercial-friendly)
- **faster-whisper:** MIT License
- **FFmpeg:** LGPL v2.1+ / GPL v2+
- **Three.js:** MIT License
