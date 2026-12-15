/**
 * Screen audit, English and Tamil: every major screen renders without a raw key or a broken value, has no
 * control without a handler, and survives a press on every CTA / tab / chip / toggle (the suite fails on any
 * console.error, so a crash or an unwrapped update is a failure too).
 */
import AsyncStorage from '@react-native-async-storage/async-storage';
import type { ReactElement } from 'react';
import { act, screen } from '@testing-library/react-native';
import { router } from 'expo-router';
import { queryKeys } from '@/api/queryClient';
import type { CustomerOrder } from '@/api/types';
import { __resetRefreshState } from '@/api/client';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { KitchenClosedBanner } from '@/components/home/KitchenClosedBanner';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { itemCap } from '@/domain/cart';
import { draftFor } from '@/hooks/useCartActions';
import { en, ta } from '@/i18n/strings';
import { CateringScreen } from '@/screens/CateringScreen';
import { CheckoutScreen } from '@/screens/CheckoutScreen';
import { HomeScreen } from '@/screens/HomeScreen';
import { OrdersScreen } from '@/screens/OrdersScreen';
import { ProfileScreen } from '@/screens/ProfileScreen';
import { TrackerScreen } from '@/screens/TrackerScreen';
import { useCart } from '@/store/cart';
import { usePayment } from '@/store/payment';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { brokenText, deadControls, pressEverything, pressables } from './helpers/audit';
import { catalog, fries, homeAddress, makeOrder, paneer, quote, store } from './helpers/fixtures';
import { installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = { phone: '9876543210', name: 'Priya Raman', email: null, loyaltyPoints: 120, totalOrders: 7 };

const scheduled: CustomerOrder = makeOrder({
  id: 11,
  tokenNumber: '#P-0001',
  fulfillmentType: 'SELF_PICKUP',
  orderType: 'SCHEDULED',
  kitchenQueue: 'UPCOMING',
  scheduledFor: '2026-12-17T12:30:00+05:30',
  prepStartAt: '2026-12-17T06:15:00+00:00',
});
const bulk: CustomerOrder = makeOrder({
  id: 12,
  tokenNumber: '#P-0042',
  fulfillmentType: 'SELF_PICKUP',
  paymentMethod: 'PAY_AT_PICKUP' as never,
  orderType: 'BULK',
  kitchenQueue: 'UPCOMING',
  scheduledFor: '2026-12-20T12:30:00+05:30',
  prepStartAt: '2026-12-20T05:00:00+00:00',
});
const outForDelivery: CustomerOrder = makeOrder({
  id: 7,
  tokenNumber: '#S-007',
  status: 'OUT_FOR_DELIVERY',
  paymentMethod: 'ONLINE_UPI' as never,
  paymentStatus: 'PAID' as never,
  deliveryPartnerName: 'Karthik',
  deliveryPartnerPhone: '9876543210',
  deliveryPin: '4821',
  etaMins: 9,
  riderLocation: { lat: 13.09, lng: 80.21, updatedAtIst: '2026-12-15T19:05:00+05:30' },
  deliveryAddress: { ...homeAddress, lat: 13.1, lng: 80.22 },
} as Partial<CustomerOrder>);
// The backend's bulk-catering quote (25 × paneer at ₹260, 15% off from 25 people, 5% GST).
const cateringQuote = {
  headcount: 25,
  discount_percent: 15,
  items: [{ menu_item_id: 1, name: 'Paneer Tikka Sando', quantity: 25, unit_price: 260, line_total: 6500 }],
  subtotal: 6500,
  discount_amount: 975,
  gst_amount: 276.25,
  estimated_total: 5801.25,
};
const history = [outForDelivery, scheduled, bulk, makeOrder({ id: 5, status: 'COMPLETED', hasReview: true })];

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
  usePayment.setState({ config: { razorpay_enabled: true, mode: 'test' } });
  installFetch((url, init) => {
    const method = (init.method ?? 'GET').toUpperCase();
    if (url.includes('/api/v1/app/stores')) return { body: { stores: [store] } };
    if (url.includes('/api/v1/app/catalog')) return { body: catalog };
    if (url.endsWith('/api/v1/app/quote')) return { body: quote };
    if (url.includes('/api/v1/app/me')) return { body: { customer } };
    if (url.includes('/api/v1/app/addresses')) return { body: { addresses: [homeAddress] } };
    if (url.includes('/api/v1/app/favorites')) return { body: { menuItemIds: [] } };
    if (url.endsWith('/api/v1/app/bulk-catering/quote')) return { body: cateringQuote };
    if (url.includes('/api/v1/app/bulk-catering')) return { body: [] };
    if (url.includes('/api/v1/payments/config')) return { body: { razorpay_enabled: true, mode: 'test' } };
    const one = /\/api\/v1\/app\/orders\/(\d+)$/.exec(url);
    if (one && method === 'GET') return { body: { order: history.find((o) => o.id === Number(one[1])) ?? scheduled } };
    if (url.includes('/api/v1/app/orders') && method === 'GET') return { body: { orders: history, total: history.length, yourUsual: [] } };
    return undefined;
  });
});

