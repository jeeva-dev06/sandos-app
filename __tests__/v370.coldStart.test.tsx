/**
 * v3.7 demo polish: white-label brand defaults, and the free-tier cold start: a sleeping server (timeout or
 * 502/503/504) shows a calm, translated "waking up" notice, polls /health/ready with backoff and reloads the
 * menu on its own; Try again still loads at once and an offline phone is reported straight away.
 */
import AsyncStorage from '@react-native-async-storage/async-storage';
import { Linking } from 'react-native';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { ApiError, __resetRefreshState, api } from '@/api/client';
import { clearTokens } from '@/auth/tokenStorage';
import { BrandConfig, supportContact } from '@/config/brand';
import { DEV_DEFAULT_SERVER_URL, PROD_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { DEFAULT_RIDER_NAME } from '@/domain/handoff';
import { BACKEND_BRANCH_FALLBACK, storeAnchorPoint } from '@/domain/maps';
import { razorpayCheckoutOptions } from '@/domain/payment';
import { en36 as en, ta36 as ta } from '@/i18n/stringsV36';
import {
  DEFAULT_WAKE_POLICY,
  awaitServerReady,
  checkServerReady,
  isServerWaking,
  useServerWake,
  wakeDelays,
} from '@/lib/coldStart';
import { __clearCatalogMemory } from '@/hooks/catalogCache';
import { HomeScreen } from '@/screens/HomeScreen';
import { telUrl } from '@/lib/links';
import { useToast } from '@/store/toast';
import LegalScreen from '../app/legal';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { isEnglish } from './helpers/audit';
import { catalog, store } from './helpers/fixtures';
import { installFetch } from './helpers/http';
import { renderWithProviders, testQueryClient } from './helpers/render';

const FAST = { budgetMs: 2_000, firstDelayMs: 10, maxDelayMs: 40 };

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  __clearCatalogMemory();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'guest', customer: null, signedInAt: null } as never);
  usePrefs.setState({ storeCode: store.code, locale: 'en' });
  useServerWake.getState().reset();
  useServerWake.setState({ policy: FAST });
});

afterEach(async () => {
  useServerWake.getState().reset();
  useServerWake.setState({ policy: DEFAULT_WAKE_POLICY });
  await act(async () => usePrefs.setState({ locale: 'en' }));
});

/* ── Brand config ─────────────────────────────────────────────────────────── */

describe('BrandConfig', () => {
  test('keeps the shipped defaults', () => {
    expect(BrandConfig.brandName).toBe('Sandos');
    expect(BrandConfig.fallbackBranch).toEqual({ code: 'THORAIPAKKAM', name: 'Thoraipakkam', area: 'Chennai', point: { lat: 12.9416, lng: 80.2362 } });
    expect(BrandConfig.branchAnchors).toHaveLength(7);
    expect(BrandConfig.support).toEqual({ phone: '18001234567', email: 'support@sandos.com', whatsappShareBase: 'whatsapp://send' });
    expect(BrandConfig.legalUrls).toEqual({ terms: 'https://sandos.com/terms', privacy: 'https://sandos.com/privacy', refund: 'https://sandos.com/refund' });
    expect(BrandConfig.productionApiUrl).toBe('https://sandos-backend.onrender.com');
    expect(BrandConfig.riderName).toBe('Sandos Delivery Partner');
    expect(BrandConfig.comboName).toBe('Sandos Combo');
  });

  test('feeds the map pin, rider name, merchant name and server default', () => {
    expect(BACKEND_BRANCH_FALLBACK).toEqual({ lat: 12.9416, lng: 80.2362 });
    expect(storeAnchorPoint(null)).toEqual(BrandConfig.fallbackBranch.point);
    expect(storeAnchorPoint({ code: 'ADY', name: 'Sandos Adyar' })).toEqual({ lat: 13.0012, lng: 80.2565 });
    // Live coordinates always win over the brand fallback.
    expect(storeAnchorPoint({ code: 'ADY', name: 'Sandos Adyar', storeLat: 13.1, storeLng: 80.3 })).toEqual({ lat: 13.1, lng: 80.3 });
    expect(DEFAULT_RIDER_NAME).toBe(BrandConfig.riderName);
    expect(PROD_DEFAULT_SERVER_URL).toBe(BrandConfig.productionApiUrl);
    const opts = razorpayCheckoutOptions({ key_id: 'rzp_test', razorpay_order_id: 'order_1', amount_paise: 100, currency: 'INR' } as never, { id: 1, tokenNumber: 'S-1' });
    expect(opts.name).toBe('Sandos');
  });

  test('support contact prefers the live store and falls back to the brand', () => {
    expect(supportContact(null)).toEqual({ phone: '18001234567', email: 'support@sandos.com' });
    expect(supportContact({ supportPhone: ' 9840012345 ', supportEmail: 'help@client.in' })).toEqual({ phone: '9840012345', email: 'help@client.in' });
    expect(supportContact({ supportPhone: '', supportEmail: null })).toEqual({ phone: '18001234567', email: 'support@sandos.com' });
  });
});

