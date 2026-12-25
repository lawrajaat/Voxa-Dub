export interface SaveComponentOptions {
  panelElement: HTMLElement;
  saveButton: HTMLButtonElement;
  discardButton: HTMLButtonElement;
  onSave: () => Promise<void>;
  onDiscard: () => Promise<void>;
}

export class SaveComponent {
  constructor(private options: SaveComponentOptions) {
    this.setupListeners();
  }

  private setupListeners(): void {
    const { saveButton, discardButton, onSave, onDiscard } = this.options;

    saveButton.addEventListener("click", async () => {
      saveButton.disabled = true;
      discardButton.disabled = true;
      saveButton.textContent = "SAVING IN BACKGROUND...";

      try {
        await onSave();
        saveButton.textContent = "RESTARTING APP...";
        // Auto-restart triggered by main caller
      } catch (err: any) {
        alert(err.message || "Failed to save job");
        saveButton.disabled = false;
        discardButton.disabled = false;
        saveButton.textContent = "SAVE & RESTART";
      }
    });

    discardButton.addEventListener("click", async () => {
      discardButton.disabled = true;
      saveButton.disabled = true;
      try {
        await onDiscard();
        this.hide();
      } catch (err: any) {
        alert(err.message || "Failed to discard job");
      } finally {
        discardButton.disabled = false;
        saveButton.disabled = false;
      }
    });
  }

  public show(): void {
    this.options.panelElement.classList.remove("hidden");
    this.options.saveButton.disabled = false;
    this.options.discardButton.disabled = false;
    this.options.saveButton.textContent = "SAVE & RESTART";
  }

  public hide(): void {
    this.options.panelElement.classList.add("hidden");
  }
}