afterEach(async () => {
  await act(async () => usePrefs.setState({ locale: 'en' }));
});

function fillCart() {
  const byId = new Map(catalog.items.map((i) => [i.id, i]));
  const cap = (id: number) => itemCap(byId.get(id));
  useCart.getState().add(draftFor(paneer, [{ groupId: 1, optionId: 12 }], 'For Mom', 2), cap);
  useCart.getState().add(draftFor(fries, [], '', 1), cap);
}

interface Case {
  name: string;
  setup?: (client: ReturnType<typeof testQueryClient>) => void;
  ui: () => ReactElement;
  expectText?: (t: typeof en) => string;
}

const cases: Case[] = [
  { name: 'Home / Menu', ui: () => <HomeScreen /> },
  { name: 'Cart / Checkout', setup: () => fillCart(), ui: () => <CheckoutScreen />, expectText: (t) => t['checkout.placeCta'].split(' ·')[0]! },
  { name: 'Catering / Bulk', ui: () => <CateringScreen /> },
  {
    name: 'Scheduled slot picker',
    setup: () => {
      fillCart();
      usePrefs.setState({ preorderAt: '2026-12-17T12:30:00+05:30' });
    },
    ui: () => (
      <>
        <KitchenClosedBanner state={{ kind: 'closed', opensAt: new Date(Date.now() + 3 * 3_600_000), opensAtLabel: '5:00 PM' }} hasCart />
        <CheckoutScreen />
      </>
    ),
    expectText: (t) => t['preorder.chip'].split(' ·')[0]!,
  },
  {
    name: 'Track Order (live delivery)',
    setup: (client) => client.setQueryData(queryKeys.order(7), outForDelivery),
    ui: () => <TrackerScreen orderId={7} live />,
  },
  {
    name: 'Track Order (scheduled #P-)',
    setup: (client) => client.setQueryData(queryKeys.order(11), scheduled),
    ui: () => <TrackerScreen orderId={11} live />,
    expectText: (t) => t['tracker.status.UPCOMING'],
  },
  {
    name: 'Order History',
    setup: (client) => client.setQueryData(queryKeys.orders, { orders: history, total: history.length, yourUsual: [] }),
    ui: () => <OrdersScreen />,
    expectText: (t) => t['order.type.BULK'],
  },
  { name: 'Profile', ui: () => <ProfileScreen /> },
];

describe.each([
  ['English', 'en' as const, en],
  ['Tamil', 'ta' as const, ta],
])('%s', (_lang, locale, strings) => {
  test.each(cases.map((c) => [c.name, c] as const))('%s: no dead clicks, no broken text, every control presses', async (_n, c) => {
    usePrefs.setState({ locale });
    const client = seedBrowse(testQueryClient());
    c.setup?.(client);
    await renderWithProviders(c.ui(), client);
    await act(async () => {
      await new Promise((r) => setTimeout(r, 0));
    });

    if (c.expectText) expect(screen.getAllByText(c.expectText(strings as typeof en), { exact: false }).length).toBeGreaterThan(0);
    expect(brokenText()).toEqual([]);
    expect(deadControls()).toEqual([]);
    expect(pressables().length).toBeGreaterThan(0);

    const { pressed, failures } = await pressEverything();
    expect(failures).toEqual([]);
    expect(pressed).toBeGreaterThan(0);
    // Still a screen afterwards (no crash to an empty tree).
    expect(screen.toJSON()).not.toBeNull();
    expect(brokenText()).toEqual([]);
    (router.push as jest.Mock).mockClear();
  });
});
