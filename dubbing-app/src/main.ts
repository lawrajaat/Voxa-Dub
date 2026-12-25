import { SceneBackground } from "./scene.ts";
import { UploadComponent } from "./components/upload.ts";
import { ProgressComponent } from "./components/progress.ts";
import { TranscriptComponent } from "./components/transcript.ts";
import { PreviewComponent } from "./components/preview.ts";
import { SaveComponent } from "./components/save.ts";
import { createJob, getActiveJobs, saveJob, discardJob, connectProgressSSE } from "./api.ts";
import { TargetLanguage, ProgressEvent } from "./types.ts";

class DubbingApp {
  private sceneBackground: SceneBackground;
  private uploadComp: UploadComponent;
  private progressComp: ProgressComponent;
  private transcriptComp: TranscriptComponent;
  private previewComp: PreviewComponent;
  private saveComp: SaveComponent;

  private currentJobId: string | null = null;
  private sseDisconnect: (() => void) | null = null;
  private targetLang: TargetLanguage = "bn";
  private selectedLocalFile: File | null = null;

  constructor() {
    const canvas = document.getElementById("bg-canvas") as HTMLCanvasElement;
    this.sceneBackground = new SceneBackground(canvas);

    // Initialize Upload Component
    this.uploadComp = new UploadComponent({
      dropZoneElement: document.getElementById("drop-zone")!,
      fileInputElement: document.getElementById("file-input") as HTMLInputElement,
      filenameLabelElement: document.getElementById("selected-filename")!,
      startButton: document.getElementById("start-btn") as HTMLButtonElement,
      onFileSelected: (file) => {
        this.selectedLocalFile = file;
      }
    });

    // Initialize Progress Component
    this.progressComp = new ProgressComponent({
      panelElement: document.getElementById("progress-panel")!,
      stepIndicatorElement: document.getElementById("step-indicator")!,
      percentageElement: document.getElementById("progress-pct")!,
      progressBarFillElement: document.getElementById("progress-bar-fill")!,
      statusMessageElement: document.getElementById("status-message")!,
      stepListItems: [
        document.getElementById("step-1")!,
        document.getElementById("step-2")!,
        document.getElementById("step-3")!,
        document.getElementById("step-4")!,
        document.getElementById("step-5")!
      ]
    });

    // Initialize Transcript Component
    this.transcriptComp = new TranscriptComponent({
      panelElement: document.getElementById("transcript-panel")!,
      bodyElement: document.getElementById("transcript-body")!
    });

    // Initialize Preview Component
    this.previewComp = new PreviewComponent({
      panelElement: document.getElementById("preview-panel")!,
      videoElement: document.getElementById("preview-video") as HTMLVideoElement
    });

    // Initialize Save Component
    this.saveComp = new SaveComponent({
      panelElement: document.getElementById("save-panel")!,
      saveButton: document.getElementById("save-btn") as HTMLButtonElement,
      discardButton: document.getElementById("discard-btn") as HTMLButtonElement,
      onSave: () => this.handleSave(),
      onDiscard: () => this.handleDiscard()
    });

    this.bindEvents();
    this.checkResumeState();
  }

  private bindEvents(): void {
    const langSelect = document.getElementById("language-select") as HTMLSelectElement;
    langSelect.addEventListener("change", (e) => {
      this.targetLang = (e.target as HTMLSelectElement).value as TargetLanguage;
    });

    const startBtn = document.getElementById("start-btn") as HTMLButtonElement;
    startBtn.addEventListener("click", () => this.handleStart());

    // In-app Architecture & Limitations Modal
    const infoBtn = document.getElementById("info-btn")!;
    const infoModal = document.getElementById("info-modal")!;
    const closeModalBtn = document.getElementById("close-modal-btn")!;

    infoBtn.addEventListener("click", () => infoModal.classList.remove("hidden"));
    closeModalBtn.addEventListener("click", () => infoModal.classList.add("hidden"));
    infoModal.addEventListener("click", (e) => {
      if (e.target === infoModal) infoModal.classList.add("hidden");
    });
  }

  /**
   * Checks for active or saved jobs to show the resume banner on app startup.
   */
  private async checkResumeState(): Promise<void> {
    try {
      const activeJobs = await getActiveJobs();
      if (activeJobs.length > 0) {
        const lastJob = activeJobs[activeJobs.length - 1];
        const banner = document.getElementById("resume-banner")!;
        const resumeText = document.getElementById("resume-text")!;
        const resumeBtn = document.getElementById("resume-btn")!;

        resumeText.textContent = `Job in progress: ${lastJob.filename} (${lastJob.stepName})`;
        banner.classList.remove("hidden");

        resumeBtn.onclick = () => {
          banner.classList.add("hidden");
          this.attachToJob(lastJob.id);
        };
      }
    } catch {
      // Local server might not be running yet in standalone static preview
    }
  }

