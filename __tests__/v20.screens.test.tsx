import AsyncStorage from '@react-native-async-storage/async-storage';
import { Share } from 'react-native';
import * as Sharing from 'expo-sharing';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { __resetRefreshState } from '@/api/client';
import { queryKeys } from '@/api/queryClient';
import type { CatalogResponse, CustomerOrder, GroupCart, MenuItem } from '@/api/types';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { itemCap } from '@/domain/cart';
import { DEFAULT_EXTRAS } from '@/domain/checkoutExtras';
import { toIstIso } from '@/domain/time';
import { draftFor } from '@/hooks/useCartActions';
import { useCart } from '@/store/cart';
import { useCheckoutExtras } from '@/store/checkoutExtras';
import { useGroupSeat } from '@/store/group';
import { useRiderFixes } from '@/store/live';
import { EMPTY_PASSPORT, usePassport } from '@/store/passport';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { CustomizeSheet } from '@/components/menu/CustomizeSheet';
import { RatingSheet } from '@/components/tracker/RatingSheet';
import { AddressesScreen } from '@/screens/AddressesScreen';
import { CheckoutScreen } from '@/screens/CheckoutScreen';
import { GroupScreen } from '@/screens/GroupScreen';
import { HomeScreen } from '@/screens/HomeScreen';
import { PassportScreen } from '@/screens/PassportScreen';
import { PassScreen } from '@/screens/PassScreen';
import { ProfileScreen } from '@/screens/ProfileScreen';
import { RewardsScreen } from '@/screens/RewardsScreen';
import { SearchScreen } from '@/screens/SearchScreen';
import { TrackerView } from '@/screens/TrackerScreen';
import { WalletScreen } from '@/screens/WalletScreen';
import { catalog, fries, homeAddress, makeItem, makeLine, makeOrder, paneer, quote, rewards } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = { phone: '9876543210', name: 'Priya Raman', email: null, loyaltyPoints: 130, totalOrders: 7 };
const noop = () => undefined;
const cap = (id: number) => itemCap(catalog.items.find((i) => i.id === id));
const inMinutes = (m: number) => toIstIso(new Date(Date.now() + m * 60_000));

async function signIn() {
  await setTokens('acc', 'ref');
  useSession.setState({ status: 'authenticated', customer, signedInAt: null });
}

const calls = (mock: jest.Mock, suffix: string) => mock.mock.calls.filter(([u]) => String(u).split('?')[0]?.endsWith(suffix));
const lastBody = (mock: jest.Mock, suffix: string) => bodyOf(calls(mock, suffix).at(-1)?.[1]) as Record<string, unknown> | undefined;

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'guest', customer: null, signedInAt: null });
  usePrefs.setState({ fulfillment: 'DELIVERY', storeCode: 'ANN', addressId: null, theme: 'light', locale: 'en', tableNumber: null, preorderAt: null });
  useCart.setState({ storeCode: 'ANN', lines: [], offerCode: null, redeemPoints: false, clientOrderId: null });
  useCheckoutExtras.setState(DEFAULT_EXTRAS);
  usePassport.setState(EMPTY_PASSPORT);
  useGroupSeat.setState({ seat: null });
  useRiderFixes.setState({ byOrder: {} });
  (router.push as jest.Mock).mockClear();
  (router.replace as jest.Mock).mockClear();
});

/* ── Home discovery (#1–#6, #21, #22, #24) ───────────────────────────────── */

