export class ApiError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export const sessionChangeEvent = "grapple-session-changed";
export const sessionStorageKey = "grapple-session-change";
const sessionHeader = "X-Grapple-Session";
let sessionId: string | null = null;
let generation = 0;

export function resetApiSession() {
  sessionId = null;
  generation++;
}
export function announceSessionChange() {
  try {
    localStorage.setItem(sessionStorageKey, String(Date.now()) + ":" + Math.random());
  } catch {
    /* The server session header still protects requests if storage is unavailable. */
  }
}

function expireSession(message: string) {
  const hadSession = sessionId !== null;
  resetApiSession();
  if (hadSession) window.dispatchEvent(new Event(sessionChangeEvent));
  throw new ApiError(401, message);
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const version = generation;
  const protectedRequest = !["/api/auth/login", "/api/auth/register", "/api/health"].includes(path);
  const headers = new Headers(init.headers);
  if (!(init.body instanceof FormData) && !headers.has("Content-Type"))
    headers.set("Content-Type", "application/json");
  if (protectedRequest && sessionId) headers.set(sessionHeader, sessionId);
  const response = await fetch(path, { ...init, credentials: "same-origin", headers });
  if (version !== generation) throw new ApiError(401, "Your session changed.");
  if (protectedRequest) {
    const received = response.headers.get(sessionHeader);
    if (response.status === 401 || (received && sessionId && received !== sessionId))
      expireSession("Your session changed or expired. Please sign in again.");
    if (response.ok && !received) expireSession("Your session could not be verified.");
    if (received) sessionId = received;
  }
  if (!response.ok) {
    const body = (await response.json().catch(() => ({ error: "Request failed" }))) as {
      error?: string;
    };
    if (version !== generation) throw new ApiError(401, "Your session changed.");
    throw new ApiError(response.status, body.error ?? "Request failed");
  }
  if (response.status === 204) return undefined as T;
  const body = (await response.json()) as T;
  if (version !== generation) throw new ApiError(401, "Your session changed.");
  return body;
}
