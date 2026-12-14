/**
 * v3.3.1 parity with Android: decluttered Home (filter rail, Vibes, Your Usual, HAPPY15), Google Maps /
 * Places (precision-5 polyline, pre-dispatch phases, Places session, 600 ms pin-drop debounce, engine label)
 * and Razorpay UPI (Bearer on every payment call, OTP sign-in instead of "Not authenticated", the checkout
 * state machine).
 */
import { ApiError, __resetRefreshState } from '@/api/client';
import { Endpoints } from '@/api/types';
import { V33Endpoints, isValidTip, TIP_PRESETS, type PaymentStatusReply, type RazorpayOrder } from '@/api/v33';
import { clearTokens, setTokens, __resetTokenMemory } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import {
  NO_FILTERS,
  activeCount,
  clearedChips,
  dedupeUsual,
  deferUsualFromLead,
  filterHomeMenu,
  happyHourCode,
  isExpressDish,
  isNarrowed,
  isPromoApplied,
  istDate,
  showPromoPill,
  toggleChip,
  usualDishIds,
  vibeCounts,
  withoutUsual,
} from '@/domain/homeFilters';
import {
  BACKEND_BRANCH_FALLBACK,
  PlacesSession,
  REVERSE_GEOCODE_DEBOUNCE_MS,
  ReverseGeocodeDebouncer,
  boundsOf,
  decodePolyline,
  encodePolyline,
  isValidSessionToken,
  mapsEngineFor,
  mapsEngineLabel,
  phaseShowsRider,
  riderMapPhase,
  riderPoint,
  routeBody,
  routeLine,
  storeAnchorPoint,
  uuidV4,
} from '@/domain/maps';
import {
  IDLE,
  cashMethodFor,
  gatewayErrorResult,
  interruptFor,
  needsGateway,
  onGatewayResult,
  onServerStatus,
  onlinePaymentAvailable,
  razorpayCheckoutOptions,
  showTestModeBadge,
  type PayStep,
} from '@/domain/payment';
import { en, ta } from '@/i18n/strings';
import { en33, ta33 } from '@/i18n/stringsV33';
import { webCheckoutHtml, webMessageResult } from '@/lib/razorpay';
import { useSession } from '@/store/session';
import { usePayment } from '@/store/payment';
import { catalog, makeItem, makeOrder } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';
import { keyTail, sanitiseMapsKey } from '../app.config';

/* ── Home: filter rail, Vibes, Your Usual, HAPPY15 ────────────────────────── */