describe('Home: discovery, language & dine-in', () => {
  const homeWith = async (over: Partial<CatalogResponse> = {}) => {
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.catalog('ANN'), { ...catalog, ...over });
    await renderWithProviders(<HomeScreen />, client);
    return client;
  };

  test('#24 EN | த pill switches the UI and dish names to Tamil, with English fallback', async () => {
    await homeWith({ items: catalog.items.map((i) => (i.id === fries.id ? { ...i, nameTa: 'மசாலா ஃப்ரைஸ்' } : i)) });
    expect(screen.getByTestId('language-pill')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('lang-ta'));
    expect(usePrefs.getState().locale).toBe('ta');
    expect(await screen.findByText('மசாலா ஃப்ரைஸ்')).toBeTruthy();
    expect(screen.getByText('Paneer Tikka Sando')).toBeTruthy(); // no nameTa → English
  });

  test('#1 daypart greeting comes from the server context', async () => {
    await homeWith({ daypartContext: { daypart: 'EVENING', label: 'Evening Snacks', greeting: 'Chai-time cravings?', categoryId: 20 } });
    expect(screen.getByTestId('home-greeting')).toHaveTextContent('Chai-time cravings?');
    expect(screen.getByTestId('daypart-shortcut')).toBeTruthy();
  });

  test('#2 closed kitchen shows the pre-order banner with the opening time', async () => {
    await homeWith({ isStoreOpen: false, opensAtIst: inMinutes(120) });
    expect(screen.getByTestId('preorder-banner')).toBeTruthy();
    expect(screen.getByTestId('preorder-title')).toHaveTextContent(/Kitchen opens at/);
    await fireEvent.press(screen.getByTestId('preorder-cta'));
    expect(usePrefs.getState().preorderAt).toMatch(/\+05:30$/);
  });

  test('#4 flash drop banner ticks and one-tap adds at the flash price', async () => {
    await homeWith({
      activeFlashDrops: [{ id: 5, menuItemId: fries.id, title: 'Fries Frenzy', flashPrice: 49, originalPrice: 99, stockLeft: 2, endsAtIst: inMinutes(34) }],
    });
    expect(screen.getByTestId('flash-meta-5')).toHaveTextContent(/Only 2 left · 3[34]:\d\d left/);
    await fireEvent.press(screen.getByTestId('flash-add-5'));
    expect(useCart.getState().lines[0]).toMatchObject({ menuItemId: fries.id, unitPrice: 49 });
  });

  test('#3 choosing Dine-In opens the table sheet; a typed table sets DINE_IN', async () => {
    await homeWith();
    await fireEvent.press(screen.getByTestId('segment-DINE_IN'));
    expect(await screen.findByTestId('table-sheet')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('table-input'), 'Table 12');
    await fireEvent.press(screen.getByTestId('table-confirm'));
    expect(usePrefs.getState()).toMatchObject({ fulfillment: 'DINE_IN', tableNumber: '12' });
    expect(await screen.findByTestId('table-chip')).toBeTruthy();
  });

  test('#6 diet chips appear when the menu has diet data and filter the list', async () => {
    const eggless = makeItem({ id: 777, name: 'Eggless Brownie Shake', dietaryTags: ['EGGLESS'] });
    await homeWith({ items: [...catalog.items, eggless] });
    await fireEvent.press(screen.getByTestId('diet-EGGLESS'));
    expect(screen.getByText('Eggless Brownie Shake')).toBeTruthy();
    expect(screen.queryByText('Paneer Tikka Sando')).toBeNull();
  });

  test('#22 Bronze sees the secret dish locked with an unlock hint', async () => {
    await signIn();
    const secret = makeItem({ id: 888, name: 'Truffle Smash Sando', memberTier: 'SILVER' });
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.catalog('ANN'), { ...catalog, items: [...catalog.items, secret] });
    client.setQueryData(queryKeys.rewards, { ...rewards, tier: 'BRONZE', tierProgress: { current: 'BRONZE', next: 'SILVER', ordersToNext: 2, completedOrders: 3 } });
    client.setQueryData(queryKeys.orders, { orders: [], yourUsual: [] });
    await renderWithProviders(<HomeScreen />, client);
    expect(screen.getByTestId('secret-lock-888')).toBeTruthy();
    expect(screen.getByTestId('secret-hint-888')).toHaveTextContent('Unlock at Silver Tier — 2 more orders');
    expect(screen.queryByTestId('secret-add-888')).toBeNull();
  });

  test('#5 My Usual shows saved creations; one tap adds them with their options', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.orders, { orders: [], yourUsual: [] });
    client.setQueryData(queryKeys.savedCreations, {
      creations: [{ id: 3, menuItemId: paneer.id, name: 'My Paneer', optionIds: [12], tag: null, createdAtIst: '2026-12-01T10:00:00' }],
    });
    await renderWithProviders(<HomeScreen />, client);
    await fireEvent.press(screen.getByTestId('creation-3'));
    expect(useCart.getState().lines[0]).toMatchObject({ menuItemId: paneer.id, modifiers: [{ groupId: 1, optionId: 12 }] });
  });
});

describe('Search & dish sheet', () => {
  test('#21-voice: the mic degrades to a hint where speech is unavailable', async () => {
    installFetch(() => undefined);
    await renderWithProviders(<SearchScreen />, seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('voice-search'));
    expect(await screen.findByTestId('voice-hint')).toBeTruthy();
  });

  test('#6 dish sheet shows portion, macros, allergen warning and Save as My Usual', async () => {
    await signIn();
    usePassport.setState({ dietaryTags: ['NUT_FREE'] });
    const fetchMock = installFetch((url) => (url.includes('/saved-creations') ? { body: { creation: { id: 1, menuItemId: 999, name: 'x', optionIds: [], tag: null, createdAtIst: '' } } } : undefined));
    const dish: MenuItem = { ...fries, id: 999, portionInfo: { serves: 1, grams: 180 }, macros: { kcal: 320, proteinG: 6 }, allergens: ['NUTS'] };
    const onConfirm = jest.fn();
    await renderWithProviders(<CustomizeSheet item={dish} onClose={noop} onConfirm={onConfirm} />, seedBrowse(testQueryClient()));
    expect(screen.getByTestId('dish-portion')).toHaveTextContent('Serves 1 · 180g');
    expect(screen.getByTestId('dish-macros')).toHaveTextContent('320 kcal · 6g Protein');
    expect(screen.getByTestId('allergen-warning')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('save-usual'));
    await fireEvent.press(screen.getByTestId('customize-add'));
    expect(onConfirm).toHaveBeenCalled();
    await waitFor(() => expect(calls(fetchMock, '/saved-creations')).toHaveLength(1));
    expect(lastBody(fetchMock, '/saved-creations')).toMatchObject({ menuItemId: 999, optionIds: [] });
  });
});

