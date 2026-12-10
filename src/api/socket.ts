import { toWebSocketUrl } from '@/config/serverUrl';
import { log } from '@/lib/log';
import {
  groupWsPath,
  isWsGroupFrame,
  isWsServerEvent,
  WS_PATH,
  WS_PING_INTERVAL_MS,
  type WsClientFrame,
  type WsGroupFrame,
  type WsServerEvent,
} from './types';

/** Shape of the RN / browser WebSocket we rely on (injectable for tests). */
export interface SocketLike {
  readyState: number;
  onopen: ((ev: unknown) => void) | null;
  onmessage: ((ev: { data: unknown }) => void) | null;
  onclose: ((ev: unknown) => void) | null;
  onerror: ((ev: unknown) => void) | null;
  send(data: string): void;
  close(code?: number, reason?: string): void;
}

export type SocketFactory = (
  url: string,
  options: { headers: Record<string, string> },
) => SocketLike;

const OPEN = 1;
const AUTH_REJECT_CODES = new Set([4401, 4403, 1008]);

const defaultFactory: SocketFactory = (url, options) => {
  // React Native's WebSocket accepts a third `options` argument with upgrade
  // headers; browsers ignore it. The AUTH frame covers both cases.
  const Ctor = WebSocket as unknown as new (
    url: string,
    protocols?: string | string[] | null,
    options?: { headers: Record<string, string> },
  ) => SocketLike;
  return new Ctor(url, null, options);
};

export interface OrderSocketOptions {
  baseUrl: string;
  getToken: () => Promise<string | null>;
  onEvent: (event: WsServerEvent) => void;
  /** Called after a successful re-connection so callers can HTTP catch-up. */
  onReconnect?: () => void;
  /** Called when the server rejects the socket's credentials (close code 4401/4403/1008). */
  onAuthRejected?: () => Promise<unknown>;
  onStatusChange?: (connected: boolean) => void;
  factory?: SocketFactory;
  pingIntervalMs?: number;
  baseBackoffMs?: number;
  maxBackoffMs?: number;
}

/**
 * Customer live-tracking socket for `/ws/app`.
 *
 * - Authenticates with an `Authorization: Bearer` upgrade header AND a first
 *   `{type:"AUTH"}` frame. The token is never placed in the URL.
 * - Sends `{type:"PING"}` every 20 s.
 * - Reconnects with capped exponential backoff and asks the caller to
 *   re-fetch over HTTP after every reconnect.
 */
export class OrderSocket {
  private socket: SocketLike | null = null;
  private pingTimer: ReturnType<typeof setInterval> | null = null;
  private retryTimer: ReturnType<typeof setTimeout> | null = null;
  private attempts = 0;
  private hasConnectedOnce = false;
  private stopped = true;
  private readonly opts: Required<Omit<OrderSocketOptions, 'onReconnect' | 'onStatusChange' | 'onAuthRejected'>> &
    Pick<OrderSocketOptions, 'onReconnect' | 'onStatusChange' | 'onAuthRejected'>;

  constructor(options: OrderSocketOptions) {
    this.opts = {
      factory: defaultFactory,
      pingIntervalMs: WS_PING_INTERVAL_MS,
      baseBackoffMs: 1_000,
      maxBackoffMs: 30_000,
      ...options,
    };
  }

  get url(): string {
    return toWebSocketUrl(this.opts.baseUrl, WS_PATH);
  }

  get isConnected(): boolean {
    return this.socket?.readyState === OPEN;
  }

  start(): void {
    if (!this.stopped) return;
    this.stopped = false;
    void this.connect();
  }

  stop(): void {
    this.stopped = true;
    this.clearTimers();
    const s = this.socket;
    this.socket = null;
    if (s) {
      s.onopen = s.onmessage = s.onclose = s.onerror = null;
      try {
        s.close(1000, 'client_stop');
      } catch {
        /* already closed */
      }
    }
    this.opts.onStatusChange?.(false);
  }

  /** Backoff delay for the n-th consecutive failure (exposed for tests). */
  backoffDelay(attempt: number): number {
    return Math.min(this.opts.maxBackoffMs, this.opts.baseBackoffMs * 2 ** attempt);
  }

  private send(frame: WsClientFrame): void {
    if (this.socket?.readyState === OPEN) this.socket.send(JSON.stringify(frame));
  }

