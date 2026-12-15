import { getBaseUrl } from '@/config/serverUrl';
import {
  clearTokens,
  getAccessToken,
  getRefreshToken,
  setTokens,
} from '@/auth/tokenStorage';
import { sessionEnded } from '@/auth/events';
import { log } from '@/lib/log';
import { Endpoints, type ApiErrorBody, type RefreshResponse } from './types';

export type AuthMode = 'none' | 'optional' | 'required';

export class ApiError extends Error {
  readonly status: number;
  readonly detail: string;
  /** True when the request was cut off by the app's own timeout (a sleeping server), not refused outright. */
  readonly timedOut: boolean;

  constructor(status: number, detail: string, timedOut = false) {
    super(detail);
    this.name = 'ApiError';
    this.status = status;
    this.detail = detail;
    this.timedOut = timedOut;
  }

  get isUnauthorized(): boolean {
    return this.status === 401;
  }

  get isNetwork(): boolean {
    return this.status === 0;
  }
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';
  body?: unknown;
  /** Multipart body (photo uploads). Mutually exclusive with `body`. */
  form?: FormData;
  auth?: AuthMode;
  headers?: Record<string, string>;
  query?: Record<string, string | number | undefined>;
  signal?: AbortSignal;
  timeoutMs?: number;
}

export interface RawResponse<T> {
  status: number;
  data: T | null;
  headers: Headers;
}

const DEFAULT_TIMEOUT_MS = 15_000;

function buildUrl(path: string, query?: RequestOptions['query']): string {
  const base = getBaseUrl();
  if (!query) return `${base}${path}`;
  const qs = Object.entries(query)
    .filter(([, v]) => v !== undefined)
    .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(String(v))}`)
    .join('&');
  return qs ? `${base}${path}?${qs}` : `${base}${path}`;
}

function errorDetail(body: unknown, status: number): string {
  const b = body as ApiErrorBody | null;
  if (b && typeof b.detail === 'string') return b.detail;
  if (b && Array.isArray(b.detail) && b.detail[0]?.msg) return b.detail[0].msg;
  if (status === 0) return 'Could not reach Sandos. Check your connection.';
  if (status >= 500) return 'Our kitchen server hiccuped. Please try again.';
  return `Request failed (${status})`;
}

async function parseJson(res: Response): Promise<unknown> {
  const text = await res.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

async function send(
  url: string,
  opts: RequestOptions,
  token: string | null,
): Promise<Response> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
    // Multipart: let fetch set the boundary itself.
    ...(opts.body !== undefined && !opts.form ? { 'Content-Type': 'application/json' } : {}),
    ...opts.headers,
  };
  if (token) headers.Authorization = `Bearer ${token}`;

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), opts.timeoutMs ?? DEFAULT_TIMEOUT_MS);
  const onAbort = () => controller.abort();
  opts.signal?.addEventListener('abort', onAbort);
  try {
    return await fetch(url, {
      method: opts.method ?? 'GET',
      headers,
      body: opts.form ?? (opts.body !== undefined ? JSON.stringify(opts.body) : undefined),
      signal: controller.signal,
    });
  } catch {
    const timedOut = controller.signal.aborted && !opts.signal?.aborted;
    throw new ApiError(0, errorDetail(null, 0), timedOut);
  } finally {
    clearTimeout(timer);
    opts.signal?.removeEventListener('abort', onAbort);
  }
}

/* ── Single-flight silent refresh ─────────────────────────────────────────── */

let refreshInFlight: Promise<string | null> | null = null;

async function endSession(): Promise<void> {
  await clearTokens();
  sessionEnded.emit('refresh_failed');
}

async function performRefresh(): Promise<string | null> {
  const refreshToken = await getRefreshToken();
  if (!refreshToken) {
    await endSession();
    return null;
  }
  try {
    const res = await send(
      buildUrl(Endpoints.refresh),
      { method: 'POST', body: { refreshToken } },
      null,
    );
    if (!res.ok) {
      log.warn('Session refresh rejected', { status: res.status });
      await endSession();
      return null;
    }
    const body = (await parseJson(res)) as RefreshResponse | null;
    if (!body?.accessToken || !body.refreshToken) {
      await endSession();
      return null;
    }
    await setTokens(body.accessToken, body.refreshToken);
    return body.accessToken;
  } catch (e) {
    // Network failure while refreshing: keep tokens, surface the error.
    if (e instanceof ApiError && e.isNetwork) throw e;
    await endSession();
    return null;
  }
}

/**
 * Refreshes the access token. Concurrent callers share a single in-flight
 * request so a burst of 401s results in exactly one `/auth/refresh` call.
 */
export function refreshAccessToken(): Promise<string | null> {
  if (!refreshInFlight) {
    refreshInFlight = performRefresh().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

/* ── Public request API ───────────────────────────────────────────────────── */

export async function apiRaw<T>(path: string, opts: RequestOptions = {}): Promise<RawResponse<T>> {
  const auth = opts.auth ?? 'none';
  const url = buildUrl(path, opts.query);
  const tokenUsed = auth === 'none' ? null : await getAccessToken();

  if (auth === 'required' && !tokenUsed && !(await getRefreshToken())) {
    throw new ApiError(401, 'Please sign in to continue');
  }

  let res = await send(url, opts, tokenUsed);

  if (res.status === 401 && auth !== 'none' && (tokenUsed || auth === 'required')) {
    // Another request may already have rotated the token.
    const current = await getAccessToken();
    const fresh = current && current !== tokenUsed ? current : await refreshAccessToken();
    if (!fresh) {
      if (auth === 'optional') {
        res = await send(url, opts, null);
      } else {
        throw new ApiError(401, 'Your session expired. Please sign in again.');
      }
    } else {
      res = await send(url, opts, fresh);
    }
  }

  if (res.status === 304) return { status: 304, data: null, headers: res.headers };

  const body = await parseJson(res);
  if (!res.ok) throw new ApiError(res.status, errorDetail(body, res.status));
  return { status: res.status, data: body as T, headers: res.headers };
}

export async function api<T>(path: string, opts: RequestOptions = {}): Promise<T> {
  const { data } = await apiRaw<T>(path, opts);
  return data as T;
}

/** Absolute URL for an API path on the active server (downloads that bypass fetch). */
export const absoluteUrl = (path: string) => buildUrl(path);

/** Test helper. */
export function __resetRefreshState(): void {
  refreshInFlight = null;
}