/* ── Precision checkout (#8–#10, #13, #23, #3) ───────────────────────────── */

describe('Checkout precision cards', () => {
  const placed = makeOrder({ id: 77, status: 'NEW' });
  const routes = (extra: (url: string) => object | undefined = () => undefined) =>
    installFetch((url, init) => {
      const e = extra(url);
      if (e) return e;
      if (url.endsWith('/api/v1/app/quote')) return { body: { ...quote, ...(bodyOf(init) as { useWallet?: boolean }).useWallet ? { walletApplied: 40, amountPayable: 241.4 } : {} } };
      if (url.endsWith('/api/v1/app/serviceability')) return { body: { serviceable: true, liveDeliveryEtaMins: 28, deliveryFee: 0, freeDeliveryAbove: 299 } };
      if (url.endsWith('/api/v1/app/orders') && init.method === 'POST') return { status: 201, body: { order: placed } };
      return undefined;
    });

  const openCheckout = async (client = seedBrowse(testQueryClient())) => {
    client.setQueryData(queryKeys.addresses, [homeAddress]);
    await renderWithProviders(<CheckoutScreen />, client);
    return client;
  };

  test('#8 cutlery is off by default; toggles + dips go into both /quote and /orders', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    expect(screen.getByTestId('toggle-cutlery').props.value).toBe(false);
    expect(lastBody(fetchMock, '/quote')).not.toHaveProperty('cutleryRequested');

    await fireEvent(screen.getByTestId('toggle-cutlery'), 'valueChange', true);
    await fireEvent(screen.getByTestId('toggle-sauces'), 'valueChange', true);
    await fireEvent.press(screen.getByTestId('dips-plus'));
    await fireEvent.press(screen.getByTestId('dips-plus'));
    expect(screen.getByTestId('dips-count')).toHaveTextContent('2');
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ cutleryRequested: true, saucesOnSide: true, extraDips: 2 }));

    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(calls(fetchMock, '/api/v1/app/orders')).toHaveLength(1));
    expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({ cutleryRequested: true, saucesOnSide: true, extraDips: 2 });
    expect(useCheckoutExtras.getState().cutlery).toBe(false); // reset after placing
  });

  test('#11 rider presets toggle into the delivery instructions', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    routes();
    await openCheckout();
    await fireEvent.press(screen.getByTestId('preset-leave-at-security'));
    await fireEvent.press(screen.getByTestId('preset-avoid-dogs'));
    expect(screen.getByTestId('instructions').props.value).toBe('Leave at Security · Avoid Dogs');
  });

  test('#9 wallet toggle is quote-confirmed and lowers the amount to pay', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    routes();
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.wallet, { balance: 60, transactions: [] });
    await openCheckout(client);
    await fireEvent(screen.getByTestId('toggle-wallet'), 'valueChange', true);
    await waitFor(() => expect(screen.getByTestId('bill-wallet')).toBeTruthy());
    expect(screen.getByTestId('place-order')).toHaveTextContent(/241/);
  });

  test('#9 Lunch Pack credit toggle and Pass badge come from active plans', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.plans, {
      plans: [],
      active: [
        { id: 1, planCode: 'PASS30', kind: 'DELIVERY_PASS', status: 'ACTIVE', expiresAtIst: '2027-01-10T00:00:00' },
        { id: 2, planCode: 'PACK5', kind: 'MEAL_PACK', status: 'ACTIVE', mealsRemaining: 4, expiresAtIst: '2027-01-10T00:00:00' },
      ],
    });
    await openCheckout(client);
    expect(screen.getByTestId('pass-badge')).toBeTruthy();
    await fireEvent(screen.getByTestId('toggle-mealpack'), 'valueChange', true);
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ useMealPackCredit: true }));
  });

  test('#10/#13 someone else + gift: recipient is validated, then sent', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    await fireEvent(screen.getByTestId('toggle-someone-else'), 'valueChange', true);
    expect(await screen.findByTestId('checkout-blocker')).toHaveTextContent(/recipient/);
    await fireEvent.changeText(screen.getByTestId('recipient-name'), 'Amma');
    await fireEvent.changeText(screen.getByTestId('recipient-phone'), '9840012345');
    await fireEvent(screen.getByTestId('toggle-gift'), 'valueChange', true);
    await fireEvent.changeText(screen.getByTestId('gift-note'), 'Happy birthday!');
    await waitFor(() =>
      expect(lastBody(fetchMock, '/quote')).toMatchObject({
        recipient: { name: 'Amma', phone: '9840012345' },
        gift: { hidePrices: true, note: 'Happy birthday!' },
      }),
    );
  });

  test('#23 GST invoice pre-fills from the passport', async () => {
    await signIn();
    usePassport.setState({ companyName: 'Acme Pvt Ltd', gstin: '33AAACS1234A1Z5' });
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    await fireEvent(screen.getByTestId('toggle-gst'), 'valueChange', true);
    expect(screen.getByTestId('gst-company').props.value).toBe('Acme Pvt Ltd');
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ gstInvoice: { companyName: 'Acme Pvt Ltd', gstin: '33AAACS1234A1Z5' } }));
  });

  test('#3 dine-in: table in the body, ₹0 delivery/packaging, pay at table', async () => {
    await signIn();
    usePrefs.setState({ fulfillment: 'DINE_IN', tableNumber: '12' });
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    expect(screen.getByTestId('dinein-preview')).toHaveTextContent(/Table 12/);
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ fulfillmentType: 'DINE_IN', tableNumber: '12' }));
    expect(screen.queryByTestId('bill-packaging')).toBeNull();
    expect(screen.getByTestId('pay-PAY_AT_PICKUP')).toHaveTextContent(/Pay at Table/);
    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({ fulfillmentType: 'DINE_IN', tableNumber: '12', paymentMethod: 'PAY_AT_PICKUP', addressId: null }));
  });

  test('#2 a pre-order slot becomes scheduledFor', async () => {
    await signIn();
    const slot = inMinutes(90);
    usePrefs.setState({ preorderAt: slot });
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    expect(screen.getByTestId('schedule-preorder')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({ scheduledFor: slot }));
  });
});

