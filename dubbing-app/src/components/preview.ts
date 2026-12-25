export interface PreviewComponentOptions {
  panelElement: HTMLElement;
  videoElement: HTMLVideoElement;
}

export class PreviewComponent {
  constructor(private options: PreviewComponentOptions) {}

  public show(videoUrl: string): void {
    this.options.panelElement.classList.remove("hidden");
    this.options.videoElement.src = videoUrl;
    this.options.videoElement.load();
  }

  public hide(): void {
    this.options.videoElement.pause();
    this.options.videoElement.src = "";
    this.options.panelElement.classList.add("hidden");
  }

  public isVisible(): boolean {
    return !this.options.panelElement.classList.contains("hidden");
  }
}
