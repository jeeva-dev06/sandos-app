import AsyncStorage from '@react-native-async-storage/async-storage';
import * as SecureStore from 'expo-secure-store';
import { api, ApiError, __resetRefreshState } from '@/api/client';
import { OrderSocket, type SocketLike } from '@/api/socket';
import { Endpoints, type WsServerEvent } from '@/api/types';
import { sessionEnded } from '@/auth/events';
import { clearTokens, getAccessToken, getRefreshToken, setTokens, __resetTokenMemory } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, originOf, toWebSocketUrl, useServerConfig, validateServerUrl } from '@/config/serverUrl';
import { redact, redactString } from '@/lib/log';
import { useSession } from '@/store/session';
import { bodyOf, installFetch } from './helpers/http';

const secure = (SecureStore as unknown as { __store: Map<string, string> }).__store;

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  __resetTokenMemory();
  await AsyncStorage.clear();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'guest', customer: null });
});

describe('token storage', () => {
  test('tokens live only in expo-secure-store, never in AsyncStorage', async () => {
    await useSession.getState().signIn({
      accessToken: 'acc.jwt.token',
      refreshToken: 'ref.jwt.token',
      customer: { phone: '9876543210', loyaltyPoints: 0, totalOrders: 0 },
    });
    expect(secure.get('sandos.accessToken')).toBe('acc.jwt.token');
    expect(secure.get('sandos.refreshToken')).toBe('ref.jwt.token');
    const keys = await AsyncStorage.getAllKeys();
    const values = await Promise.all(keys.map((k) => AsyncStorage.getItem(k)));
    expect(values.join('|')).not.toContain('jwt.token');
  });
});

describe('single-flight silent refresh', () => {
  test('concurrent 401s share exactly one /auth/refresh call and all retry with the new token', async () => {
    await setTokens('stale', 'refresh-1');
    let releaseRefresh: () => void = () => undefined;
    const refreshGate = new Promise<void>((r) => (releaseRefresh = r));
    let refreshCalls = 0;

    const fetchMock = jest.fn(async (url: string, init: RequestInit & { headers: Record<string, string> }) => {
      const { fakeResponse } = jest.requireActual('./helpers/http') as typeof import('./helpers/http');
      if (url.endsWith(Endpoints.refresh)) {
        refreshCalls += 1;
        expect(bodyOf(init)).toEqual({ refreshToken: 'refresh-1' });
        await refreshGate;
        return fakeResponse({ body: { accessToken: 'fresh', refreshToken: 'refresh-2' } });
      }
      return init.headers.Authorization === 'Bearer fresh'
        ? fakeResponse({ body: { ok: true, url } })
        : fakeResponse({ status: 401, body: { detail: 'Token expired' } });
    });
    (globalThis as { fetch: unknown }).fetch = fetchMock;

    const calls = [
      api<{ ok: boolean }>(Endpoints.orders, { auth: 'required' }),
      api<{ ok: boolean }>(Endpoints.favorites, { auth: 'required' }),
      api<{ ok: boolean }>(Endpoints.addresses, { auth: 'required' }),
    ];
    // Let all three hit their 401 before the refresh resolves.
    await new Promise((r) => setTimeout(r, 0));
    releaseRefresh();
    const results = await Promise.all(calls);

    expect(refreshCalls).toBe(1);
    expect(results.every((r) => r.ok)).toBe(true);
    expect(await getAccessToken()).toBe('fresh');
    expect(secure.get('sandos.refreshToken')).toBe('refresh-2');
  });

  test('a failed refresh wipes secure storage and ends the session', async () => {
    await setTokens('stale', 'revoked');
    useSession.setState({ status: 'authenticated' });
    const ended = jest.fn();
    const off = sessionEnded.on(ended);
    installFetch((url) =>
      url.endsWith(Endpoints.refresh) ? { status: 401, body: { detail: 'Refresh token revoked' } } : { status: 401, body: { detail: 'expired' } },
    );

    await expect(api(Endpoints.orders, { auth: 'required' })).rejects.toBeInstanceOf(ApiError);
    expect(secure.has('sandos.accessToken')).toBe(false);
    expect(secure.has('sandos.refreshToken')).toBe(false);
    __resetTokenMemory();
    expect(await getRefreshToken()).toBeNull();
    expect(ended).toHaveBeenCalledWith('refresh_failed');
    expect(useSession.getState().status).toBe('guest');
    off();
  });
});

describe('logout', () => {
  test('calls /auth/logout with the refresh token and wipes secure storage', async () => {
    await setTokens('acc', 'ref');
    useSession.setState({ status: 'authenticated', customer: { phone: '9876543210', loyaltyPoints: 5, totalOrders: 1 } });
    const fetchMock = installFetch((url) => (url.endsWith(Endpoints.logout) ? { body: { ok: true } } : undefined));

    await useSession.getState().signOut();

    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit & { headers: Record<string, string> }];
    expect(url).toBe(`${DEV_DEFAULT_SERVER_URL}/api/v1/app/auth/logout`);
    expect(init.headers.Authorization).toBe('Bearer acc');
    expect(bodyOf(init)).toEqual({ refreshToken: 'ref' });
    expect(secure.size).toBe(0);
    expect(useSession.getState()).toMatchObject({ status: 'guest', customer: null });
  });

  test('still wipes local credentials when the server is unreachable', async () => {
    await setTokens('acc', 'ref');
    (globalThis as { fetch: unknown }).fetch = jest.fn(async () => {
      throw new TypeError('Network request failed');
    });
    await useSession.getState().signOut();
    expect(secure.size).toBe(0);
  });
});