/* ── #7 Group ordering ───────────────────────────────────────────────────── */

describe('Group ordering', () => {
  const cart = (over: Partial<GroupCart> = {}): GroupCart => ({
    code: 'K7Q2XM',
    storeCode: 'ANN',
    fulfillmentType: 'SELF_PICKUP',
    status: 'OPEN',
    budgetPerPerson: 250,
    createdAtIst: '2026-12-10T10:00:00',
    members: [
      { id: 1, name: 'Priya', isHost: true, items: [{ menuItemId: 101, quantity: 1, optionIds: [11], tag: 'For Priya', name: 'Paneer Tikka Sando', unitPrice: 189, lineTotal: 189 }], subtotal: 189 },
      { id: 2, name: 'Arun', isHost: false, items: [{ menuItemId: 201, quantity: 1, optionIds: [], tag: 'For Arun', name: 'Masala Fries', unitPrice: 99, lineTotal: 99 }], subtotal: 99 },
    ],
    ...over,
  });

  test('host starts a group with a budget and lands on its code', async () => {
    await signIn();
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: 'new' });
    const fetchMock = installFetch((url) => (url.endsWith('/group-carts') ? { status: 201, body: { cart: cart(), memberId: 1, memberSecret: 's3cret' } } : undefined));
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('budget-250'));
    await fireEvent.press(screen.getByTestId('start-group'));
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith({ pathname: '/group/[code]', params: { code: 'K7Q2XM' } }));
    expect(lastBody(fetchMock, '/group-carts')).toEqual({ storeCode: 'ANN', fulfillmentType: 'DELIVERY', hostName: 'Priya Raman', budgetPerPerson: 250 });
    expect(useGroupSeat.getState().seat).toMatchObject({ code: 'K7Q2XM', memberId: 1 });
  });

  test('a friend joins by name; picks are grouped by person with a live budget bar', async () => {
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: 'k7q2xm' });
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/group-carts/K7Q2XM/join')) return { body: { cart: cart(), memberId: 3, memberSecret: 'm3' } };
      if (url.endsWith('/group-carts/K7Q2XM')) return { body: { cart: cart() } };
      if (url.endsWith('/members/3/items')) return { body: { cart: cart() } };
      return undefined;
    });
    useCart.getState().add(draftFor(fries), cap);
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    expect(await screen.findByTestId('group-code')).toHaveTextContent('K7Q2XM');
    expect(within(screen.getByTestId('member-1')).getByText('Priya')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('member-name'), 'Divya');
    await fireEvent.press(screen.getByTestId('join-group'));
    expect(await screen.findByTestId('budget-left')).toHaveTextContent(/left of ₹250/);
    await fireEvent.press(screen.getByTestId('sync-picks'));
    await waitFor(() => expect(calls(fetchMock, '/members/3/items')).toHaveLength(1));
    expect(lastBody(fetchMock, '/members/3/items')).toMatchObject({ memberSecret: 'm3', items: [{ menuItemId: fries.id, tag: 'For Divya' }] });
    expect(screen.queryByTestId('group-checkout')).toBeNull(); // not the host
  });

  test('host checks out once and gets a per-person split to share', async () => {
    await signIn();
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: 'K7Q2XM' });
    useGroupSeat.setState({ seat: { code: 'K7Q2XM', memberId: 1, memberSecret: 's3cret', name: 'Priya' } });
    const order = makeOrder({ id: 55, tokenNumber: 'S-104', grandTotal: 321.6 });
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/checkout')) return { body: { order, split: [{ memberId: 1, name: 'Priya', amount: 210.8 }, { memberId: 2, name: 'Arun', amount: 110.8 }] } };
      if (url.endsWith('/group-carts/K7Q2XM')) return { body: { cart: cart() } };
      return undefined;
    });
    const shareSpy = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    await fireEvent.press(await screen.findByTestId('group-checkout'));
    await fireEvent.press(screen.getByTestId('group-pay-PAY_AT_PICKUP'));
    expect(await screen.findByTestId('split-sheet')).toBeTruthy();
    expect(lastBody(fetchMock, '/checkout')).toEqual({ memberSecret: 's3cret', paymentMethod: 'PAY_AT_PICKUP', addressId: null });
    expect(screen.getByTestId('split-1')).toHaveTextContent(/Priya₹211/);
    expect(screen.getByTestId('split-2')).toHaveTextContent(/Arun₹111/);
    await fireEvent.press(screen.getByTestId('split-share'));
    expect(shareSpy.mock.calls[0]?.[0]).toMatchObject({ message: expect.stringContaining('Total ₹322') });
    shareSpy.mockRestore();
  });
});