describe('Home v3.2 filter rail', () => {
  const cats = [
    { id: 10, name: 'Sandos' },
    { id: 20, name: 'Fries & Sides' },
  ];
  const vegCheap = makeItem({ id: 1, name: 'Paneer Melt', isVeg: true, price: 179, isBestseller: true, prepTimeMins: 15 });
  const vegPricey = makeItem({ id: 2, name: 'Paneer Feast', isVeg: true, price: 329, prepTimeMins: 18 });
  const chickenQuick = makeItem({ id: 3, name: 'Spicy Chicken Bites', isVeg: false, price: 189, prepTimeMins: 8, spiceLevel: 'SPICY' });
  const fries = makeItem({ id: 4, categoryId: 20, name: 'Masala Fries', isVeg: true, price: 99, prepTimeMins: null as never });
  const menu = [vegCheap, vegPricey, chickenQuick, fries];

  test('chips stack (AND), Clear (n) counts chips + vibe and keeps search/category', () => {
    let f = toggleChip(NO_FILTERS, 'veg');
    f = toggleChip(f, 'under199');
    expect(filterHomeMenu(menu, cats, f).map((i) => i.id)).toEqual([1, 4]);
    f = { ...f, vibe: 'RAINY_COMFORT', query: 'melt' };
    expect(activeCount(f)).toBe(3);
    const cleared = clearedChips(f);
    expect(activeCount(cleared)).toBe(0);
    expect(cleared.query).toBe('melt');
    expect(isNarrowed(cleared)).toBe(true);
    expect(toggleChip(toggleChip(NO_FILTERS, 'veg'), 'veg').chips).toEqual([]);
  });

  test('10-Min Express uses prep time, else a quick category', () => {
    expect(isExpressDish(chickenQuick)).toBe(true);
    expect(isExpressDish(vegCheap)).toBe(false);
    expect(isExpressDish(fries, 'Fries & Sides')).toBe(true);
    expect(isExpressDish({ ...chickenQuick, isAvailable: false })).toBe(false);
    expect(filterHomeMenu(menu, cats, toggleChip(NO_FILTERS, 'express')).map((i) => i.id)).toEqual([3, 4]);
  });

  test('Vibes sheet counts respect the chips already on', () => {
    const all = vibeCounts(menu, cats, NO_FILTERS);
    expect(all.SPICY_FIERY).toBe(1);
    expect(all.HIGH_PROTEIN).toBeGreaterThanOrEqual(3); // paneer ×2 + chicken
    const veg = vibeCounts(menu, cats, toggleChip(NO_FILTERS, 'veg'));
    expect(veg.SPICY_FIERY).toBe(0);
  });

  test('Your Usual is de-duplicated and kept out of the lead cards', () => {
    expect(dedupeUsual([{ menuItemId: 3 }, { menuItemId: 3 }, { menuItemId: 1 }]).map((u) => u.menuItemId)).toEqual([3, 1]);
    const ids = usualDishIds(
      [
        { menuItemId: 1, isAvailable: true },
        { menuItemId: 99, isAvailable: true }, // not on this menu
        { menuItemId: 2, isAvailable: false },
      ],
      menu,
    );
    expect([...ids]).toEqual([1]);
    expect(withoutUsual(menu, ids).map((i) => i.id)).toEqual([2, 3, 4]);
    expect(deferUsualFromLead(menu, ids).map((i) => i.id)).toEqual([2, 3, 1, 4]);
  });

  test('HAPPY15 pill: only while live, applied in cart or quote, hidden for the day once dismissed', () => {
    expect(happyHourCode({ enabled: true, live_now: true, discount_percent: 15, offer_code: ' happy15 ' })).toBe('HAPPY15');
    expect(happyHourCode({ enabled: true, live_now: false, discount_percent: 15, offer_code: 'HAPPY15' })).toBeNull();
    expect(isPromoApplied('happy15', null, 'HAPPY15')).toBe(true);
    expect(isPromoApplied(null, 'HAPPY15', 'HAPPY15')).toBe(true);
    expect(isPromoApplied('WELCOME', null, 'HAPPY15')).toBe(false);
    const today = istDate(new Date('2026-12-14T20:00:00Z')); // 01:30 IST next day
    expect(today).toBe('2026-12-15');
    expect(showPromoPill('HAPPY15', null, today)).toBe(true);
    expect(showPromoPill('HAPPY15', `HAPPY15:${today}`, today)).toBe(false);
    expect(showPromoPill('HAPPY15', 'HAPPY15:2026-12-14', today)).toBe(true);
    expect(showPromoPill(null, null, today)).toBe(false);
  });

  test('catalog fixture still filters to something under every single chip', () => {
    for (const chip of ['veg', 'under199'] as const) {
      expect(filterHomeMenu(catalog.items, catalog.categories, toggleChip(NO_FILTERS, chip)).length).toBeGreaterThan(0);
    }
  });
});

/* ── Maps: polyline, bounds, kitchen pin, phases, Places, pin-drop ────────── */

