/**
 * Customer journeys end to end, against the sandos-backend f98ceab contract (the same six as Android's
 * CustomerJourneyTest): prepaid UPI from dish to door, bulk catering, a scheduled IST slot, cancel (happy path
 * and the kitchen's 409), English ↔ Tamil mid-cart, and a failed order retried with the same key.
 * The screens run for real; only fetch, the Razorpay SDK and the router are doubles.
 */
import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { queryKeys } from '@/api/queryClient';
import type { CustomerOrder, WsServerEvent } from '@/api/types';
import { __resetRefreshState } from '@/api/client';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { LanguagePill } from '@/components/home/LanguagePill';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { itemCap } from '@/domain/cart';
import { draftFor } from '@/hooks/useCartActions';
import { applyLiveEvent } from '@/hooks/useLiveOrders';
import { translate } from '@/i18n';
import * as razorpay from '@/lib/razorpay';
import { CateringScreen, cateringDateIn } from '@/screens/CateringScreen';
import { CheckoutScreen } from '@/screens/CheckoutScreen';
import { HomeScreen } from '@/screens/HomeScreen';
import { OrdersScreen } from '@/screens/OrdersScreen';
import { TrackerScreen } from '@/screens/TrackerScreen';
import { useCart } from '@/store/cart';
import { useRiderFixes } from '@/store/live';
import { usePayment } from '@/store/payment';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { useToast } from '@/store/toast';
import { catalog, fries, homeAddress, makeOrder, paneer, quote, store } from './helpers/fixtures';
import { bodyOf, installFetch, type FakeResponseInit } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = { phone: '9876543210', name: 'Priya Raman', email: null, loyaltyPoints: 120, totalOrders: 7 };

// The Anna Nagar kitchen (13.085, 80.2101) and a drop ~3.5 km north-east: the straight road between them.
const drop = { lat: 13.11, lng: 80.2301 };
const along = (t: number) => ({ lat: 13.085 + 0.025 * t, lng: 80.2101 + 0.02 * t });

/** A slot `days` ahead (negative: in the past) at 12:30 IST, in the backend's ISO form. */
/** The rider glides ~1.8 s between fixes; the pill follows the glide. */
const GLIDE = { timeout: 5_000 };

const istSlot = (days: number) => `${cateringDateIn(days)}T12:30:00+05:30`;

type Handler = (url: string, method: string, body: unknown) => FakeResponseInit | undefined;

let calls: { url: string; method: string; body: unknown }[] = [];
let extra: Handler = () => undefined;
let nativeSpy: jest.SpyInstance | null = null;

const sent = (suffix: string, method = 'POST') => calls.filter((c) => c.method === method && c.url.endsWith(suffix));

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  await setTokens('acc', 'ref');
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'authenticated', customer });
  usePrefs.setState({ fulfillment: 'SELF_PICKUP', storeCode: store.code, addressId: null, theme: 'light', preorderAt: null, locale: 'en' });
  useCart.setState({ storeCode: store.code, lines: [], offerCode: null, redeemPoints: false, clientOrderId: null });
  usePayment.getState().reset();
  usePayment.setState({ config: { razorpay_enabled: true, mode: 'test' }, pending: null });
  useRiderFixes.getState().clear();
  useToast.setState({ message: null });
  (router.push as jest.Mock).mockClear();
  (router.replace as jest.Mock).mockClear();
  calls = [];
  extra = () => undefined;
  installFetch((url, init) => {
    const method = (init.method ?? 'GET').toUpperCase();
    const body = bodyOf(init);
    calls.push({ url, method, body });
    const own = extra(url, method, body);
    if (own) return own;
    if (url.includes('/api/v1/app/stores')) return { body: { stores: [store] } };
    if (url.includes('/api/v1/app/catalog')) return { body: catalog };
    if (url.endsWith('/api/v1/app/quote')) return { body: quote };
    if (url.includes('/api/v1/app/me')) return { body: { customer } };
    if (url.includes('/api/v1/app/addresses')) return { body: { addresses: [{ ...homeAddress, ...drop }] } };
    if (url.endsWith('/api/v1/app/serviceability')) return { body: { serviceable: true, liveDeliveryEtaMins: 28, deliveryFee: 0, freeDeliveryAbove: 299 } };
    if (url.includes('/api/v1/app/favorites')) return { body: { menuItemIds: [] } };
    if (url.includes('/api/v1/payments/config')) return { body: { razorpay_enabled: true, mode: 'test', key_id: 'rzp_test_dummy' } };
    if (url.includes('/api/v1/app/orders') && method === 'GET') return { body: { orders: [], total: 0, yourUsual: [] } };
    return undefined;
  });
});

