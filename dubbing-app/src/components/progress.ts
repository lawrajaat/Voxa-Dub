import { ProgressEvent } from "../types.ts";

export interface ProgressComponentOptions {
  panelElement: HTMLElement;
  stepIndicatorElement: HTMLElement;
  percentageElement: HTMLElement;
  progressBarFillElement: HTMLElement;
  statusMessageElement: HTMLElement;
  stepListItems: HTMLElement[];
}

export class ProgressComponent {
  constructor(private options: ProgressComponentOptions) {}

  public show(): void {
    this.options.panelElement.classList.remove("hidden");
  }

  public hide(): void {
    this.options.panelElement.classList.add("hidden");
  }

  public update(event: ProgressEvent): void {
    const { progress, step, stepName, message } = event;

    this.options.percentageElement.textContent = `${Math.round(progress)}%`;
    this.options.progressBarFillElement.style.width = `${progress}%`;
    this.options.stepIndicatorElement.textContent = `STEP ${Math.min(5, Math.max(1, step))} OF 5: ${stepName.toUpperCase()}`;
    this.options.statusMessageElement.textContent = message;

    // Update stepper list checklist classes
    this.options.stepListItems.forEach((li, idx) => {
      const stepNum = idx + 1;
      li.classList.remove("active", "completed");
      if (stepNum < step) {
        li.classList.add("completed");
      } else if (stepNum === step) {
        li.classList.add("active");
      }
    });

    if (progress >= 100) {
      this.options.stepListItems.forEach((li) => li.classList.add("completed"));
    }
  }

  public reset(): void {
    this.options.percentageElement.textContent = "0%";
    this.options.progressBarFillElement.style.width = "0%";
    this.options.stepIndicatorElement.textContent = "STEP 1 OF 5";
    this.options.statusMessageElement.textContent = "Waiting to begin...";
    this.options.stepListItems.forEach((li, idx) => {
      li.classList.remove("active", "completed");
      if (idx === 0) li.classList.add("active");
    });
  }
}