  private async connect(): Promise<void> {
    if (this.stopped) return;
    const token = await this.opts.getToken();
    if (this.stopped) return;
    if (!token) {
      this.scheduleReconnect();
      return;
    }
    let socket: SocketLike;
    try {
      socket = this.opts.factory(this.url, { headers: { Authorization: `Bearer ${token}` } });
    } catch {
      this.scheduleReconnect();
      return;
    }
    this.socket = socket;

    socket.onopen = () => {
      socket.send(JSON.stringify({ type: 'AUTH', token } satisfies WsClientFrame));
      const isReconnect = this.hasConnectedOnce;
      this.hasConnectedOnce = true;
      this.attempts = 0;
      this.startPing();
      this.opts.onStatusChange?.(true);
      if (isReconnect) this.opts.onReconnect?.();
    };

    socket.onmessage = (ev) => {
      if (typeof ev.data !== 'string') return;
      let parsed: unknown;
      try {
        parsed = JSON.parse(ev.data);
      } catch {
        return;
      }
      if (isWsServerEvent(parsed)) this.opts.onEvent(parsed);
    };

    socket.onerror = () => {
      log.info('Live tracking socket error');
    };

    socket.onclose = (ev) => {
      if (this.socket !== socket) return;
      this.socket = null;
      this.clearTimers();
      this.opts.onStatusChange?.(false);
      const code = (ev as { code?: number } | null)?.code;
      if (code !== undefined && AUTH_REJECT_CODES.has(code) && this.opts.onAuthRejected) {
        void this.opts.onAuthRejected().finally(() => this.scheduleReconnect());
        return;
      }
      this.scheduleReconnect();
    };
  }

  private startPing(): void {
    if (this.pingTimer) clearInterval(this.pingTimer);
    this.pingTimer = setInterval(() => this.send({ type: 'PING' }), this.opts.pingIntervalMs);
  }

  private scheduleReconnect(): void {
    if (this.stopped || this.retryTimer) return;
    const delay = this.backoffDelay(this.attempts);
    this.attempts += 1;
    this.retryTimer = setTimeout(() => {
      this.retryTimer = null;
      void this.connect();
    }, delay);
  }

  private clearTimers(): void {
    if (this.pingTimer) clearInterval(this.pingTimer);
    if (this.retryTimer) clearTimeout(this.retryTimer);
    this.pingTimer = null;
    this.retryTimer = null;
  }
}

export interface GroupSocketOptions {
  baseUrl: string;
  code: string;
  /** GROUP_CART_UPDATED — the caller re-GETs the cart. */
  onUpdate: (frame: Extract<WsGroupFrame, { type: 'GROUP_CART_UPDATED' }>) => void;
  /** Unknown / expired code (close 1008): the socket stops for good. */
  onGone?: () => void;
  factory?: SocketFactory;
  pingIntervalMs?: number;
  baseBackoffMs?: number;
  maxBackoffMs?: number;
}

/**
 * v4.0 shared group-cart socket, `/ws/group/{code}`. The code is the only
 * capability: no Authorization header, no token anywhere (never in the URL).
 * Sends the server's plain "ping" every 20 s and reconnects with backoff.
 */
export class GroupSocket {
  private socket: SocketLike | null = null;
  private pingTimer: ReturnType<typeof setInterval> | null = null;
  private retryTimer: ReturnType<typeof setTimeout> | null = null;
  private attempts = 0;
  private stopped = true;
  private readonly opts: Required<Omit<GroupSocketOptions, 'onGone'>> & Pick<GroupSocketOptions, 'onGone'>;

  constructor(options: GroupSocketOptions) {
    this.opts = { factory: defaultFactory, pingIntervalMs: WS_PING_INTERVAL_MS, baseBackoffMs: 1_000, maxBackoffMs: 30_000, ...options };
  }

  get url(): string {
    return toWebSocketUrl(this.opts.baseUrl, groupWsPath(this.opts.code));
  }

  start(): void {
    if (!this.stopped) return;
    this.stopped = false;
    this.connect();
  }

  stop(): void {
    this.stopped = true;
    this.clearTimers();
    const s = this.socket;
    this.socket = null;
    if (s) {
      s.onclose = null;
      try {
        s.close(1000, 'bye');
      } catch {
        /* already closed */
      }
    }
  }

  private clearTimers(): void {
    if (this.pingTimer) clearInterval(this.pingTimer);
    if (this.retryTimer) clearTimeout(this.retryTimer);
    this.pingTimer = null;
    this.retryTimer = null;
  }

  private connect(): void {
    if (this.stopped) return;
    let socket: SocketLike;
    try {
      socket = this.opts.factory(this.url, { headers: {} });
    } catch {
      this.scheduleRetry();
      return;
    }
    this.socket = socket;
    socket.onopen = () => {
      this.attempts = 0;
      this.pingTimer = setInterval(() => {
        if (socket.readyState === OPEN) socket.send('ping');
      }, this.opts.pingIntervalMs);
    };
    socket.onmessage = (ev) => {
      if (typeof ev.data !== 'string') return;
      let frame: unknown;
      try {
        frame = JSON.parse(ev.data);
      } catch {
        return;
      }
      if (isWsGroupFrame(frame) && frame.type === 'GROUP_CART_UPDATED') this.opts.onUpdate(frame);
    };
    socket.onerror = () => undefined;
    socket.onclose = (ev) => {
      this.clearTimers();
      this.socket = null;
      const code = (ev as { code?: number } | null)?.code;
      if (code === 1008) {
        this.stopped = true;
        this.opts.onGone?.();
        return;
      }
      this.scheduleRetry();
    };
  }

  private scheduleRetry(): void {
    if (this.stopped) return;
    const delay = Math.min(this.opts.maxBackoffMs, this.opts.baseBackoffMs * 2 ** this.attempts);
    this.attempts += 1;
    this.retryTimer = setTimeout(() => this.connect(), delay);
  }
}