afterEach(async () => {
  await act(async () => usePrefs.setState({ locale: 'en' }));
  nativeSpy?.mockRestore();
  nativeSpy = null;
});

const settle = async () => {
  await act(async () => {
    await new Promise((r) => setTimeout(r, 0));
  });
};

async function press(testID: string) {
  await fireEvent.press(screen.getByTestId(testID));
  await settle();
}

async function frame(client: ReturnType<typeof testQueryClient>, ev: Record<string, unknown>) {
  await act(async () => applyLiveEvent(client, ev as unknown as WsServerEvent));
  await settle();
}

function fillCart() {
  const byId = new Map(catalog.items.map((i) => [i.id, i]));
  const cap = (id: number) => itemCap(byId.get(id));
  useCart.getState().add(draftFor(paneer, [{ groupId: 1, optionId: 12 }], 'For Mom', 2), cap);
  useCart.getState().add(draftFor(fries, [], '', 1), cap);
}

const linesSnapshot = () =>
  useCart.getState().lines.map((l) => ({ id: l.menuItemId, qty: l.quantity, mods: l.modifiers, tag: l.itemTag, price: l.unitPrice }));

/* ── 1. Prepaid UPI: dish → customise → cart ± → Razorpay → live tracker → delivered ─────────────────── */

test('prepaid UPI: dish to door, verified by the server, then a live ride to the doorstep', async () => {
  usePrefs.setState({ fulfillment: 'DELIVERY', addressId: homeAddress.id });
  nativeSpy = jest.spyOn(razorpay, 'nativeRazorpayAvailable').mockReturnValue(true);
  const open = (jest.requireMock('react-native-razorpay') as { default: { open: jest.Mock } }).default.open;
  open.mockReset().mockResolvedValue({ razorpay_payment_id: 'pay_T1', razorpay_order_id: 'order_RZ7', razorpay_signature: 'sig_ok' });

  const deliveryAddress = { label: 'HOME', recipientName: 'Priya Raman', recipientPhone: '9876543210', addressLine1: '14 Lake View Road', city: 'Chennai', pincode: '600040', ...drop };
  let server = makeOrder({
    id: 7,
    tokenNumber: 'S-007',
    paymentMethod: 'ONLINE_UPI' as never,
    paymentStatus: 'PENDING' as never,
    amountPayable: 281.4,
    deliveryAddress: deliveryAddress as never,
  } as Partial<CustomerOrder>);
  extra = (url, method) => {
    if (url.endsWith('/api/v1/app/orders') && method === 'POST') return { status: 201, body: { order: server } };
    if (url.endsWith('/razorpay/create-order'))
      return { body: { razorpay_order_id: 'order_RZ7', amount_paise: 28140, currency: 'INR', key_id: 'rzp_test_dummy', order_id: 7, mode: 'test', prefill: { name: 'Priya Raman', contact: '9876543210' } } };
    if (url.endsWith('/razorpay/verify'))
      return { body: { order_id: 7, payment_status: 'PAID', is_paid: true, payment_method: 'ONLINE_UPI', amount_due_paise: 0, razorpay_payment_id: 'pay_T1' } };
    if (url.endsWith('/api/v1/app/orders/7') && method === 'GET') return { body: { order: server } };
    return undefined;
  };

  // Menu: the dish, customised (+₹20 option), and a side.
  const client = seedBrowse(testQueryClient());
  const home = await renderWithProviders(<HomeScreen />, client);
  await press('add-Paneer Tikka Sando');
  await fireEvent.press(within(screen.getByTestId('customize-sheet')).getByTestId('opt-12'));
  expect(screen.getByTestId('customize-add')).toHaveTextContent('ADD ITEM · ₹209');
  await press('customize-add');
  await press('add-Masala Fries');
  await home.unmount();
  expect(linesSnapshot()).toEqual([
    expect.objectContaining({ id: paneer.id, qty: 1, mods: [{ groupId: 1, optionId: 12 }], price: 209 }),
    expect.objectContaining({ id: fries.id, qty: 1 }),
  ]);

  // Cart: + and − on the line.
  const checkout = await renderWithProviders(<CheckoutScreen />, client);
  await settle();
  await press('inc-Paneer Tikka Sando');
  await press('inc-Paneer Tikka Sando');
  await press('dec-Paneer Tikka Sando');
  expect(useCart.getState().lines.find((l) => l.menuItemId === paneer.id)?.quantity).toBe(2);

  // UPI → Razorpay sheet → the server verifies → the tracker.
  await press('pay-ONLINE_UPI');
  await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent(/Place Order · ₹/));
  await press('place-order');
  await waitFor(() => expect(router.replace).toHaveBeenCalledWith({ pathname: '/tracker/[id]', params: { id: '7' } }));

  const placed = sent('/api/v1/app/orders')[0]?.body as Record<string, unknown>;
  expect(placed).toMatchObject({
    storeCode: 'ANN',
    fulfillmentType: 'DELIVERY',
    paymentMethod: 'ONLINE_UPI',
    addressId: homeAddress.id,
    scheduledFor: null,
    items: expect.arrayContaining([expect.objectContaining({ menuItemId: paneer.id, quantity: 2, optionIds: [12] })]),
  });
  expect(sent('/razorpay/create-order')[0]?.body).toEqual({ order_id: 7 });
  expect(open).toHaveBeenCalledTimes(1);
  expect(open.mock.calls[0]![0]).toMatchObject({ key: 'rzp_test_dummy', amount: 28140, order_id: 'order_RZ7', prefill: { method: 'upi' } });
  expect(sent('/razorpay/verify')[0]?.body).toEqual({
    order_id: 7,
    razorpay_order_id: 'order_RZ7',
    razorpay_payment_id: 'pay_T1',
    razorpay_signature: 'sig_ok',
  });
  // Paid and confirmed: only now is the cart cleared.
  expect(useCart.getState().lines).toEqual([]);
  await checkout.unmount();

  // Live tracker: kitchen prepping → rider moving → arriving soon → at the door → delivered.
  await renderWithProviders(<TrackerScreen orderId={7} live />, client);
  await settle();
  expect(client.getQueryData<CustomerOrder>(queryKeys.order(7))?.paymentStatus).toBe('PAID');

  server = { ...server, status: 'PREPARING', paymentStatus: 'PAID' as never };
  await frame(client, { type: 'STATUS_UPDATED', event: 'STATUS_UPDATED', orderId: 7, status: 'PREPARING', paymentStatus: 'PAID', order: server });
  expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Preparing');
  expect(screen.getByTestId('live-eta-text')).toHaveTextContent('Kitchen prepping');
  expect(screen.queryByTestId('pin-rider')).toBeNull();

  server = { ...server, status: 'OUT_FOR_DELIVERY', deliveryPartnerName: 'Karthik', deliveryPartnerPhone: '9876543210' } as CustomerOrder;
  await frame(client, { type: 'STATUS_UPDATED', event: 'STATUS_UPDATED', orderId: 7, status: 'OUT_FOR_DELIVERY', paymentStatus: 'PAID', order: server });
  expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Out for Delivery');
  expect(screen.queryByTestId('cancel-order')).toBeNull();

  const ride = async (t: number, etaMins: number) => {
    const p = along(t);
    await frame(client, { type: 'RIDER_LOCATION', event: 'RIDER_LOCATION', orderId: 7, token: 'S-007', tokenNumber: 'S-007', ...p, at: '2026-12-15T19:05:00+05:30', etaMins, order: server });
    return p;
  };
  await ride(0.3, 9);
  await waitFor(() => expect(screen.getByTestId('live-eta-text')).toHaveTextContent(/^Arriving in \d+ mins · \d+\.\d km$/), GLIDE);
  expect(screen.getByTestId('live-badge')).toHaveTextContent('LIVE');
  expect(screen.getByTestId('pin-rider')).toBeTruthy();
  await ride(0.93, 1);
  await waitFor(() => expect(screen.getByTestId('live-eta-text')).toHaveTextContent('Arriving soon'), GLIDE);
  await ride(0.995, 0);
  await waitFor(() => expect(screen.getByTestId('live-eta-text')).toHaveTextContent('Rider at your door'), GLIDE);

  server = { ...server, status: 'COMPLETED' };
  await frame(client, { type: 'STATUS_UPDATED', event: 'STATUS_UPDATED', orderId: 7, status: 'COMPLETED', paymentStatus: 'PAID', order: server });
  expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Delivered');
  expect(screen.queryByTestId('live-eta-text')).toBeNull();
  expect(screen.queryByTestId('cancel-order')).toBeNull();
  expect(screen.getByTestId('rate-order')).toBeTruthy();
}, 20_000);

