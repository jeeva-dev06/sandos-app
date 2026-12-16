/**
 * Tamil coverage: every customer screen, rendered in Tamil with realistic server data, shows no English UI
 * copy — on first paint and after every CTA, tab, chip and toggle has been pressed (so sheets, dialogs, empty
 * states and toasts are read too). What the server sends (dish names, people, addresses, notes) is data and
 * stays as written; brand, payment and tax abbreviations stay in Latin script.
 */
import AsyncStorage from '@react-native-async-storage/async-storage';
import type { ReactElement } from 'react';
import { act, screen } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { queryKeys } from '@/api/queryClient';
import type { CustomerOrder } from '@/api/types';
import { __resetRefreshState } from '@/api/client';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { itemCap } from '@/domain/cart';
import { draftFor } from '@/hooks/useCartActions';
import { AddressesScreen } from '@/screens/AddressesScreen';
import { AuthScreen } from '@/screens/AuthScreen';
import { CateringScreen } from '@/screens/CateringScreen';
import { CheckoutScreen } from '@/screens/CheckoutScreen';
import { FavoritesScreen } from '@/screens/FavoritesScreen';
import { GroupScreen } from '@/screens/GroupScreen';
import { HomeScreen } from '@/screens/HomeScreen';
import { NotificationsScreen } from '@/screens/NotificationsScreen';
import { OrdersScreen } from '@/screens/OrdersScreen';
import { PassportScreen } from '@/screens/PassportScreen';
import { PassScreen } from '@/screens/PassScreen';
import { ProfileScreen } from '@/screens/ProfileScreen';
import { RewardsScreen } from '@/screens/RewardsScreen';
import { SearchScreen } from '@/screens/SearchScreen';
import { TrackerScreen } from '@/screens/TrackerScreen';
import { WalletScreen } from '@/screens/WalletScreen';
import DeleteAccountScreen from '../app/delete-account';
import LegalScreen from '../app/legal';
import NotFound from '../app/+not-found';
import { useCart } from '@/store/cart';
import { useGroupSeat } from '@/store/group';
import { usePayment } from '@/store/payment';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { useToast } from '@/store/toast';
import { englishLeaks, isEnglish, pressEverything } from './helpers/audit';
import { catalog, fries, homeAddress, makeNotification, makeOrder, paneer, quote, rewards, store } from './helpers/fixtures';
import { installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = {
  phone: '9876543210',
  name: 'Priya Raman',
  email: null,
  loyaltyPoints: 130,
  totalOrders: 7,
  loyaltyTier: 'BRONZE' as const,
  completedOrders: 3,
  nextTier: 'SILVER' as const,
  ordersToNextTier: 2,
  streakCount: 2,
  streakGoal: 3,
  streakBonusPoints: 75,
  streakEndsAtIst: '2026-12-20T00:00:00+05:30',
  walletBalance: 149,
  flashDropsOptIn: true,
  pushPayloadVersion: 2 as const,
};

const drop = { lat: 13.11, lng: 80.2301 };
const address = { ...homeAddress, ...drop };
const deliveryAddress = { label: 'HOME', recipientName: 'Priya Raman', recipientPhone: '9876543210', addressLine1: '14 Lake View Road', city: 'Chennai', pincode: '600040', ...drop };

const orders: Record<number, CustomerOrder> = {
  1: makeOrder({ id: 1, tokenNumber: 'S-001', deliveryAddress: deliveryAddress as never } as Partial<CustomerOrder>),
  7: makeOrder({
    id: 7,
    tokenNumber: 'S-007',
    status: 'OUT_FOR_DELIVERY',
    paymentMethod: 'ONLINE_UPI' as never,
    paymentStatus: 'PAID' as never,
    deliveryPartnerName: 'Karthik',
    deliveryPartnerPhone: '9876543210',
    deliveryPin: '4821',
    etaMins: 9,
    riderLocation: { lat: 13.0925, lng: 80.2161, updatedAtIst: '2026-12-15T19:05:00+05:30' },
    deliveryAddress: deliveryAddress as never,
  } as Partial<CustomerOrder>),
  8: makeOrder({ id: 8, tokenNumber: 'S-008', status: 'READY', fulfillmentType: 'SELF_PICKUP', paymentMethod: 'PAY_AT_PICKUP' as never } as Partial<CustomerOrder>),
  9: makeOrder({ id: 9, tokenNumber: 'S-009', status: 'COMPLETED', hasReview: false, deliveryAddress: deliveryAddress as never } as Partial<CustomerOrder>),
  10: makeOrder({ id: 10, tokenNumber: 'S-010', status: 'CANCELLED' }),
  11: makeOrder({
    id: 11,
    tokenNumber: '#P-0001',
    fulfillmentType: 'SELF_PICKUP',
    paymentMethod: 'PAY_AT_PICKUP' as never,
    orderType: 'SCHEDULED',
    kitchenQueue: 'UPCOMING',
    scheduledFor: '2026-12-17T12:30:00+05:30',
    prepStartAt: '2026-12-17T06:15:00+00:00',
  } as Partial<CustomerOrder>),
};

const GROUP = 'SND-7K2QXM';
const groupCart = {
  code: GROUP,
  status: 'OPEN',
  fulfillmentType: 'SELF_PICKUP',
  storeId: 1,
  perPersonBudgetCap: 250,
  isHost: true,
  expiresAtIst: '2026-12-15T23:00:00+05:30',
  version: 3,
  orderId: null,
  participants: [
    { participantName: 'Priya', itemsTotal: 189, remainingBudget: 61, items: [{ id: 11, menuItemId: 101, name: 'Paneer Tikka Sando', quantity: 1, optionIds: [11], note: '', unitPrice: 189, lineTotal: 189 }] },
    { participantName: 'Arun', itemsTotal: 99, remainingBudget: 151, items: [{ id: 12, menuItemId: 201, name: 'Masala Fries', quantity: 1, optionIds: [], note: '', unitPrice: 99, lineTotal: 99 }] },
  ],
  totals: { subtotal: 288, discount: 0, deliveryFee: 0, packagingFee: 10, cgst: 7.45, sgst: 7.45, grandTotal: 312.9 },
  splitSummary: [
    { participantName: 'Priya', itemsTotal: 189, shareOfFeesAndTax: 15.35, totalOwed: 204.35 },
    { participantName: 'Arun', itemsTotal: 99, shareOfFeesAndTax: 9.55, totalOwed: 108.55 },
  ],
};
const plan = (code: string, planType: string, name: string, price: number, mealCredits: number | null) => ({
  id: price,
  code,
  name,
  planType,
  price,
  durationDays: 30,
  mealCredits,
  maxMealValue: mealCredits ? 220 : null,
  storeId: null,
  isActive: true,
});
const plans = [plan('SANDOS_PASS', 'FREE_DELIVERY_PASS', 'Sandos Pass', 99, null), plan('OFFICE_LUNCH_5', 'MEAL_PACK', '5-Meal Office Pack', 749, 5)];
const wallet = {
  walletBalance: 149,
  transactions: [
    { id: 1, type: 'APOLOGY_CREDIT', amountDelta: 50, balanceAfter: 50, note: 'Order #S-099', orderId: 99, createdAtIst: '2026-12-01T10:00:00+05:30' },
    { id: 2, type: 'SUPPORT_REFUND', amountDelta: 99, balanceAfter: 149, note: '', orderId: 88, createdAtIst: '2026-12-05T10:00:00+05:30' },
  ],
};
const notifications = [
  makeNotification(),
  makeNotification({ id: 2, type: 'PROMO' as never, title: 'Weekend treat', body: 'Flat ₹75 off today', orderId: null, data: {} as never, isRead: true }),
];
const cateringQuote = {
  headcount: 25,
  discount_percent: 15,
  items: [{ menu_item_id: 101, name: 'Paneer Tikka Sando', quantity: 25, unit_price: 189, line_total: 4725 }],
  subtotal: 4725,
  discount_amount: 708.75,
  gst_amount: 200.81,
  estimated_total: 4217.06,
};

/** Every string the fake server sent: names, notes and titles are data, shown as written. */
const served = new Set<string>();
function remember(v: unknown) {
  if (typeof v === 'string') served.add(v);
  else if (Array.isArray(v)) v.forEach(remember);
  else if (v && typeof v === 'object') Object.values(v).forEach(remember);
}
[catalog, store, address, customer, quote, rewards, orders, groupCart, plans, wallet, notifications, cateringQuote].forEach(remember);

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  await setTokens('acc', 'ref');
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'authenticated', customer, signedInAt: null });
  usePrefs.setState({ fulfillment: 'DELIVERY', storeCode: store.code, addressId: address.id, theme: 'light', preorderAt: null, locale: 'ta', tableNumber: null });
  useCart.setState({ storeCode: store.code, lines: [], offerCode: null, redeemPoints: false, clientOrderId: null });
  useGroupSeat.setState({ seat: null });
  usePayment.getState().reset();
  usePayment.setState({ config: { razorpay_enabled: true, mode: 'test' } });
  useToast.setState({ message: null });
  (useLocalSearchParams as jest.Mock).mockReturnValue({});
  installFetch((url, init) => {
    const method = (init.method ?? 'GET').toUpperCase();
    const path = url.split('?')[0]!;
    const one = /\/api\/v1\/app\/orders\/(\d+)$/.exec(path);
    if (one) return { body: { order: orders[Number(one[1])] ?? orders[1] } };
    if (/\/orders\/\d+\/messages$/.test(path)) return { body: { messages: [], presets: [] } };
    if (path.endsWith('/stores')) return { body: { stores: [store] } };
    if (path.endsWith('/catalog')) return { body: catalog };
    if (path.endsWith('/bulk-catering/quote')) return { body: cateringQuote };
    if (path.endsWith('/quote')) return { body: quote };
    if (path.endsWith('/me')) return { body: { customer, ...customer } };
    if (path.endsWith('/addresses')) return { body: { addresses: [address] } };
    if (path.endsWith('/serviceability')) return { body: { serviceable: true, liveDeliveryEtaMins: 28, deliveryFee: 0, freeDeliveryAbove: 299 } };
    if (path.endsWith('/favorites')) return { body: { menuItemIds: [paneer.id, fries.id] } };
    if (path.endsWith('/bulk-catering')) return { body: [] };
    if (path.endsWith('/payments/config')) return { body: { razorpay_enabled: true, mode: 'test' } };
    if (path.endsWith('/orders') && method === 'GET') return { body: { orders: Object.values(orders), total: 6, yourUsual: [] } };
    if (path.endsWith('/wallet')) return { body: wallet };
    if (path.endsWith('/plans')) return { body: { plans } };
    if (path.endsWith('/subscriptions/activate'))
      return {
        body: {
          subscription: { id: 1, plan: plans[0], status: 'ACTIVE', remainingMeals: null, pricePaid: 99, paidVia: 'WALLET', startsAtIst: '2026-06-01T12:00:00', expiresAtIst: '2026-07-01T12:00:00' },
          walletBalance: 50,
        },
      };
    if (path.endsWith('/subscriptions/me')) return { body: { subscriptions: [], active: [] } };
    if (path.endsWith('/rewards')) return { body: rewards };
    if (path.endsWith('/notifications')) return { body: { notifications, unreadCount: 1 } };
    if (path.includes('/group-carts/')) return { body: { groupCart } };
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
}

const tracker = (id: number) => ({
  name: `Tracker (${orders[id]!.status}${orders[id]!.kitchenQueue === 'UPCOMING' ? ', scheduled' : ''})`,
  setup: (client: ReturnType<typeof testQueryClient>) => client.setQueryData(queryKeys.order(id), orders[id]),
  ui: () => <TrackerScreen orderId={id} live />,
});

const cases: Case[] = [
  { name: 'Home', ui: () => <HomeScreen /> },
  { name: 'Search', ui: () => <SearchScreen /> },
  { name: 'Favourites', ui: () => <FavoritesScreen /> },
  { name: 'Checkout (delivery)', setup: () => fillCart(), ui: () => <CheckoutScreen /> },
  {
    name: 'Checkout (pickup, pre-order)',
    setup: () => {
      fillCart();
      usePrefs.setState({ fulfillment: 'SELF_PICKUP', preorderAt: '2026-12-17T12:30:00+05:30' });
    },
    ui: () => <CheckoutScreen />,
  },
  { name: 'Checkout (empty cart)', ui: () => <CheckoutScreen /> },
  { name: 'Catering', ui: () => <CateringScreen /> },
  tracker(1),
  tracker(7),
  tracker(8),
  tracker(9),
  tracker(10),
  tracker(11),
  { name: 'Orders', ui: () => <OrdersScreen /> },
  { name: 'Profile', ui: () => <ProfileScreen /> },
  { name: 'Wallet', ui: () => <WalletScreen /> },
  { name: 'Pass', ui: () => <PassScreen /> },
  { name: 'Passport', ui: () => <PassportScreen /> },
  { name: 'Rewards', ui: () => <RewardsScreen /> },
  { name: 'Notifications', ui: () => <NotificationsScreen /> },
  { name: 'Addresses', ui: () => <AddressesScreen /> },
  {
    name: 'Group (start)',
    setup: () => (useLocalSearchParams as jest.Mock).mockReturnValue({ code: 'new' }),
    ui: () => <GroupScreen />,
  },
  {
    name: 'Group (open cart)',
    setup: () => {
      (useLocalSearchParams as jest.Mock).mockReturnValue({ code: GROUP });
      useGroupSeat.setState({ seat: { code: GROUP, name: 'Priya', editKeys: {} } });
    },
    ui: () => <GroupScreen />,
  },
  {
    name: 'Sign in',
    setup: () => useSession.setState({ status: 'guest', customer: null }),
    ui: () => <AuthScreen reason="checkout" onDone={() => undefined} />,
  },
  { name: 'Delete account', ui: () => <DeleteAccountScreen /> },
  {
    name: 'Legal & FSSAI',
    setup: (client) => client.setQueryData(queryKeys.stores, [{ ...store, fssaiLicense: '12423008001942', supportPhone: '1800 123 4567' }]),
    ui: () => <LegalScreen />,
  },
  { name: 'Not found', ui: () => <NotFound /> },
];

test.each(cases.map((c) => [c.name, c] as const))('%s: no English UI copy in Tamil', async (_n, c) => {
  const client = seedBrowse(testQueryClient());
  c.setup?.(client);
  await renderWithProviders(c.ui(), client);
  await act(async () => {
    await new Promise((r) => setTimeout(r, 0));
  });

  const data = [...served];
  const found = new Set(englishLeaks(data));
  const toasts = new Set<string>();
  const readToast = () => {
    const m = useToast.getState().message;
    if (m && !served.has(m)) toasts.add(m);
  };
  await pressEverything(80, () => {
    // The language pill is on screen too: a press on "EN" is not a leak, so switch back before reading.
    if (usePrefs.getState().locale !== 'ta') {
      usePrefs.setState({ locale: 'ta' });
      useToast.setState({ message: null } as never);
      return;
    }
    englishLeaks(data).forEach((t) => found.add(t));
    readToast();
  });
  for (const t of toasts) if (isEnglish(t, data)) found.add(`toast: ${t}`);

  expect([...found].sort()).toEqual([]);
  (router.push as jest.Mock).mockClear();
});
