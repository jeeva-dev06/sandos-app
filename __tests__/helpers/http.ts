/** Minimal fetch Response double — no reliance on Node's undici globals. */
export interface FakeResponseInit {
  status?: number;
  body?: unknown;
  headers?: Record<string, string>;
}

export function fakeResponse({ status = 200, body, headers = {} }: FakeResponseInit = {}) {
  const lower = Object.fromEntries(Object.entries(headers).map(([k, v]) => [k.toLowerCase(), v]));
  return {
    status,
    ok: status >= 200 && status < 300,
    headers: { get: (k: string) => lower[k.toLowerCase()] ?? null },
    text: async () => (body === undefined ? '' : JSON.stringify(body)),
  } as unknown as Response;
}

export type Route = (url: string, init: RequestInit & { headers?: Record<string, string> }) => FakeResponseInit | undefined;

/** Installs a global fetch mock that dispatches to `route`. */
export function installFetch(route: Route): jest.Mock {
  const mock = jest.fn(async (url: string, init: RequestInit = {}) => {
    const res = route(String(url), init as RequestInit & { headers?: Record<string, string> });
    if (!res) return fakeResponse({ status: 404, body: { detail: 'Not found' } });
    return fakeResponse(res);
  });
  (globalThis as { fetch: unknown }).fetch = mock;
  return mock;
}

export const bodyOf = (init: RequestInit | undefined): unknown => (init?.body ? JSON.parse(String(init.body)) : undefined);