/* ── Cold start: pure logic ───────────────────────────────────────────────── */

describe('cold start detection and backoff', () => {
  test('sleeping-server failures are told apart from an offline phone', () => {
    expect(isServerWaking(new ApiError(503, 'x'))).toBe(true);
    expect(isServerWaking(new ApiError(502, 'x'))).toBe(true);
    expect(isServerWaking(new ApiError(504, 'x'))).toBe(true);
    expect(isServerWaking(new ApiError(0, 'x', true))).toBe(true);
    expect(isServerWaking(new ApiError(0, 'x'))).toBe(false);
    expect(isServerWaking(new ApiError(500, 'x'))).toBe(false);
    expect(isServerWaking(new ApiError(404, 'x'))).toBe(false);
    expect(isServerWaking(new Error('boom'))).toBe(false);
  });

  test('backoff doubles, caps and fits the ~45 s budget', () => {
    const delays = wakeDelays();
    expect(delays.slice(0, 3)).toEqual([1_500, 3_000, 6_000]);
    expect(Math.max(...delays)).toBe(6_000);
    const total = delays.reduce((a, b) => a + b, 0);
    expect(total).toBeLessThanOrEqual(45_000);
    expect(total).toBeGreaterThanOrEqual(40_000);
  });

  test('polls readiness until ready, and stops early when the phone is offline or the budget is spent', async () => {
    const slept: number[] = [];
    const answers: ('waking' | 'ready')[] = ['waking', 'waking', 'ready'];
    let i = 0;
    await expect(
      awaitServerReady({ policy: { budgetMs: 10_000, firstDelayMs: 100, maxDelayMs: 400 }, sleep: async (ms) => void slept.push(ms), check: async () => answers[i++] ?? 'waking' }),
    ).resolves.toBe(true);
    expect(slept).toEqual([100, 200, 400]);

    let calls = 0;
    await expect(awaitServerReady({ sleep: async () => undefined, check: async () => (calls++, 'offline') })).resolves.toBe(false);
    expect(calls).toBe(1);

    calls = 0;
    await expect(awaitServerReady({ policy: { budgetMs: 1_000, firstDelayMs: 200, maxDelayMs: 400 }, sleep: async () => undefined, check: async () => (calls++, 'waking') })).resolves.toBe(false);
    expect(calls).toBe(wakeDelays({ budgetMs: 1_000, firstDelayMs: 200, maxDelayMs: 400 }).length);
  });

  test('the readiness probe hits /health/ready at the server root', async () => {
    let status = 503;
    const fetchMock = installFetch((url) => (url.endsWith('/health/ready') ? { status, body: { status: status === 200 ? 'ready' : 'not_ready' } } : undefined));
    await expect(checkServerReady()).resolves.toBe('waking');
    status = 200;
    await expect(checkServerReady()).resolves.toBe('ready');
    expect(String(fetchMock.mock.calls[0][0])).toBe(`${DEV_DEFAULT_SERVER_URL}/health/ready`);
    status = 404; // a server without the route is awake
    await expect(checkServerReady()).resolves.toBe('ready');
    (globalThis as { fetch: unknown }).fetch = jest.fn(async () => {
      throw new TypeError('Network request failed');
    });
    await expect(checkServerReady()).resolves.toBe('offline');
  });

  test('a request cut off by the app timeout is marked as timed out', async () => {
    (globalThis as { fetch: unknown }).fetch = jest.fn(
      (_url: string, init: RequestInit) =>
        new Promise((_resolve, reject) => init.signal?.addEventListener('abort', () => reject(new Error('Aborted')))),
    );
    const err = await api('/api/v1/app/stores', { auth: 'none', timeoutMs: 20 }).catch((e: unknown) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect((err as ApiError).timedOut).toBe(true);
    expect(isServerWaking(err)).toBe(true);
  });
});

/* ── Cold start: Home ─────────────────────────────────────────────────────── */

function sleepingServer(readyAfter: number) {
  const s = { awake: false, readyChecks: 0, catalogCalls: 0 };
  const fetchMock = installFetch((url) => {
    if (url.endsWith('/health/ready')) {
      s.readyChecks += 1;
      if (s.readyChecks > readyAfter) s.awake = true;
      return s.awake ? { body: { status: 'ready', db_ok: true } } : { status: 503, body: { status: 'not_ready' } };
    }
    if (url.includes('/api/v1/app/catalog')) {
      s.catalogCalls += 1;
      return s.awake ? { body: catalog, headers: { ETag: '"v1"' } } : { status: 503, body: { status: 'not_ready' } };
    }
    if (url.includes('/api/v1/app/stores')) return { body: { stores: [store] } };
    return undefined;
  });
  return Object.assign(s, { fetchMock });
}

describe('Home cold start', () => {
  test('a 503 menu shows the wake-up notice, polls readiness and recovers on its own', async () => {
    const server = sleepingServer(2);
    await renderWithProviders(<HomeScreen />, testQueryClient());
    const notice = await screen.findByTestId('menu-waking');
    expect(notice).toHaveTextContent('Waking up kitchen server, retrying…', { exact: false });
    await waitFor(() => expect(screen.queryByTestId('menu-waking')).toBeNull(), { timeout: 4_000 });
    expect(await screen.findByText(catalog.items[0]!.name)).toBeTruthy();
    expect(server.readyChecks).toBeGreaterThanOrEqual(3);
    expect(server.catalogCalls).toBeGreaterThanOrEqual(2);
  });

  test('Try again loads at once instead of waiting for the next readiness poll', async () => {
    useServerWake.setState({ policy: { budgetMs: 60_000, firstDelayMs: 30_000, maxDelayMs: 30_000 } });
    const server = sleepingServer(Number.MAX_SAFE_INTEGER);
    await renderWithProviders(<HomeScreen />, testQueryClient());
    const notice = await screen.findByTestId('menu-waking');
    server.awake = true;
    await act(async () => {
      fireEvent.press(within(notice).getByText('Try again'));
    });
    expect(await screen.findByText(catalog.items[0]!.name)).toBeTruthy();
    expect(screen.queryByTestId('menu-waking')).toBeNull();
    expect(server.readyChecks).toBe(0);
  });

  test('an offline phone is reported straight away, without polling', async () => {
    const fetchMock = jest.fn(async (_url: string): Promise<Response> => {
      throw new TypeError('Network request failed');
    });
    (globalThis as { fetch: unknown }).fetch = fetchMock;
    await renderWithProviders(<HomeScreen />, testQueryClient());
    await waitFor(() => expect(useServerWake.getState().waking).toBe(false));
    expect(screen.queryByTestId('menu-waking')).toBeNull();
    expect(fetchMock.mock.calls.some(([u]) => String(u).endsWith('/health/ready'))).toBe(false);
  });

  test('the wake-up notice reads in Tamil with no English left', async () => {
    sleepingServer(Number.MAX_SAFE_INTEGER);
    useServerWake.setState({ policy: { budgetMs: 60_000, firstDelayMs: 30_000, maxDelayMs: 30_000 } });
    await act(async () => usePrefs.setState({ locale: 'ta' }));
    await renderWithProviders(<HomeScreen />, testQueryClient());
    await screen.findByTestId('menu-waking');
    const tamil = ta['coldstart.waking'];
    expect(en['coldstart.waking']).toBe('Waking up kitchen server, retrying…');
    expect(tamil).toBeTruthy();
    expect(/[A-Za-z]/.test(tamil)).toBe(false);
    expect(isEnglish(tamil)).toBe(false);
    expect(screen.getByText(tamil)).toBeTruthy();
    expect(screen.queryByText('Waking up kitchen server, retrying…')).toBeNull();
  });
});

/* ── Legal & FSSAI screen (end to end) ────────────────────────────────────── */

describe('Legal & FSSAI screen', () => {
  const liveStore = { ...store, fssaiLicense: '12423008001942', supportPhone: '+91 98400-12345', supportEmail: 'care@sandos.in' };

  function legalServer(over: { stores?: unknown[]; config?: Record<string, unknown> | null } = {}) {
    return installFetch((url) => {
      if (url.includes('/api/v1/app/stores')) return { body: { stores: over.stores ?? [liveStore] } };
      if (url.includes('/api/v1/app/config')) return over.config === null ? { status: 500, body: {} } : { body: { maintenanceMode: false, forceUpdate: false, ...(over.config ?? {}) } };
      if (url.includes('/api/v1/app/catalog')) return { body: catalog };
      return undefined;
    });
  }

  let open: jest.SpyInstance;
  beforeEach(() => {
    open = jest.spyOn(Linking, 'openURL').mockResolvedValue(undefined);
    useToast.setState({ message: null } as never);
  });
  afterEach(() => open.mockRestore());

  test('shows the FSSAI card and opens the live store contact and server policy links', async () => {
    legalServer({ config: { termsUrl: 'https://client.in/terms', privacyUrl: 'https://client.in/privacy', cancellationPolicyUrl: 'https://client.in/refund' } });
    await renderWithProviders(<LegalScreen />, testQueryClient());
    const card = await screen.findByTestId('legal-fssai');
    expect(within(card).getByText('FSSAI License')).toBeTruthy();
    expect(within(card).getByText('License No. 12423008001942')).toBeTruthy();
    expect(within(card).getByText(liveStore.name)).toBeTruthy();
    expect(screen.getByText('Call Support')).toBeTruthy();
    expect(screen.getByText('Email Support')).toBeTruthy();

    await act(async () => fireEvent.press(screen.getByTestId('legal-call')));
    expect(open).toHaveBeenLastCalledWith('tel:+919840012345');
    await act(async () => fireEvent.press(screen.getByTestId('legal-email')));
    expect(open).toHaveBeenLastCalledWith('mailto:care@sandos.in');
    await waitFor(() => expect(screen.getByTestId('legal-terms')).toBeTruthy());
    await act(async () => fireEvent.press(screen.getByTestId('legal-terms')));
    await waitFor(() => expect(open).toHaveBeenLastCalledWith('https://client.in/terms'));
    await act(async () => fireEvent.press(screen.getByTestId('legal-privacy')));
    expect(open).toHaveBeenLastCalledWith('https://client.in/privacy');
    await act(async () => fireEvent.press(screen.getByTestId('legal-refund')));
    expect(open).toHaveBeenLastCalledWith('https://client.in/refund');
    expect(useToast.getState().message).toBeNull();
  });

  test('falls back to the brand contact and policy links when the server sends none', async () => {
    legalServer({ stores: [{ ...store, fssaiLicense: null }], config: null });
    await renderWithProviders(<LegalScreen />, testQueryClient());
    await screen.findByTestId('legal-call');
    await act(async () => fireEvent.press(screen.getByTestId('legal-call')));
    expect(open).toHaveBeenLastCalledWith(`tel:${BrandConfig.support.phone}`);
    await act(async () => fireEvent.press(screen.getByTestId('legal-email')));
    expect(open).toHaveBeenLastCalledWith(`mailto:${BrandConfig.support.email}`);
    await act(async () => fireEvent.press(screen.getByTestId('legal-terms')));
    expect(open).toHaveBeenLastCalledWith(BrandConfig.legalUrls.terms);
    await act(async () => fireEvent.press(screen.getByTestId('legal-privacy')));
    expect(open).toHaveBeenLastCalledWith(BrandConfig.legalUrls.privacy);
    await act(async () => fireEvent.press(screen.getByTestId('legal-refund')));
    expect(open).toHaveBeenLastCalledWith(BrandConfig.legalUrls.refund);
    expect(screen.queryByTestId('legal-fssai')).toBeNull();
  });

  test('an empty licence number hides the card instead of crashing', async () => {
    legalServer({ stores: [{ ...store, fssaiLicense: '   ' }] });
    await renderWithProviders(<LegalScreen />, testQueryClient());
    await screen.findByTestId('legal-call');
    await waitFor(() => expect(screen.queryByTestId('legal-fssai')).toBeNull());
  });

  test('with no saved branch it still shows the active branch licence', async () => {
    usePrefs.setState({ storeCode: null });
    legalServer();
    await renderWithProviders(<LegalScreen />, testQueryClient());
    expect(await screen.findByText('License No. 12423008001942')).toBeTruthy();
  });

  test('a phone that cannot open the link says so (in Tamil too)', async () => {
    open.mockRejectedValue(new Error('no handler'));
    await act(async () => usePrefs.setState({ locale: 'ta' }));
    legalServer();
    await renderWithProviders(<LegalScreen />, testQueryClient());
    expect(await screen.findByText('FSSAI உரிமம்')).toBeTruthy();
    expect(screen.getByText('உரிம எண் 12423008001942')).toBeTruthy();
    expect(screen.getByText('ஆதரவை அழை')).toBeTruthy();
    expect(screen.getByText('மின்னஞ்சல் அனுப்பு')).toBeTruthy();
    await act(async () => fireEvent.press(screen.getByTestId('legal-call')));
    await waitFor(() => expect(useToast.getState().message).toBe('இதை உங்கள் போனில் திறக்க முடியவில்லை.'));
    for (const key of ['legal.fssaiTitle', 'legal.licenseNo', 'legal.call', 'legal.email', 'legal.openFailed'] as const) {
      expect(/[A-Za-z]/.test(ta[key].replace('FSSAI', '').replace(/\{\w+\}/g, ''))).toBe(false);
    }
  });

  test('support numbers are dialled without spaces or dashes', () => {
    expect(telUrl('1800 123 4567')).toBe('tel:18001234567');
    expect(telUrl('+91-98400 12345')).toBe('tel:+919840012345');
  });
});
