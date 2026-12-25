export interface UploadComponentOptions {
  dropZoneElement: HTMLElement;
  fileInputElement: HTMLInputElement;
  filenameLabelElement: HTMLElement;
  startButton: HTMLButtonElement;
  onFileSelected: (file: File) => void;
}

export class UploadComponent {
  private selectedFile: File | null = null;
  private maxSizeBytes = 2 * 1024 * 1024 * 1024; // 2 GB

  constructor(private options: UploadComponentOptions) {
    this.setupListeners();
  }

  private setupListeners(): void {
    const { dropZoneElement, fileInputElement } = this.options;

    dropZoneElement.addEventListener("click", () => {
      fileInputElement.click();
    });

    fileInputElement.addEventListener("change", (e) => {
      const files = (e.target as HTMLInputElement).files;
      if (files && files.length > 0) {
        this.handleFile(files[0]);
      }
    });

    dropZoneElement.addEventListener("dragover", (e) => {
      e.preventDefault();
      dropZoneElement.classList.add("dragover");
    });

    dropZoneElement.addEventListener("dragleave", () => {
      dropZoneElement.classList.remove("dragover");
    });

    dropZoneElement.addEventListener("drop", (e) => {
      e.preventDefault();
      dropZoneElement.classList.remove("dragover");
      const files = e.dataTransfer?.files;
      if (files && files.length > 0) {
        this.handleFile(files[0]);
      }
    });
  }

  private handleFile(file: File): void {
    const validExtensions = [".mp4", ".mov", ".mkv", ".webm"];
    const ext = "." + file.name.split(".").pop()?.toLowerCase();

    if (!validExtensions.includes(ext) && !file.type.startsWith("video/")) {
      alert("Unsupported file type. Please upload an MP4, MOV, or MKV video file.");
      return;
    }

    if (file.size > this.maxSizeBytes) {
      alert("File exceeds maximum allowed size (2GB).");
      return;
    }

    this.selectedFile = file;
    this.options.filenameLabelElement.textContent = `${file.name} (${(file.size / (1024 * 1024)).toFixed(1)} MB)`;
    this.options.filenameLabelElement.classList.remove("hidden");
    this.options.startButton.disabled = false;

    this.options.onFileSelected(file);
  }

  public getSelectedFile(): File | null {
    return this.selectedFile;
  }

  public reset(): void {
    this.selectedFile = null;
    this.options.fileInputElement.value = "";
    this.options.filenameLabelElement.textContent = "";
    this.options.filenameLabelElement.classList.add("hidden");
    this.options.startButton.disabled = true;
  }
}
