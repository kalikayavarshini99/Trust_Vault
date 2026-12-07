import axios, { AxiosError } from "axios";

/**
 * One Axios instance for the whole app. The session lives in an HttpOnly cookie the browser
 * sends automatically; Axios copies the XSRF-TOKEN cookie into the X-XSRF-TOKEN header on
 * POST/DELETE (its defaults match Spring Security's names). The UI never decides access:
 * every answer here comes from the server's checks.
 */
export const api = axios.create({
  baseURL: "",
  withCredentials: true,
  xsrfCookieName: "XSRF-TOKEN",
  xsrfHeaderName: "X-XSRF-TOKEN",
});

/**
 * Fired when the server answers 401 to a request made while signed in: the session has ended
 * (30 minutes idle, signed out elsewhere, or the server restarted without the session).
 * AuthContext listens for it and sends the person back to the sign-in page.
 */
export const SESSION_EXPIRED_EVENT = "trustvault:session-expired";

api.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    const url = error instanceof AxiosError ? (error.config?.url ?? "") : "";
    if (statusOf(error) === 401 && !url.startsWith("/api/auth/")) {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
    }
    return Promise.reject(error);
  },
);

/** Uploads one file and reports progress from 0 to 100. */
export async function uploadDocument(file: File, onProgress: (percent: number) => void): Promise<OwnedDocument> {
  const form = new FormData();
  form.append("file", file);
  const response = await api.post<OwnedDocument>("/api/documents", form, {
    onUploadProgress: (event) => {
      if (event.total) onProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)));
    },
  });
  return response.data;
}

export async function ensureCsrfCookie(): Promise<void> {
  await api.get("/api/auth/csrf");
}

export interface User {
  id: string;
  name: string;
  email: string;
  role: "USER" | "ADMIN";
}

export interface OwnedDocument {
  id: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  checksumSha256: string;
  createdAt: string;
  activeShares: number;
}

export interface SharedDocument {
  id: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  permission: "VIEW" | "DOWNLOAD";
  sharedAt: string;
  ownerName: string;
  ownerEmail: string;
}

export interface OutgoingShare {
  documentId: string;
  fileName: string;
  recipientId: string;
  recipientName: string;
  recipientEmail: string;
  permission: "VIEW" | "DOWNLOAD";
  sharedAt: string;
}

export interface DocumentDetail {
  id: string;
  fileName: string;
  contentType: string;
  sizeBytes: number;
  checksumSha256: string;
  createdAt: string;
  ownerId: string;
  ownerName: string;
  ownerEmail: string;
  myAccess: "OWNER" | "VIEW" | "DOWNLOAD";
  canDownload: boolean;
  canManage: boolean;
}

export interface Share {
  shareId: string;
  documentId: string;
  recipientId: string;
  recipientName: string;
  recipientEmail: string;
  permission: "VIEW" | "DOWNLOAD";
  createdAt: string;
  revokedAt: string | null;
  status: "ACTIVE" | "REVOKED";
}

export interface AuditEvent {
  seq: number;
  id: string;
  actorId: string;
  actorEmail: string;
  actorName: string;
  action: "LOGIN" | "UPLOAD" | "SHARE" | "REVOKE" | "VIEW" | "DOWNLOAD" | "DELETE";
  documentId: string | null;
  documentName: string | null;
  occurredAt: string;
  metadata: Record<string, string>;
  prevHash: string;
  eventHash: string;
}

export interface AuditPage {
  items: AuditEvent[];
  page: number;
  size: number;
  total: number;
}

export interface VerificationResult {
  valid: boolean;
  checkedCount: number;
  headSeq: number;
  checkpointsChecked: number;
  firstFailure: { seq: number; reason: string; detail: string } | null;
}

interface ErrorBody {
  status?: number;
  error?: string;
  message?: string;
  fieldErrors?: Record<string, string>;
}

/** Turns any failed request into one sentence that says what happened. */
export async function describeError(error: unknown): Promise<string> {
  if (error instanceof AxiosError) {
    if (!error.response) {
      return "The server could not be reached. Check your connection and try again.";
    }
    let body: unknown = error.response.data;
    if (body instanceof Blob) {
      try {
        body = JSON.parse(await body.text());
      } catch {
        body = undefined;
      }
    }
    const data = (body ?? {}) as ErrorBody;
    if (data.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
      return Object.entries(data.fieldErrors)
        .map(([field, message]) => `${field}: ${message}`)
        .join(". ");
    }
    if (data.message) {
      return data.message;
    }
    return `Request failed with status ${error.response.status}.`;
  }
  return "Something unexpected went wrong.";
}

export function statusOf(error: unknown): number | undefined {
  return error instanceof AxiosError ? error.response?.status : undefined;
}

/** Reads the filename from Content-Disposition (RFC 5987 filename* first). */
export function filenameFrom(disposition: string | undefined, fallback: string): string {
  if (!disposition) return fallback;
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
  if (encoded) {
    try {
      return decodeURIComponent(encoded[1]);
    } catch {
      return fallback;
    }
  }
  const plain = /filename="?([^";]+)"?/i.exec(disposition);
  return plain ? plain[1] : fallback;
}