/* ── 2. Bulk catering: exact snake_case payload, then BULK / Scheduled in orders and the tracker ──────── */

test('bulk catering sends the exact backend payload and the order tracks as a scheduled bulk order', async () => {
  const eventDate = cateringDateIn(3);
  const request = {
    id: 31,
    status: 'NEW',
    event_date: eventDate,
    event_slot: 'LUNCH',
    headcount: 25,
    discount_percent: 15,
    items: [{ menu_item_id: paneer.id, name: 'Paneer Tikka Sando', quantity: 25, unit_price: 189, line_total: 4725 }],
    subtotal: 4725,
    discount_amount: 708.75,
    gst_amount: 200.81,
    estimated_total: 4217.06,
  };
  let mine: unknown[] = [];
  extra = (url, method) => {
    if (url.endsWith('/bulk-catering/quote')) return { body: { ...request, id: undefined, status: undefined } };
    if (url.endsWith('/bulk-catering') && method === 'POST') {
      mine = [request];
      return { status: 201, body: request };
    }
    if (url.endsWith('/bulk-catering')) return { body: mine };
    return undefined;
  };

  const client = seedBrowse(testQueryClient());
  const view = await renderWithProviders(<CateringScreen />, client);
  await settle();
  await press(`add-catering-${paneer.id}`);
  await press('catering-quote');
  expect(sent('/bulk-catering/quote')[0]?.body).toEqual({ store_code: 'ANN', headcount: 25, items: [{ menu_item_id: paneer.id, quantity: 25 }] });
  expect(screen.getByTestId('catering-quote-card')).toHaveTextContent(/15% off/);
  await fireEvent.changeText(screen.getByTestId('catering-date'), eventDate);
  await press('catering-slot-LUNCH');
  await fireEvent.changeText(screen.getByTestId('catering-company'), 'Acme Pvt Ltd');
  await press('catering-submit');

  expect(sent('/bulk-catering')).toHaveLength(1);
  const body = sent('/bulk-catering')[0]!.body as Record<string, unknown>;
  expect(Object.keys(body).sort()).toEqual(['company_name', 'event_date', 'event_slot', 'gstin', 'headcount', 'items', 'note', 'store_code']);
  expect(body).toEqual({
    store_code: 'ANN',
    headcount: 25,
    items: [{ menu_item_id: paneer.id, quantity: 25 }],
    event_date: eventDate,
    event_slot: 'LUNCH',
    company_name: 'Acme Pvt Ltd',
    gstin: null,
    note: '',
  });
  expect(useToast.getState().message).toMatch(/#31/);
  await waitFor(() => expect(screen.getByTestId('catering-mine')).toHaveTextContent(`#31 · ${eventDate} · 25`, { exact: false }));
  await view.unmount();

  // The kitchen turns the request into a #P- bulk order held for the slot.
  const bulk = makeOrder({
    id: 42,
    tokenNumber: '#P-0042',
    fulfillmentType: 'SELF_PICKUP',
    paymentMethod: 'PAY_AT_PICKUP' as never,
    orderType: 'BULK',
    kitchenQueue: 'UPCOMING',
    scheduledFor: `${eventDate}T12:30:00+05:30`,
    prepStartAt: `${eventDate}T05:00:00+00:00`,
  } as Partial<CustomerOrder>);
  client.setQueryData(queryKeys.orders, { orders: [bulk], total: 1, yourUsual: [] });
  const list = await renderWithProviders(<OrdersScreen />, client);
  await settle();
  expect(screen.getAllByText('Bulk', { exact: false }).length).toBeGreaterThan(0);
  expect(screen.getAllByText('#P-0042', { exact: false }).length).toBeGreaterThan(0);
  await list.unmount();

  client.setQueryData(queryKeys.order(42), bulk);
  await renderWithProviders(<TrackerScreen orderId={42} live />, client);
  await settle();
  expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Scheduled');
  expect(screen.getByTestId('tracker-order-type')).toHaveTextContent(/Bulk/i);
  expect(screen.getByTestId('tracker-slot')).toBeTruthy();
  expect(screen.getByTestId('tracker-upcoming')).toBeTruthy();
});

/* ── 3. Scheduled: a valid IST slot goes out as-is; expired / > 7 days never reach the backend ────────── */

test('a scheduled slot is sent in IST and tracks as Scheduled; expired or > 7-day slots are blocked first', async () => {
  const slot = istSlot(2);
  const scheduled = makeOrder({
    id: 11,
    tokenNumber: '#P-0001',
    fulfillmentType: 'SELF_PICKUP',
    paymentMethod: 'PAY_AT_PICKUP' as never,
    orderType: 'SCHEDULED',
    kitchenQueue: 'UPCOMING',
    scheduledFor: slot,
    prepStartAt: `${cateringDateIn(2)}T06:15:00+00:00`,
  } as Partial<CustomerOrder>);
  extra = (url, method) => (url.endsWith('/api/v1/app/orders') && method === 'POST' ? { status: 201, body: { order: scheduled } } : undefined);
  fillCart();
  const client = seedBrowse(testQueryClient());

  for (const bad of [istSlot(-1), istSlot(9)]) {
    usePrefs.setState({ preorderAt: bad });
    const v = await renderWithProviders(<CheckoutScreen />, client);
    await settle();
    expect(screen.getByTestId('checkout-blocker')).toHaveTextContent(translate('en', 'checkout.slotPassed'));
    await press('place-order');
    expect(sent('/api/v1/app/orders')).toHaveLength(0);
    await v.unmount();
  }

  usePrefs.setState({ preorderAt: slot });
  const v = await renderWithProviders(<CheckoutScreen />, client);
  await settle();
  expect(screen.queryByTestId('checkout-blocker')).toBeNull();
  expect(screen.getByTestId('schedule-preorder')).toBeTruthy();
  await press('place-order');
  await waitFor(() => expect(router.replace).toHaveBeenCalledWith({ pathname: '/tracker/[id]', params: { id: '11' } }));
  const body = sent('/api/v1/app/orders')[0]!.body as Record<string, unknown>;
  expect(body.scheduledFor).toBe(slot);
  expect(String(body.scheduledFor)).toMatch(/T12:30:00\+05:30$/);
  expect(usePrefs.getState().preorderAt).toBeNull();
  await v.unmount();

  await renderWithProviders(<TrackerScreen orderId={11} live />, client);
  await settle();
  expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Scheduled');
  expect(screen.getByTestId('tracker-slot')).toHaveTextContent(/12:30 PM$/);
  expect(screen.getByTestId('tracker-upcoming')).toBeTruthy();
  expect(screen.getByText('Order #P-0001')).toBeTruthy();
  expect(screen.queryByTestId('live-badge')).toBeNull();
});

/* ── 4. Cancel: asks first; the happy path; the kitchen's 409 reloads with no stale button ──────────── */

describe('cancel', () => {
  const fresh = () => makeOrder({ id: 21, tokenNumber: 'S-021', fulfillmentType: 'SELF_PICKUP', paymentMethod: 'PAY_AT_PICKUP' as never });

  test('asks first, “Keep order” sends nothing, confirming cancels', async () => {
    const order = fresh();
    extra = (url, method) => {
      if (url.endsWith('/orders/21/cancel') && method === 'POST') return { body: { order: { ...order, status: 'CANCELLED' } } };
      if (url.endsWith('/orders/21') && method === 'GET') return { body: { order } };
      return undefined;
    };
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.order(21), order);
    await renderWithProviders(<TrackerScreen orderId={21} live />, client);
    await settle();

    await press('cancel-order');
    expect(screen.getByTestId('cancel-sheet')).toBeTruthy();
    await fireEvent.press(screen.getByText('Keep order'));
    await settle();
    expect(sent('/orders/21/cancel')).toHaveLength(0);

    await press('cancel-order');
    await press('confirm-cancel');
    await waitFor(() => expect(screen.getByTestId('cancelled-banner')).toBeTruthy());
    expect(sent('/orders/21/cancel')).toHaveLength(1);
    expect(sent('/orders/21/cancel')[0]!.body).toEqual({ reason: 'Ordered by mistake' });
    expect(useToast.getState().message).toBe('Order cancelled');
    expect(screen.queryByTestId('cancel-order')).toBeNull();
  });

  test('a 409 shows the kitchen’s reason, reloads the order and drops the Cancel button', async () => {
    const order = fresh();
    const detail = 'This order can no longer be cancelled: the kitchen has already started it';
    let server = order;
    extra = (url, method) => {
      if (url.endsWith('/orders/21/cancel') && method === 'POST') {
        server = { ...order, status: 'PREPARING' };
        return { status: 409, body: { detail } };
      }
      if (url.endsWith('/orders/21') && method === 'GET') return { body: { order: server } };
      return undefined;
    };
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.order(21), order);
    await renderWithProviders(<TrackerScreen orderId={21} live />, client);
    await settle();

    await press('cancel-order');
    await press('confirm-cancel');
    await waitFor(() => expect(useToast.getState().message).toBe(detail));
    await waitFor(() => expect(screen.getByTestId('tracker-headline')).toHaveTextContent('Preparing'));
    expect(screen.queryByTestId('cancel-order')).toBeNull();
    expect(screen.queryByTestId('cancelled-banner')).toBeNull();
    expect(sent('/orders/21', 'GET').length).toBeGreaterThan(0);
  });
});