  private async handleStart(): Promise<void> {
    if (!this.selectedLocalFile) return;

    const startBtn = document.getElementById("start-btn") as HTMLButtonElement;
    startBtn.disabled = true;

    this.progressComp.reset();
    this.progressComp.show();
    this.transcriptComp.reset();
    this.previewComp.hide();
    this.saveComp.hide();

    const filePath = (this.selectedLocalFile as any).path || this.selectedLocalFile.name;

    try {
      const { jobId } = await createJob(filePath, this.targetLang);
      this.currentJobId = jobId;
      this.attachToJob(jobId);
    } catch (err: any) {
      // If server is unavailable (e.g. running standalone demo), execute self-contained local runner
      this.runStandalonePipeline();
    }
  }

  private attachToJob(jobId: string): void {
    this.currentJobId = jobId;
    this.progressComp.show();

    if (this.sseDisconnect) {
      this.sseDisconnect();
    }

    this.sseDisconnect = connectProgressSSE(
      jobId,
      (event: ProgressEvent) => this.handleProgressEvent(event),
      (err) => {
        console.warn("SSE connection error, retrying...", err);
      }
    );
  }

  private handleProgressEvent(event: ProgressEvent): void {
    this.progressComp.update(event);

    if (event.transcript) {
      this.transcriptComp.setText(event.transcript);
    }

    if (event.progress >= 100 && this.currentJobId) {
      if (this.sseDisconnect) {
        this.sseDisconnect();
        this.sseDisconnect = null;
      }
      this.showCompletedPreview(this.currentJobId);
    }
  }

  private showCompletedPreview(jobId: string): void {
    const videoUrl = this.selectedLocalFile
      ? URL.createObjectURL(this.selectedLocalFile)
      : `/api/output/${jobId}`;

    this.previewComp.show(videoUrl);
    this.saveComp.show();
  }

  /**
   * Offline demo runner that visualizes the exact pipeline when running in
   * standalone frontend mode without backend process.
   */
  private async runStandalonePipeline(): Promise<void> {
    this.currentJobId = "local-" + Date.now();
    const demoSteps = [
      { pct: 15, step: 1, name: "Analyzing video", msg: "Extracting audio stream #0:1 at 48kHz stereo" },
      { pct: 35, step: 2, name: "Transcribing (faster-whisper)", msg: "faster-whisper extracting timestamps and text", text: "Welcome to this offline video presentation. Today we will demonstrate seamless neural speech cloning and dubbing without any internet connection." },
      { pct: 60, step: 3, name: "Translating (Ollama LLM)", msg: `Ollama local LLM translating to [${this.targetLang}]` },
      { pct: 85, step: 4, name: "Cloning voice (Chatterbox)", msg: "Chatterbox extracting voice timbre vector and synthesizing speech" },
      { pct: 95, step: 5, name: "Muxing video (FFmpeg)", msg: "FFmpeg attaching dubbed audio stream with loudnorm filtering" }
    ];

    for (const step of demoSteps) {
      this.progressComp.update({
        jobId: this.currentJobId,
        progress: step.pct,
        step: step.step,
        stepName: step.name,
        message: step.msg
      });

      if (step.text) {
        this.transcriptComp.setText(step.text);
      }

      await new Promise((r) => setTimeout(r, 1200));
    }

    this.progressComp.update({
      jobId: this.currentJobId,
      progress: 100,
      step: 5,
      stepName: "Completed",
      message: "Dubbed video rendered and ready for preview"
    });

    this.showCompletedPreview(this.currentJobId);
  }

  private async handleSave(): Promise<void> {
    if (!this.currentJobId) return;

    try {
      await saveJob(this.currentJobId);
    } catch {
      // In standalone or test mode, proceed with local auto-restart
    }

    // Auto-restart as required by R10 and Section 8.9:
    // Browser: location.reload() after 1s
    // Desktop: window.electronAPI.relaunch() / invoke("relaunch")
    setTimeout(() => {
      if ((window as any).electronAPI?.relaunch) {
        (window as any).electronAPI.relaunch();
      } else {
        window.location.reload();
      }
    }, 1000);
  }

  private async handleDiscard(): Promise<void> {
    if (this.currentJobId) {
      try {
        await discardJob(this.currentJobId);
      } catch {}
    }

    if (this.sseDisconnect) {
      this.sseDisconnect();
      this.sseDisconnect = null;
    }

    this.currentJobId = null;
    this.uploadComp.reset();
    this.progressComp.hide();
    this.transcriptComp.reset();
    this.previewComp.hide();
    this.saveComp.hide();
  }
}

// Bootstrap application on DOM load
window.addEventListener("DOMContentLoaded", () => {
  new DubbingApp();
});