describe('Google Maps parity', () => {
  test('precision-5 polyline: Google reference string and round trip', () => {
    const ref = '_p~iF~ps|U_ulLnnqC_mqNvxq`@';
    expect(decodePolyline(ref)).toEqual([
      { lat: 38.5, lng: -120.2 },
      { lat: 40.7, lng: -120.95 },
      { lat: 43.252, lng: -126.453 },
    ]);
    const pts = [
      { lat: 12.9416, lng: 80.2362 },
      { lat: 12.95123, lng: 80.24001 },
      { lat: 12.96, lng: 80.25 },
    ];
    expect(decodePolyline(encodePolyline(pts))).toEqual(pts);
    expect(decodePolyline('')).toEqual([]);
  });

  test('route line falls back to a straight dashed line when there is no road route', () => {
    const a = { lat: 12.9, lng: 80.2 };
    const b = { lat: 12.95, lng: 80.25 };
    expect(routeLine(null, a, b)).toEqual([a, b]);
    expect(routeBody(a, b)).toEqual(expect.objectContaining({ origin: a, destination: b }));
    expect(routeBody(a, { lat: 0, lng: 0 })).toBeNull();
    const bounds = boundsOf([a, b, null]);
    expect(bounds!.north).toBeGreaterThanOrEqual(12.95);
    expect(bounds!.west).toBeLessThanOrEqual(80.2);
  });

  test('kitchen pin: real coordinates, else the Thoraipakkam fallback', () => {
    expect(BACKEND_BRANCH_FALLBACK).toEqual({ lat: 12.9416, lng: 80.2362 });
    expect(storeAnchorPoint(null)).toEqual(BACKEND_BRANCH_FALLBACK);
    expect(storeAnchorPoint({ code: 'XYZ', name: 'X', storeLat: 13.01, storeLng: 80.22 })).toEqual({ lat: 13.01, lng: 80.22 });
    expect(storeAnchorPoint({ code: 'ADY', name: 'Sandos Adyar' })).toEqual({ lat: 13.0012, lng: 80.2565 });
    expect(storeAnchorPoint({ code: 'ZZZ', name: 'Unknown' })).toEqual(BACKEND_BRANCH_FALLBACK);
  });

  test('pre-dispatch phases: no rider marker until OUT_FOR_DELIVERY or a live fix', () => {
    const o = (status: string, extra: object = {}) => ({ status, deliveryPartnerName: null, riderLocation: null, ...extra }) as never;
    expect(riderMapPhase(o('PREPARING'))).toBe('KITCHEN_PREPPING');
    expect(riderMapPhase(o('READY'))).toBe('AWAITING_RIDER');
    expect(riderMapPhase(o('PREPARING', { deliveryPartnerName: 'Ravi' }))).toBe('AWAITING_RIDER');
    expect(riderMapPhase(o('OUT_FOR_DELIVERY'))).toBe('ROUTE_ACTIVE');
    expect(riderMapPhase(o('OUT_FOR_DELIVERY', { riderLocation: { lat: 12.95, lng: 80.24 } }))).toBe('LIVE_GPS');
    expect(riderMapPhase(o('COMPLETED'))).toBe('DELIVERED');
    expect(phaseShowsRider('KITCHEN_PREPPING')).toBe(false);
    expect(phaseShowsRider('AWAITING_RIDER')).toBe(false);
    const line = [
      { lat: 12.9, lng: 80.2 },
      { lat: 13.0, lng: 80.2 },
    ];
    expect(riderPoint({ ...(o('READY') as object), progressPercent: 90 } as never, line)).toBeNull();
    const mid = riderPoint({ ...(o('OUT_FOR_DELIVERY') as object), progressPercent: 80 } as never, line)!;
    expect(mid.lat).toBeCloseTo(12.95, 3);
  });

  test('Places session: one UUID v4 token per search, ended by place details', () => {
    let n = 0;
    const s = new PlacesSession(() => uuidV4((k) => Uint8Array.from({ length: k }, (_, i) => (i + n++) & 0xff)));
    const t1 = s.tokenForQuery();
    expect(t1).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(isValidSessionToken(t1)).toBe(true);
    expect(s.tokenForQuery()).toBe(t1);
    expect(s.finish()).toBe(t1);
    expect(s.isOpen).toBe(false);
    expect(s.tokenForQuery()).not.toBe(t1);
    expect(isValidSessionToken('bad token!')).toBe(false);
  });

  test('pin-drop reverse geocode waits 600 ms after the last move and skips tiny moves', async () => {
    jest.useFakeTimers();
    try {
      const lookup = jest.fn(async (p: { lat: number }) => `addr ${p.lat}`);
      const onResult = jest.fn();
      const d = new ReverseGeocodeDebouncer(lookup, onResult);
      expect(REVERSE_GEOCODE_DEBOUNCE_MS).toBe(600);
      d.submit({ lat: 12.9, lng: 80.2 });
      jest.advanceTimersByTime(300);
      d.submit({ lat: 12.91, lng: 80.2 });
      jest.advanceTimersByTime(599);
      expect(lookup).not.toHaveBeenCalled();
      jest.advanceTimersByTime(1);
      await Promise.resolve();
      await Promise.resolve();
      expect(lookup).toHaveBeenCalledTimes(1);
      expect(onResult).toHaveBeenCalledWith({ lat: 12.91, lng: 80.2 }, 'addr 12.91');
      // ~1 m away: not looked up again.
      expect(d.submit({ lat: 12.91001, lng: 80.2 })).toBe(false);
      d.markKnown({ lat: 13.0, lng: 80.3 });
      expect(d.submit({ lat: 13.0, lng: 80.30001 })).toBe(false);
    } finally {
      jest.useRealTimers();
    }
  });

  test('engine choice and masked diagnostic line', () => {
    expect(mapsEngineFor(true, 'ios')).toBe('google');
    expect(mapsEngineFor(false, 'ios')).toBe('apple');
    expect(mapsEngineFor(false, 'android')).toBe('none');
    const g = mapsEngineLabel('google', 'wxyz');
    expect(g).toContain('Google Maps');
    expect(g).toContain('wxyz');
    expect(mapsEngineLabel('apple', null)).toBe('Maps: Apple Maps fallback (no GOOGLE_MAPS_API_KEY)');
  });

  test('app.config key sanitising never exposes more than a short tail', () => {
    expect(sanitiseMapsKey('  "AIzaSyTEST_key-123"\n')).toBe('AIzaSyTEST_key-123');
    expect(sanitiseMapsKey(undefined)).toBe('');
    expect(keyTail('AIzaSyTEST_key-123')).toBe('-123');
    expect(keyTail('abcd').length).toBeLessThanOrEqual(2);
    expect(keyTail('')).toBe('');
  });
});