/* ── #11/#12 Smart address ───────────────────────────────────────────────── */

describe('Addresses: GPS pin, zone & gate photo', () => {
  test('GPS fills the form, shows the pin card with live serviceability, gate photo uploads', async () => {
    await signIn();
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/serviceability')) return { body: { serviceable: true, liveDeliveryEtaMins: 24, deliveryFee: 0, freeDeliveryAbove: 299, distanceKm: 2.1 } };
      if (url.endsWith('/uploads/customer-photo')) return { status: 201, body: { url: '/uploads/customer/gate1.jpg' } };
      return undefined;
    });
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.addresses, []);
    await renderWithProviders(<AddressesScreen />, client);
    await fireEvent.press(screen.getByTestId('add-address'));
    await fireEvent.press(screen.getByTestId('use-gps'));
    expect(await screen.findByTestId('pin-card')).toBeTruthy();
    expect(screen.getByTestId('pin-coords')).toHaveTextContent('13.082681, 80.270718 · ±12 m');
    expect(await screen.findByTestId('pin-zone')).toHaveTextContent('Delivers in ~24 min · 2.1 km · Free delivery');
    expect(lastBody(fetchMock, '/serviceability')).toEqual({ storeCode: 'ANN', pincode: '600040', lat: 13.082681, lng: 80.270718 });
    expect(screen.getByDisplayValue('Chennai')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('gate-photo-camera'));
    expect(await screen.findByTestId('gate-photo-preview')).toBeTruthy();
    const upload = calls(fetchMock, '/uploads/customer-photo')[0]?.[1] as RequestInit;
    expect(upload.body).toBeInstanceOf(FormData);
    expect((upload.headers as Record<string, string>)['Content-Type']).toBeUndefined();
  });
});

/* ── Tracker superpowers (#14–#20) ───────────────────────────────────────── */

