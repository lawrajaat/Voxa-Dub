import { JobRecord, ProgressEvent, SaveJobResponse, TargetLanguage } from "./types.ts";

const API_BASE = "/api";

export async function checkHealth(): Promise<{ status: string; ffmpeg: boolean; ollama: boolean }> {
  const res = await fetch(`${API_BASE}/health`);
  if (!res.ok) {
    throw new Error("Local server health check failed");
  }
  return res.json();
}

export async function getActiveJobs(): Promise<JobRecord[]> {
  const res = await fetch(`${API_BASE}/jobs`);
  if (!res.ok) return [];
  return res.json();
}

export async function createJob(
  inputPath: string,
  targetLang: TargetLanguage
): Promise<{ jobId: string; status: string }> {
  const res = await fetch(`${API_BASE}/jobs`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ inputPath, targetLang })
  });

  if (!res.ok) {
    const errorData = await res.json().catch(() => ({}));
    throw new Error(errorData.error || `Failed to submit job (${res.status})`);
  }

  return res.json();
}

export async function getJob(jobId: string): Promise<JobRecord> {
  const res = await fetch(`${API_BASE}/jobs/${encodeURIComponent(jobId)}`);
  if (!res.ok) {
    throw new Error(`Job ${jobId} not found`);
  }
  return res.json();
}

export async function saveJob(jobId: string): Promise<SaveJobResponse> {
  const res = await fetch(`${API_BASE}/jobs/${encodeURIComponent(jobId)}/save`, {
    method: "POST"
  });
  if (!res.ok) {
    throw new Error("Failed to save job in background");
  }
  return res.json();
}

export async function discardJob(jobId: string): Promise<void> {
  const res = await fetch(`${API_BASE}/jobs/${encodeURIComponent(jobId)}/discard`, {
    method: "POST"
  });
  if (!res.ok) {
    throw new Error("Failed to discard job");
  }
}

/**
 * Connects to Server-Sent Events (SSE) with exponential backoff retry.
 * Backoff progression: 1s, 2s, 4s, up to 30s max.
 */
export function connectProgressSSE(
  jobId: string,
  onEvent: (event: ProgressEvent) => void,
  onError?: (err: Event) => void
): () => void {
  let eventSource: EventSource | null = null;
  let retryTimeout: number | null = null;
  let currentDelay = 1000;
  let isClosed = false;

  function connect() {
    if (isClosed) return;

    eventSource = new EventSource(`${API_BASE}/jobs/${encodeURIComponent(jobId)}/events`);

    eventSource.onopen = () => {
      currentDelay = 1000; // Reset delay on successful connection
    };

    eventSource.onmessage = (e) => {
      try {
        const parsed: ProgressEvent = JSON.parse(e.data);
        onEvent(parsed);
      } catch (err) {
        console.error("SSE JSON parsing error:", err);
      }
    };

    eventSource.onerror = (e) => {
      if (onError) onError(e);
      if (eventSource) {
        eventSource.close();
        eventSource = null;
      }
      if (!isClosed) {
        retryTimeout = window.setTimeout(() => {
          currentDelay = Math.min(30000, currentDelay * 2);
          connect();
        }, currentDelay);
      }
    };
  }

  connect();

  return () => {
    isClosed = true;
    if (retryTimeout) clearTimeout(retryTimeout);
    if (eventSource) eventSource.close();
  };
}
