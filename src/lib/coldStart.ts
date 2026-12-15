import { create } from 'zustand';
import { ApiError, api } from '@/api/client';

/**
 * The free hosting tier puts the backend to sleep when idle; the first request then times out or gets a
 * 502/503/504 from the proxy while the server boots. Those failures mean "the kitchen server is waking up",
 * not "your phone is offline", so the app polls `/health/ready` and loads the menu again on its own.
 */
export function isServerWaking(error: unknown): boolean {
  if (!(error instanceof ApiError)) return false;
  if (error.status === 502 || error.status === 503 || error.status === 504) return true;
  return error.status === 0 && error.timedOut;
}

export interface WakePolicy {
  budgetMs: number;
  firstDelayMs: number;
  maxDelayMs: number;
}

export const DEFAULT_WAKE_POLICY: WakePolicy = { budgetMs: 45_000, firstDelayMs: 1_500, maxDelayMs: 6_000 };

/** The waits between polls: doubling from `firstDelayMs`, capped at `maxDelayMs`, summing to at most `budgetMs`. */
export function wakeDelays(policy: WakePolicy = DEFAULT_WAKE_POLICY): number[] {
  const out: number[] = [];
  let wait = Math.max(1, policy.firstDelayMs);
  let total = 0;
  while (total + wait <= policy.budgetMs) {
    out.push(wait);
    total += wait;
    wait = Math.min(wait * 2, Math.max(1, policy.maxDelayMs));
  }
  return out;
}

export type ReadyCheck = () => Promise<'ready' | 'waking' | 'offline'>;

/** One readiness probe at the server root. A server too old to have the route (404) is awake by definition. */
export const checkServerReady: ReadyCheck = async () => {
  try {
    await api('/health/ready', { auth: 'none', timeoutMs: 10_000 });
    return 'ready';
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return 'ready';
    if (e instanceof ApiError && e.status === 0 && !e.timedOut) return 'offline';
    return 'waking';
  }
};

/** A wait that ends early (and leaves no timer behind) once `signal` aborts. */
function sleepFor(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise<void>((resolve) => {
    if (signal?.aborted) return resolve();
    const timer = setTimeout(done, ms);
    function done() {
      clearTimeout(timer);
      signal?.removeEventListener('abort', done);
      resolve();
    }
    signal?.addEventListener('abort', done);
  });
}

/**
 * Polls readiness with backoff until the server answers ready (true), the budget runs out, the phone turns out
 * to be offline, or `isCancelled` says the customer moved on (false).
 */
export async function awaitServerReady(opts: {
  policy?: WakePolicy;
  check?: ReadyCheck;
  sleep?: (ms: number) => Promise<void>;
  isCancelled?: () => boolean;
} = {}): Promise<boolean> {
  const check = opts.check ?? checkServerReady;
  const sleep = opts.sleep ?? sleepFor;
  for (const wait of wakeDelays(opts.policy)) {
    await sleep(wait);
    if (opts.isCancelled?.()) return false;
    const state = await check();
    if (opts.isCancelled?.()) return false;
    if (state === 'ready') return true;
    if (state === 'offline') return false;
  }
  return false;
}

interface WakeState {
  /** True while the menu waits for a sleeping server; Home shows the wake-up notice meanwhile. */
  waking: boolean;
  /** One patient wait per failure streak; cleared by a successful load or a manual retry. */
  attempted: boolean;
  run: number;
  /** Aborts the running wait's timers when the wait is cut short. */
  abort: AbortController | null;
  policy: WakePolicy;
  /** Starts waiting (once per streak) and calls `onReady` when the server answers ready. */
  start: (onReady: () => void) => void;
  /** Manual retry or a successful load: stop waiting and allow a fresh wait next time. */
  reset: () => void;
}

export const useServerWake = create<WakeState>((set, get) => ({
  waking: false,
  attempted: false,
  run: 0,
  abort: null,
  policy: DEFAULT_WAKE_POLICY,
  start: (onReady) => {
    if (get().waking || get().attempted) return;
    const run = get().run + 1;
    const abort = new AbortController();
    set({ waking: true, attempted: true, run, abort });
    void awaitServerReady({
      policy: get().policy,
      sleep: (ms) => sleepFor(ms, abort.signal),
      isCancelled: () => abort.signal.aborted || get().run !== run,
    }).then((ready) => {
      if (get().run !== run) return;
      set({ waking: false, abort: null });
      if (ready) onReady();
    });
  },
  reset: () => {
    get().abort?.abort();
    set((s) => ({ waking: false, attempted: false, run: s.run + 1, abort: null }));
  },
}));