describe('Tracker superpowers', () => {
  const view = (order: CustomerOrder) => <TrackerView order={order} live onCancel={noop} onRate={noop} onReceipt={noop} onReorder={noop} />;
  const fresh = (over: Partial<CustomerOrder> = {}) =>
    makeOrder({ id: 88, status: 'NEW', createdAtIst: new Date(Date.now() - 20_000).toISOString(), ...over });

  test('#14 "Forgot Something?" shows a live countdown and posts the add-on', async () => {
    await signIn();
    const fetchMock = installFetch((url) => (url.endsWith('/orders/88/addon') ? { body: { order: fresh(), addonTotal: 99 } } : undefined));
    await renderWithProviders(view(fresh()), seedBrowse(testQueryClient()));
    expect(screen.getByTestId('grace-label')).toHaveTextContent(/Forgot something\? 2:[345]\d/);
    await fireEvent.press(screen.getByTestId('grace-addon'));
    await fireEvent.press(screen.getByTestId(`addon-plus-${fries.id}`));
    await fireEvent.press(screen.getByTestId('addon-confirm'));
    await waitFor(() => expect(calls(fetchMock, '/orders/88/addon')).toHaveLength(1));
    expect(lastBody(fetchMock, '/orders/88/addon')).toEqual({ items: [{ menuItemId: fries.id, quantity: 1, optionIds: [], tag: '' }] });
  });

  test('#14 the pill is gone after 180 s or once the order is ready', async () => {
    const { rerender } = await renderWithProviders(view(fresh({ createdAtIst: new Date(Date.now() - 200_000).toISOString() })), seedBrowse(testQueryClient()));
    expect(screen.queryByTestId('grace-addon')).toBeNull();
    await rerender(view(fresh({ status: 'READY' })));
    expect(screen.queryByTestId('grace-addon')).toBeNull();
  });

  test('#16 pickup arrival buttons signal the counter', async () => {
    await signIn();
    const fetchMock = installFetch((url) => (url.endsWith('/arrival-signal') ? { body: { ok: true, signal: 'ARRIVED', signalledAtIst: '2026-12-10T10:10:00' } } : undefined));
    await renderWithProviders(view(fresh({ fulfillmentType: 'SELF_PICKUP', status: 'READY' })), seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('arrival-here'));
    await waitFor(() => expect(screen.getByTestId('arrival-here')).toHaveTextContent('Counter notified'));
    expect(lastBody(fetchMock, '/orders/88/arrival-signal')).toEqual({ signal: 'ARRIVED' });
  });

  test('#15 share link, seal badge, delay apology and live rider telemetry', async () => {
    installFetch(() => undefined);
    const shareSpy = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    useRiderFixes.getState().set(88, { lat: 13.08, lng: 80.27, distanceKm: 1.24, etaMins: 4, updatedAtIst: '2026-12-10T10:10:00' });
    await renderWithProviders(
      view(fresh({ status: 'OUT_FOR_DELIVERY', shareTrackToken: 'tok_ABCdef12', sealVerified: true, delayApologySentAt: '2026-12-10T10:30:00', delayApologyCredit: 50 })),
      seedBrowse(testQueryClient()),
    );
    expect(screen.getByTestId('seal-badge')).toHaveTextContent('Double-checked & tamper-sealed by Sandos Kitchen');
    expect(screen.getByTestId('delay-apology')).toHaveTextContent(/₹50 is in your Sandos Wallet/);
    expect(screen.getByTestId('rider-telemetry')).toHaveTextContent(/^1.2 km away · ~4 min/);
    await fireEvent.press(screen.getByTestId('share-tracking'));
    expect(shareSpy.mock.calls[0]?.[0]).toMatchObject({ url: `${DEV_DEFAULT_SERVER_URL}/track/tok_ABCdef12` });
    shareSpy.mockRestore();
  });

  test('#15 doorstep photo appears on completed deliveries', async () => {
    installFetch(() => undefined);
    await renderWithProviders(view(fresh({ status: 'COMPLETED', doorstepPhotoUrl: '/uploads/doorstep/88.jpg' })), seedBrowse(testQueryClient()));
    expect(screen.getByTestId('doorstep-photo')).toBeTruthy();
    expect(screen.queryByTestId('chat-open')).toBeNull();
  });

  test('#17 quick chat sends a preset over the API and shows the thread', async () => {
    await signIn();
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/orders/88/chat') && init.method === 'POST')
        return { status: 201, body: { message: { id: 2, orderId: 88, sender: 'CUSTOMER', text: (bodyOf(init) as { text: string }).text, createdAtIst: '2026-12-10T10:05:00' } } };
      if (url.endsWith('/orders/88/chat')) return { body: { messages: [{ id: 1, orderId: 88, sender: 'KITCHEN', text: 'Packing now!', createdAtIst: '2026-12-10T10:04:00' }] } };
      return undefined;
    });
    await renderWithProviders(view(fresh({ status: 'PREPARING' })), seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('chat-open'));
    expect(await screen.findByText('Packing now!')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('chat-preset-1'));
    expect(await screen.findByTestId('chat-msg-2')).toHaveTextContent('Coming down in 2 mins');
    expect(lastBody(fetchMock, '/orders/88/chat')).toEqual({ text: 'Coming down in 2 mins' });
  });

  test('#18 2-step support: pick item → issue → ticket with resolution', async () => {
    await signIn();
    const line = makeLine({ id: 'L1', name: 'Masala Fries', menuItemId: fries.id });
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/orders/88/support') && init.method === 'POST')
        return { status: 201, body: { ticket: { id: 7, orderId: 88, orderLineId: 'L1', issue: 'COLD', status: 'RESOLVED', creditAmount: 99, createdAtIst: '2026-12-10T10:20:00' } } };
      if (url.endsWith('/orders/88/support')) return { body: { tickets: [] } };
      return undefined;
    });
    await renderWithProviders(view(fresh({ status: 'COMPLETED', items: [line], completedAtIst: toIstIso(new Date(Date.now() - 30 * 60_000)) })), seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('support-open'));
    await fireEvent.press(screen.getByTestId('support-item-L1'));
    await fireEvent.press(screen.getByTestId('support-issue-COLD'));
    await fireEvent.press(screen.getByTestId('support-submit'));
    expect(await screen.findByTestId('support-ticket-7')).toHaveTextContent('Cold · ₹99 credited to your Sandos Wallet');
    expect(lastBody(fetchMock, '/orders/88/support')).toEqual({ orderLineId: 'L1', issue: 'COLD', photoUrl: null });
  });

  test('#18 support is hidden 2 h after completion', async () => {
    installFetch(() => undefined);
    await renderWithProviders(view(fresh({ status: 'COMPLETED', completedAtIst: toIstIso(new Date(Date.now() - 3 * 3600_000)) })), seedBrowse(testQueryClient()));
    expect(screen.queryByTestId('support-open')).toBeNull();
  });

  test('#20 GST PDF downloads with the bearer token and opens the share sheet', async () => {
    await signIn();
    installFetch(() => undefined);
    const { File } = jest.requireMock('expo-file-system') as { File: { downloadFileAsync: jest.Mock } };
    File.downloadFileAsync.mockClear();
    await renderWithProviders(view(fresh({ status: 'COMPLETED' })), seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('gst-pdf'));
    await waitFor(() => expect(Sharing.shareAsync).toHaveBeenCalled());
    const [url, , opts] = File.downloadFileAsync.mock.calls[0] as [string, unknown, { headers: Record<string, string> }];
    expect(url).toBe(`${DEV_DEFAULT_SERVER_URL}/api/v1/app/orders/88/invoice.pdf`);
    expect(opts.headers.Authorization).toBe('Bearer acc');
  });

  test('rating sheet: per-dish thumbs + private tags are sent only when used', async () => {
    const onSubmit = jest.fn();
    await renderWithProviders(
      <RatingSheet visible fulfillment="SELF_PICKUP" lines={[makeLine({ id: 'L1', name: 'Masala Fries' })]} onClose={noop} onSubmit={onSubmit} />,
    );
    await fireEvent.press(screen.getByTestId('Food-star-4'));
    await fireEvent.press(screen.getByTestId('dish-down-L1'));
    await fireEvent.press(screen.getByTestId('dish-tag-L1-soggy'));
    await fireEvent.press(screen.getByTestId('submit-review'));
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ foodRating: 4, dishRatings: [{ orderLineId: 'L1', thumbsUp: false, tags: ['Soggy'] }] }));
  });
});