/* ── Razorpay: pure state machine ─────────────────────────────────────────── */

const rzp: RazorpayOrder = {
  razorpay_order_id: 'order_RZP1',
  amount_paise: 34900,
  currency: 'INR',
  key_id: 'key_placeholder',
  order_id: 9001,
  mode: 'test',
};
const paidReply = (over: Partial<PaymentStatusReply> = {}): PaymentStatusReply => ({
  order_id: 9001,
  payment_status: 'PAID',
  is_paid: true,
  payment_method: 'ONLINE_UPI',
  amount_due_paise: 0,
  ...over,
});

describe('Razorpay checkout state machine', () => {
  const order = makeOrder({ paymentMethod: 'ONLINE_UPI' as never, paymentStatus: 'PENDING' as never, amountPayable: 349 });
  const awaiting: PayStep = { kind: 'awaiting', order, rzp, opened: true };

  test('config: test-mode badge and availability', () => {
    expect(showTestModeBadge({ razorpay_enabled: true, mode: 'test' })).toBe(true);
    expect(showTestModeBadge({ razorpay_enabled: true, mode: 'live' })).toBe(false);
    expect(onlinePaymentAvailable({ razorpay_enabled: false, mode: 'test' })).toBe(false);
    expect(onlinePaymentAvailable(null)).toBe(true);
  });

  test('wallet covering the whole bill bypasses the gateway', () => {
    expect(needsGateway(order)).toBe(true);
    expect(needsGateway({ ...order, amountPayable: 0 })).toBe(false);
    expect(needsGateway({ ...order, paymentStatus: 'PAID' as never })).toBe(false);
  });

  test('gateway results: success → verifying, cancel / fail / bad signature → interrupted', () => {
    const ok = onGatewayResult(awaiting, { kind: 'success', paymentId: 'pay_1', razorpayOrderId: 'order_RZP1', signature: 'sig' });
    expect(ok.kind).toBe('verifying');
    const mismatch = onGatewayResult(awaiting, { kind: 'success', paymentId: 'pay_1', razorpayOrderId: 'order_OTHER', signature: 'sig' });
    expect(mismatch).toEqual(expect.objectContaining({ kind: 'interrupted', reason: 'UNVERIFIED' }));
    expect(onGatewayResult(awaiting, { kind: 'cancelled' })).toEqual(expect.objectContaining({ reason: 'CANCELLED' }));
    expect(onGatewayResult(awaiting, { kind: 'failed', code: 1, description: 'Bank declined' })).toEqual(
      expect.objectContaining({ reason: 'FAILED', detail: 'Bank declined' }),
    );
    // A stale callback is ignored.
    expect(onGatewayResult(IDLE, { kind: 'cancelled' })).toBe(IDLE);
  });

  test('server status: paid moves on, unpaid keeps the cart', () => {
    const paid = onServerStatus(order, paidReply());
    expect(paid.kind).toBe('paid');
    expect(onServerStatus(order, paidReply({ is_paid: false, payment_status: 'PENDING' }))).toEqual(
      expect.objectContaining({ kind: 'interrupted', reason: 'UNVERIFIED' }),
    );
  });

  test('SDK error codes: iOS cancel is 2, Android cancel is 0', () => {
    expect(gatewayErrorResult(2, 'Payment cancelled by user', 'ios')).toEqual({ kind: 'cancelled' });
    expect(gatewayErrorResult(2, null, 'ios')).toEqual({ kind: 'cancelled' });
    expect(gatewayErrorResult(0, null, 'android')).toEqual({ kind: 'cancelled' });
    expect(gatewayErrorResult(2, null, 'android')).toEqual(expect.objectContaining({ kind: 'failed', code: 2 }));
    expect(
      gatewayErrorResult(1, JSON.stringify({ error: { description: 'UPI app declined', reason: 'payment_failed' } }), 'ios'),
    ).toEqual({ kind: 'failed', code: 1, description: 'UPI app declined' });
  });

  test('a 401 asks for an OTP sign-in, never a raw "Not authenticated"', () => {
    expect(interruptFor(401, 'NOT_STARTED')).toBe('SIGN_IN');
    expect(interruptFor(500, 'NOT_STARTED')).toBe('NOT_STARTED');
    expect(cashMethodFor('DELIVERY')).toBe('COD');
    expect(cashMethodFor('PICKUP')).toBe('PAY_AT_PICKUP');
  });

  test('checkout options put UPI first and tag the Sandos order', () => {
    const opts = razorpayCheckoutOptions(rzp, order) as Record<string, unknown>;
    expect(opts.order_id).toBe('order_RZP1');
    expect(opts.amount).toBe(34900);
    expect(JSON.stringify(opts.notes)).toContain(String(order.id));
    expect(JSON.stringify(opts)).toContain('upi');
  });

  test('web fallback: options cannot break out of the script; messages parse', () => {
    const html = webCheckoutHtml({ name: '</script><script>alert(1)</script>' });
    expect(html).not.toContain('</script><script>alert(1)');
    expect(webMessageResult(JSON.stringify({ type: 'dismiss' }))).toEqual({ kind: 'cancelled' });
    expect(
      webMessageResult(
        JSON.stringify({ type: 'success', data: { razorpay_payment_id: 'pay_9', razorpay_order_id: 'order_RZP1', razorpay_signature: 's' } }),
      ),
    ).toEqual({ kind: 'success', paymentId: 'pay_9', razorpayOrderId: 'order_RZP1', signature: 's' });
    expect(webMessageResult(JSON.stringify({ type: 'error', code: 1 }))).toBeNull();
    expect(webMessageResult('not json')).toBeNull();
  });
});

