export type JobStatus =
  | "queued"
  | "running"
  | "completed"
  | "saved"
  | "discarded"
  | "error";

export type TargetLanguage = "bn" | "en" | "hi" | "ta";

export interface JobRecord {
  id: string;
  inputPath: string;
  filename: string;
  targetLang: TargetLanguage;
  status: JobStatus;
  progress: number;
  step: number;
  stepName: string;
  transcript: string;
  translatedTranscript: string;
  outputPath: string;
  error: string | null;
  createdAt: string;
  updatedAt: string;
  checkpointDir: string;
}

export interface JobsDatabase {
  jobs: Record<string, JobRecord>;
}

export interface ProgressEvent {
  jobId: string;
  progress: number;
  step: number;
  stepName: string;
  message: string;
  transcript?: string;
  outputPath?: string;
}

export interface CreateJobPayload {
  inputPath: string;
  targetLang: TargetLanguage;
}

export interface SaveJobResponse {
  jobId: string;
  status: "saving";
  background: boolean;
}