/* ── Wallet, pass, passport, rewards, profile (#12, #19, #21) ────────────── */

describe('Account screens', () => {
  test('#12 wallet shows the balance and a signed ledger', async () => {
    await signIn();
    installFetch((url) =>
      url.endsWith('/api/v1/app/wallet')
        ? {
            body: {
              balance: 149,
              transactions: [
                { id: 1, type: 'APOLOGY_CREDIT', amountDelta: 50, balanceAfter: 50, note: 'Order #S-099', orderId: 99, createdAtIst: '2026-12-01T10:00:00' },
                { id: 2, type: 'SUPPORT_REFUND', amountDelta: 99, balanceAfter: 149, note: '', orderId: 88, createdAtIst: '2026-12-05T10:00:00' },
              ],
            },
          }
        : undefined,
    );
    await renderWithProviders(<WalletScreen />);
    expect(await screen.findByTestId('wallet-balance')).toHaveTextContent('₹149');
    expect(within(screen.getByTestId('wallet-tx-2')).getByText('+₹99')).toBeTruthy();
    expect(within(screen.getByTestId('wallet-tx-1')).getByText('Apology credit — late order')).toBeTruthy();
  });

  test('#19 pass screen activates a plan in one tap', async () => {
    await signIn();
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/plans/PACK5/activate')) return { body: { subscription: { id: 3, planCode: 'PACK5', kind: 'MEAL_PACK', status: 'ACTIVE', mealsRemaining: 5, expiresAtIst: '2027-01-10T00:00:00' } } };
      if (url.endsWith('/api/v1/app/plans'))
        return {
          body: {
            plans: [
              { code: 'PASS30', kind: 'DELIVERY_PASS', title: 'Sandos Pass', description: 'Free delivery for 30 days', price: 99, validityDays: 30 },
              { code: 'PACK5', kind: 'MEAL_PACK', title: '5-Meal Office Pack', description: 'Five lunches', price: 749, validityDays: 30, meals: 5 },
            ],
            active: [],
          },
        };
      return undefined;
    });
    await renderWithProviders(<PassScreen />);
    expect(await screen.findByTestId('plan-PACK5')).toHaveTextContent(/5 meals/);
    await fireEvent.press(screen.getByTestId('activate-PACK5'));
    await waitFor(() => expect(calls(fetchMock, '/plans/PACK5/activate')).toHaveLength(1));
  });

  test('passport saves diet, spice, GSTIN and flash opt-in to PATCH /me', async () => {
    await signIn();
    const fetchMock = installFetch((url) => (url.endsWith('/api/v1/app/me') ? { body: { customer } } : undefined));
    await renderWithProviders(<PassportScreen />);
    await fireEvent.press(screen.getByTestId('passport-diet-JAIN'));
    await fireEvent.press(screen.getByTestId('passport-spice-MILD'));
    await fireEvent.changeText(screen.getByTestId('passport-gstin'), '33aaacs1234a1z5');
    await fireEvent(screen.getByTestId('passport-flash'), 'valueChange', false);
    await fireEvent.press(screen.getByTestId('passport-save'));
    await waitFor(() => expect(calls(fetchMock, '/api/v1/app/me')).toHaveLength(1));
    expect(lastBody(fetchMock, '/api/v1/app/me')).toEqual({ dietaryTags: ['JAIN'], defaultSpiceLevel: 'MILD', companyName: '', gstin: '33AAACS1234A1Z5', flashDropsOptIn: false });
  });

  test('#21 rewards: tier ladder and the craving streak circles', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = testQueryClient();
    client.setQueryData(queryKeys.rewards, {
      ...rewards,
      tier: 'BRONZE',
      tierProgress: { current: 'BRONZE', next: 'SILVER', ordersToNext: 2, completedOrders: 3 },
      streak: { count: 2, target: 3, windowDays: 14, rewardPoints: 75, windowEndsAtIst: '2026-12-20T00:00:00' },
    });
    await renderWithProviders(<RewardsScreen />, client);
    expect(screen.getByTestId('tier-name')).toHaveTextContent('Bronze member');
    expect(screen.getByTestId('tier-next')).toHaveTextContent(/^2 more orders to Silver/);
    expect(screen.getByTestId('streak-label')).toHaveTextContent('2/3 orders in 14 days → Free 75 pts');
    expect(screen.getAllByTestId(/^streak-dot-/)).toHaveLength(3);
  });

  test('profile links wallet, pass and passport, and hosts the language switch', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = testQueryClient();
    client.setQueryData(queryKeys.wallet, { balance: 40, transactions: [] });
    await renderWithProviders(<ProfileScreen />, client);
    expect(screen.getByTestId('row-wallet')).toHaveTextContent(/₹40/);
    await fireEvent.press(screen.getByTestId('row-pass'));
    expect(router.push).toHaveBeenCalledWith('/pass');
    await fireEvent.press(screen.getByTestId('row-passport'));
    expect(router.push).toHaveBeenCalledWith('/passport');
    await act(async () => {
      await fireEvent.press(screen.getByTestId('lang-ta'));
    });
    expect(usePrefs.getState().locale).toBe('ta');
  });
});

/* ── Guardrails ──────────────────────────────────────────────────────────── */

describe('v2.0 guardrails', () => {
  test('a v3.1 server (404 on v4 routes) degrades quietly: no wallet card, no crash', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    installFetch((url) => (url.endsWith('/quote') ? { body: quote } : undefined));
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.addresses, [homeAddress]);
    await renderWithProviders(<CheckoutScreen />, client);
    await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent(/281/));
    expect(screen.queryByTestId('wallet-plan-card')).toBeNull();
    expect(screen.getByTestId('extras-card')).toBeTruthy();
  });

  test('group seat, checkout extras and rider fixes never persist to storage', async () => {
    useGroupSeat.getState().join({ code: 'K7Q2XM', memberId: 1, memberSecret: 's3cret', name: 'Priya' });
    useCheckoutExtras.getState().patch({ recipientPhone: '9840012345', gstin: '33AAACS1234A1Z5' });
    const keys = await AsyncStorage.getAllKeys();
    const dump = (await AsyncStorage.multiGet(keys)).map(([, v]) => v ?? '').join('\n');
    expect(dump).not.toContain('s3cret');
    expect(dump).not.toContain('9840012345');
  });
});