/* ── Razorpay: the store against a fake server ────────────────────────────── */

describe('usePayment against the server', () => {
  const body = {
    clientOrderId: 'c-1',
    storeCode: 'ANNA',
    fulfillmentType: 'PICKUP',
    paymentMethod: 'ONLINE_UPI',
    items: [{ menuItemId: 1, quantity: 1 }],
  } as never;
  const unpaid = makeOrder({ id: 77, paymentMethod: 'ONLINE_UPI' as never, paymentStatus: 'PENDING' as never, amountPayable: 349 });

  beforeEach(async () => {
    __resetRefreshState();
    await clearTokens();
    __resetTokenMemory();
    useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
    useSession.setState({ status: 'guest', customer: null });
    usePayment.getState().reset();
    usePayment.setState({ config: { razorpay_enabled: true, mode: 'test' } });
  });

  test('a guest is sent to OTP sign-in before any order is placed', async () => {
    const fetchMock = installFetch(() => undefined);
    await usePayment.getState().start(body, false, jest.fn());
    const s = usePayment.getState();
    expect(s.step).toEqual(expect.objectContaining({ kind: 'interrupted', reason: 'SIGN_IN', detail: null }));
    expect(s.resumeAfterSignIn).toBe(true);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  test('every Razorpay call carries the Bearer token; paid only after verify', async () => {
    await setTokens('acc-1', 'ref-1');
    const seen: { url: string; auth?: string; body: unknown }[] = [];
    installFetch((url, init) => {
      seen.push({ url, auth: init.headers?.Authorization, body: bodyOf(init) });
      if (url.endsWith(Endpoints.orders)) return { body: { order: unpaid } };
      if (url.endsWith(V33Endpoints.razorpayCreateOrder)) return { body: { ...rzp, order_id: 77 } };
      if (url.endsWith(V33Endpoints.razorpayVerify)) return { body: paidReply({ order_id: 77 }) };
      return undefined;
    });
    const onPaid = jest.fn();
    await usePayment.getState().start(body, true, onPaid);
    expect(usePayment.getState().step.kind).toBe('awaiting');
    expect(onPaid).not.toHaveBeenCalled();
    await usePayment
      .getState()
      .handleGatewayResult({ kind: 'success', paymentId: 'pay_1', razorpayOrderId: 'order_RZP1', signature: 'sig' });
    expect(usePayment.getState().step.kind).toBe('paid');
    expect(onPaid).toHaveBeenCalledTimes(1);
    const rzpCalls = seen.filter((c) => c.url.includes('/api/v1/payments/razorpay/'));
    expect(rzpCalls).toHaveLength(2);
    for (const c of rzpCalls) expect(c.auth).toBe('Bearer acc-1');
    expect(seen.find((c) => c.url.endsWith(Endpoints.orders))!.body).toEqual(expect.objectContaining({ paymentMethod: 'ONLINE_UPI' }));
    expect(seen.find((c) => c.url.endsWith(V33Endpoints.razorpayVerify))!.body).toEqual({
      order_id: 77,
      razorpay_order_id: 'order_RZP1',
      razorpay_payment_id: 'pay_1',
      razorpay_signature: 'sig',
    });
  });

  test('an expired session (401 after refresh fails) becomes SIGN_IN with no raw server text', async () => {
    await setTokens('stale', 'ref-x');
    installFetch((url) => {
      if (url.endsWith(Endpoints.orders)) return { body: { order: unpaid } };
      return { status: 401, body: { detail: 'Not authenticated' } };
    });
    await usePayment.getState().start(body, true, jest.fn());
    const step = usePayment.getState().step;
    expect(step).toEqual(expect.objectContaining({ kind: 'interrupted', reason: 'SIGN_IN', detail: null }));
    expect(JSON.stringify(step)).not.toContain('Not authenticated');
    expect(usePayment.getState().resumeAfterSignIn).toBe(true);
  });

  test('retry reuses the same unpaid order; cancel then retry opens a fresh attempt', async () => {
    await setTokens('acc-1', 'ref-1');
    let placed = 0;
    let created = 0;
    installFetch((url) => {
      if (url.endsWith(Endpoints.orders)) return (placed++, { body: { order: unpaid } });
      if (url.endsWith(V33Endpoints.razorpayCreateOrder)) return (created++, { body: rzp });
      if (url.endsWith(V33Endpoints.razorpayStatus(77))) return { body: paidReply({ order_id: 77, is_paid: false }) };
      return undefined;
    });
    await usePayment.getState().start(body, true, jest.fn());
    await usePayment.getState().handleGatewayResult({ kind: 'cancelled' });
    expect(usePayment.getState().step).toEqual(expect.objectContaining({ kind: 'interrupted', reason: 'CANCELLED' }));
    await usePayment.getState().retry();
    expect(usePayment.getState().step.kind).toBe('awaiting');
    // Same clientOrderId again: still the same order.
    usePayment.setState({ step: IDLE });
    await usePayment.getState().start(body, true, jest.fn());
    expect(placed).toBe(1);
    expect(created).toBe(3);
  });

  test('wallet covering the bill finishes without opening Razorpay', async () => {
    await setTokens('acc-1', 'ref-1');
    const fetchMock = installFetch((url) =>
      url.endsWith(Endpoints.orders) ? { body: { order: { ...unpaid, amountPayable: 0, paymentStatus: 'PAID' } } } : undefined,
    );
    const onPaid = jest.fn();
    await usePayment.getState().start(body, true, onPaid);
    expect(usePayment.getState().step.kind).toBe('paid');
    expect(onPaid).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls.some(([u]) => String(u).includes('/razorpay/'))).toBe(false);
  });

  test('a lost verify reply is recovered through status', async () => {
    await setTokens('acc-1', 'ref-1');
    installFetch((url) => {
      if (url.endsWith(Endpoints.orders)) return { body: { order: unpaid } };
      if (url.endsWith(V33Endpoints.razorpayCreateOrder)) return { body: rzp };
      if (url.endsWith(V33Endpoints.razorpayVerify)) return { status: 502, body: { detail: 'Bad gateway' } };
      if (url.endsWith(V33Endpoints.razorpayStatus(77))) return { body: paidReply({ order_id: 77 }) };
      return undefined;
    });
    const onPaid = jest.fn();
    await usePayment.getState().start(body, true, onPaid);
    await usePayment
      .getState()
      .handleGatewayResult({ kind: 'success', paymentId: 'pay_1', razorpayOrderId: 'order_RZP1', signature: 'sig' });
    expect(usePayment.getState().step.kind).toBe('paid');
    expect(onPaid).toHaveBeenCalled();
  });

  test('switching to cash cancels the unpaid online order first', async () => {
    await setTokens('acc-1', 'ref-1');
    const calls: string[] = [];
    installFetch((url, init) => {
      calls.push(`${init.method ?? 'GET'} ${url.replace(DEV_DEFAULT_SERVER_URL, '')}`);
      if (url.endsWith(Endpoints.orders)) return { body: { order: unpaid } };
      if (url.endsWith(V33Endpoints.razorpayCreateOrder)) return { body: rzp };
      if (url.endsWith(V33Endpoints.razorpayStatus(77))) return { body: paidReply({ order_id: 77, is_paid: false }) };
      if (url.endsWith(Endpoints.cancelOrder(77))) return { body: { order: { ...unpaid, status: 'CANCELLED' } } };
      return undefined;
    });
    await usePayment.getState().start(body, true, jest.fn());
    await usePayment.getState().handleGatewayResult({ kind: 'cancelled' });
    expect(await usePayment.getState().abandonPending()).toBe(true);
    expect(usePayment.getState().pending).toBeNull();
    const cancelAt = calls.findIndex((c) => c.includes('/orders/77/cancel'));
    expect(cancelAt).toBeGreaterThan(0);
    expect(calls[cancelAt]!.startsWith('POST')).toBe(true);
  });

  test('back from sign-in, checkout resumes UPI with the same cart body', async () => {
    installFetch(() => undefined);
    await usePayment.getState().start(body, false, jest.fn());
    expect(usePayment.getState().resumeAfterSignIn).toBe(true);
    await setTokens('acc-2', 'ref-2');
    const seen: unknown[] = [];
    installFetch((url, init) => {
      if (url.endsWith(Endpoints.orders)) return (seen.push(bodyOf(init)), { body: { order: unpaid } });
      if (url.endsWith(V33Endpoints.razorpayCreateOrder)) return { body: rzp };
      return undefined;
    });
    expect(await usePayment.getState().resume(body, true, jest.fn())).toBe(true);
    expect(usePayment.getState().resumeAfterSignIn).toBe(false);
    expect(usePayment.getState().step.kind).toBe('awaiting');
    expect(seen[0]).toEqual(expect.objectContaining({ clientOrderId: 'c-1', items: [{ menuItemId: 1, quantity: 1 }] }));
    // A second resume does nothing.
    expect(await usePayment.getState().resume(body, true, jest.fn())).toBe(false);
  });

  test('ApiError 401 from a payment helper is a typed error, not a crash', () => {
    expect(new ApiError(401, 'Not authenticated')).toBeInstanceOf(Error);
  });
});

/* ── Rider tips, bilingual strings ────────────────────────────────────────── */

describe('rider tips and bilingual strings', () => {
  test('tips are whole rupees between ₹10 and ₹500', () => {
    expect(TIP_PRESETS).toEqual([20, 30, 50]);
    expect(isValidTip(10)).toBe(true);
    expect(isValidTip(500)).toBe(true);
    expect(isValidTip(9)).toBe(false);
    expect(isValidTip(501)).toBe(false);
    expect(isValidTip(25.5)).toBe(false);
  });

  test('every v3.3 key has English and Tamil text, with the same placeholders', () => {
    const keys = Object.keys(en33) as (keyof typeof en33)[];
    expect(keys.length).toBeGreaterThanOrEqual(130);
    for (const k of keys) {
      expect(en[k]).toBe(en33[k]);
      const tamil = (ta33 as Record<string, string>)[k];
      expect(tamil).toBeTruthy();
      expect((ta as Record<string, string>)[k]).toBe(tamil);
      const vars = (s: string) => (s.match(/\{\w+\}/g) ?? []).sort();
      expect(vars(tamil!)).toEqual(vars(en33[k]));
    }
    expect(en33['direct.savingsNote']).toBe('Direct from Sandos · ₹0 platform fee');
  });
});