/* ── 5. English ↔ Tamil mid-cart: every line and customisation survives ───────────────────────────── */

test('switching to Tamil and back mid-cart keeps every line and customisation', async () => {
  fillCart();
  const before = linesSnapshot();
  const client = seedBrowse(testQueryClient());
  await renderWithProviders(
    <>
      <LanguagePill />
      <CheckoutScreen />
    </>,
    client,
  );
  await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent(/^Place Order · ₹/));
  const total = String(screen.getByTestId('place-order').props.accessibilityLabel ?? '').match(/₹[\d,.]+/)?.[0];

  await press('lang-ta');
  expect(usePrefs.getState().locale).toBe('ta');
  await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent(/^ஆர்டர் செய் · ₹/));
  expect(linesSnapshot()).toEqual(before);
  expect(screen.getByTestId('line-' + useCart.getState().lines[0]!.key)).toBeTruthy();
  // The kitchen tag is shown in Tamil; the cart line still carries the English text the KOT prints.
  expect(screen.getByText('“அம்மாவுக்கு”')).toBeTruthy();
  expect(useCart.getState().lines[0]!.itemTag).toBe('For Mom');

  await press('lang-en');
  await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent(/^Place Order · ₹/));
  expect(linesSnapshot()).toEqual(before);
  expect(screen.getByText('“For Mom”')).toBeTruthy();
  if (total) expect(screen.getByTestId('place-order')).toHaveTextContent(total, { exact: false });
});