describe('server URL configuration', () => {
  test('strict validator accepts only http(s) URLs with a real host', () => {
    expect(validateServerUrl('http://192.168.1.6:8000')).toMatchObject({ ok: true, url: 'http://192.168.1.6:8000' });
    expect(validateServerUrl(' https://API.Sandos.app/ ')).toMatchObject({ ok: true, url: 'https://api.sandos.app' });
    expect(validateServerUrl('http://localhost:8000')).toMatchObject({ ok: true });
    for (const bad of [
      'ftp://192.168.1.6',
      'javascript:alert(1)',
      'file:///etc/hosts',
      'ws://192.168.1.6:8000',
      '192.168.1.6:8000',
      'http://',
      'http://999.1.1.1',
      'http://sandos',
      'http://-bad-.com',
      'http://192.168.1.6:70000',
      'http://user:pass@evil.com',
      'https://api.sandos.app?x=1',
      '',
    ]) {
      expect(validateServerUrl(bad).ok).toBe(false);
    }
    expect(validateServerUrl('ftp://x.com')).toMatchObject({ ok: false, error: 'Only http:// or https:// URLs are allowed' });
  });

  test('changing the server host wipes tokens; same host keeps them', async () => {
    await setTokens('acc', 'ref');
    const ended = jest.fn();
    const off = sessionEnded.on(ended);

    const samePath = await useServerConfig.getState().setBaseUrl('http://192.168.1.6:8000/');
    expect(samePath).toMatchObject({ ok: true, hostChanged: false });
    expect(secure.size).toBe(2);

    const moved = await useServerConfig.getState().setBaseUrl('https://staging.sandos.app');
    expect(moved).toMatchObject({ ok: true, hostChanged: true });
    expect(secure.size).toBe(0);
    expect(ended).toHaveBeenCalledWith('server_changed');
    expect(await AsyncStorage.getItem('sandos:server-url')).toBe('https://staging.sandos.app');
    expect(originOf('https://staging.sandos.app/api')).toBe('https://staging.sandos.app');

    const rejected = await useServerConfig.getState().setBaseUrl('ftp://evil.com');
    expect(rejected.ok).toBe(false);
    expect(useServerConfig.getState().baseUrl).toBe('https://staging.sandos.app');
    off();
  });
});

describe('redacting logger', () => {
  test('never prints JWTs, OTPs or phone numbers', () => {
    expect(redactString('Bearer eyJhbGciOi.eyJzdWIiOiI.sig for 9876543210 otp 482913')).not.toMatch(/eyJ|9876543210|482913/);
    expect(redact({ accessToken: 'x', phone: '9876543210', nested: { otp: '123456', city: 'Chennai' } })).toEqual({
      accessToken: '[redacted]',
      phone: '[redacted]',
      nested: { otp: '[redacted]', city: 'Chennai' },
    });
  });
});

describe('/ws/app live socket', () => {
  class FakeSocket implements SocketLike {
    static instances: FakeSocket[] = [];
    readyState = 0;
    sent: string[] = [];
    onopen: SocketLike['onopen'] = null;
    onmessage: SocketLike['onmessage'] = null;
    onclose: SocketLike['onclose'] = null;
    onerror: SocketLike['onerror'] = null;
    constructor(public url: string, public options: { headers: Record<string, string> }) {
      FakeSocket.instances.push(this);
    }
    send(d: string) {
      this.sent.push(d);
    }
    close() {
      this.readyState = 3;
    }
    open() {
      this.readyState = 1;
      this.onopen?.({});
    }
    drop() {
      this.readyState = 3;
      this.onclose?.({});
    }
  }

  beforeEach(() => {
    jest.useFakeTimers();
    FakeSocket.instances = [];
  });
  afterEach(() => jest.useRealTimers());

  test('authenticates by header + AUTH frame (never URL), pings every 20s, reconnects with backoff and catches up', async () => {
    const events: WsServerEvent[] = [];
    const onReconnect = jest.fn();
    const sock = new OrderSocket({
      baseUrl: 'https://api.sandos.app',
      getToken: async () => 'jwt-abc',
      onEvent: (e) => events.push(e),
      onReconnect,
      factory: (url, options) => new FakeSocket(url, options),
    });
    sock.start();
    await Promise.resolve();
    await Promise.resolve();

    const first = FakeSocket.instances[0]!;
    expect(first.url).toBe('wss://api.sandos.app/ws/app');
    expect(first.url).not.toContain('jwt-abc');
    expect(first.options.headers.Authorization).toBe('Bearer jwt-abc');

    first.open();
    expect(JSON.parse(first.sent[0]!)).toEqual({ type: 'AUTH', token: 'jwt-abc' });
    jest.advanceTimersByTime(20_000);
    expect(JSON.parse(first.sent[1]!)).toEqual({ type: 'PING' });

    first.onmessage?.({ data: JSON.stringify({ event: 'STATUS_UPDATED', orderId: 9, status: 'PREPARING' }) });
    first.onmessage?.({ data: 'not json' });
    first.onmessage?.({ data: JSON.stringify({ event: 'UNKNOWN' }) });
    expect(events).toEqual([{ event: 'STATUS_UPDATED', orderId: 9, status: 'PREPARING' }]);

    first.drop();
    expect(sock.backoffDelay(0)).toBe(1000);
    expect(sock.backoffDelay(3)).toBe(8000);
    expect(sock.backoffDelay(10)).toBe(30_000);
    jest.advanceTimersByTime(1000);
    await Promise.resolve();
    await Promise.resolve();
    const second = FakeSocket.instances[1]!;
    expect(second).toBeDefined();
    second.open();
    expect(onReconnect).toHaveBeenCalledTimes(1);
    sock.stop();
    expect(toWebSocketUrl('http://192.168.1.6:8000', '/ws/app')).toBe('ws://192.168.1.6:8000/ws/app');
  });
});
