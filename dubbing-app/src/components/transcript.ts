export interface TranscriptComponentOptions {
  panelElement: HTMLElement;
  bodyElement: HTMLElement;
}

export class TranscriptComponent {
  private currentText = "";

  constructor(private options: TranscriptComponentOptions) {}

  public show(): void {
    this.options.panelElement.classList.remove("hidden");
  }

  public hide(): void {
    this.options.panelElement.classList.add("hidden");
  }

  public setText(text: string): void {
    if (!text) return;
    this.currentText = text;
    this.show();
    this.options.bodyElement.textContent = text;
    this.options.bodyElement.scrollTop = this.options.bodyElement.scrollHeight;
  }

  public appendText(chunk: string): void {
    if (!chunk) return;
    this.currentText += (this.currentText ? " " : "") + chunk;
    this.show();
    this.options.bodyElement.textContent = this.currentText;
    this.options.bodyElement.scrollTop = this.options.bodyElement.scrollHeight;
  }

  public reset(): void {
    this.currentText = "";
    this.options.bodyElement.innerHTML = '<span class="cursor-blink">|</span>';
    this.hide();
  }
}