/* ── 6. A failed order keeps the cart, and the retry reuses the same idempotency key ──────────────── */

test('a network error on checkout keeps the cart; the retry reuses the same clientOrderId', async () => {
  fillCart();
  const before = linesSnapshot();
  const placed = makeOrder({ id: 77, fulfillmentType: 'SELF_PICKUP', paymentMethod: 'PAY_AT_PICKUP' as never });
  let attempt = 0;
  extra = (url, method) => {
    if (!(url.endsWith('/api/v1/app/orders') && method === 'POST')) return undefined;
    attempt += 1;
    return attempt === 1 ? { status: 503, body: { detail: 'Service temporarily unavailable' } } : { status: 201, body: { order: placed } };
  };
  const client = seedBrowse(testQueryClient());
  await renderWithProviders(<CheckoutScreen />, client);
  await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent(/^Place Order · ₹/));

  await press('place-order');
  await waitFor(() => expect(sent('/api/v1/app/orders')).toHaveLength(1));
  await waitFor(() => expect(useToast.getState().tone).toBe('error'));
  expect(router.replace).not.toHaveBeenCalled();
  expect(linesSnapshot()).toEqual(before);
  expect(screen.getByTestId('place-order')).toBeTruthy();

  await press('place-order');
  await waitFor(() => expect(router.replace).toHaveBeenCalledWith({ pathname: '/tracker/[id]', params: { id: '77' } }));
  const [first, second] = sent('/api/v1/app/orders').map((c) => (c.body as { clientOrderId: string }).clientOrderId);
  expect(first).toBeTruthy();
  expect(second).toBe(first);
  expect(useCart.getState().lines).toEqual([]);
});
