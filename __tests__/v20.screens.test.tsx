import AsyncStorage from '@react-native-async-storage/async-storage';
import { Share } from 'react-native';
import * as Sharing from 'expo-sharing';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { __resetRefreshState } from '@/api/client';
import { queryKeys } from '@/api/queryClient';
import type { CatalogResponse, CustomerOrder, DaypartContext, FlashDrop, GroupCart, MenuItem, Subscription } from '@/api/types';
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
import { catalog, fries, homeAddress, makeItem, makeLine, makeOrder, makeV4Order, paneer, quote } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = {
  phone: '9876543210',
  name: 'Priya Raman',
  email: null,
  loyaltyPoints: 130,
  totalOrders: 7,
  // v4 me_to_dict keys
  loyaltyTier: 'BRONZE' as const,
  completedOrders: 3,
  nextTier: 'SILVER' as const,
  ordersToNextTier: 2,
  streakCount: 2,
  streakGoal: 3,
  streakBonusPoints: 75,
  streakEndsAtIst: '2026-12-20T00:00:00+05:30',
  walletBalance: 0,
  flashDropsOptIn: true,
  pushPayloadVersion: 2 as const,
};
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

const ctx = (over: Partial<DaypartContext> = {}): DaypartContext => ({
  currentDaypart: 'EVENING',
  greeting: 'Chai-time cravings?',
  subtitle: 'Fries, shakes and wraps',
  isStoreOpen: true,
  nextOpenTimeIst: null,
  openingHourIst: 10,
  closingHourIst: 23,
  ...over,
});

const flash = (over: Partial<FlashDrop> = {}): FlashDrop => ({
  id: 5,
  menuItemId: fries.id,
  title: 'Fries Frenzy',
  discountPercent: 50,
  totalQty: 10,
  remainingQty: 2,
  startsAtIst: inMinutes(-5),
  expiresAtIst: inMinutes(34),
  secondsLeft: 2040,
  isActive: true,
  isLive: true,
  createdBy: 'owner',
  itemName: 'Masala Fries',
  imageUrl: null,
  ...over,
});

const sub = (over: Partial<Subscription> & { planType: Subscription['plan']['planType'] }): Subscription => {
  const { planType, ...rest } = over;
  return {
    id: 1,
    plan: {
      id: planType === 'MEAL_PACK' ? 2 : 1,
      code: planType === 'MEAL_PACK' ? 'OFFICE_LUNCH_5' : 'SANDOS_PASS',
      name: planType === 'MEAL_PACK' ? '5-Meal Office Pack' : 'Sandos Pass',
      planType,
      price: planType === 'MEAL_PACK' ? 749 : 99,
      durationDays: 30,
      mealCredits: planType === 'MEAL_PACK' ? 5 : null,
      maxMealValue: planType === 'MEAL_PACK' ? 220 : null,
      storeId: null,
      isActive: true,
    },
    status: 'ACTIVE',
    remainingMeals: planType === 'MEAL_PACK' ? 4 : null,
    pricePaid: 99,
    paidVia: 'WALLET',
    startsAtIst: '2026-12-01T10:00:00+05:30',
    expiresAtIst: '2027-01-01T10:00:00+05:30',
    ...rest,
  };
};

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

  test('#1 daypart greeting comes from the server daypartContext', async () => {
    await homeWith({ daypartContext: ctx() });
    expect(screen.getByTestId('home-greeting')).toHaveTextContent('Chai-time cravings?');
    expect(screen.getByTestId('daypart-shortcut')).toBeTruthy(); // EVENING → "Sides"
  });

  test('#2 closed kitchen (isStoreOpen=false) shows the pre-order banner with nextOpenTimeIst', async () => {
    await homeWith({ daypartContext: ctx({ isStoreOpen: false, nextOpenTimeIst: inMinutes(120) }) });
    expect(screen.getByTestId('preorder-banner')).toBeTruthy();
    expect(screen.getByTestId('preorder-title')).toHaveTextContent(/Kitchen opens at/);
    await fireEvent.press(screen.getByTestId('preorder-cta'));
    expect(usePrefs.getState().preorderAt).toMatch(/\+05:30$/);
  });

  test('#4 flash drop banner ticks; one tap adds at the preview price and pins flashDropId', async () => {
    await homeWith({ activeFlashDrops: [flash()] });
    expect(screen.getByTestId('flash-meta-5')).toHaveTextContent(/Only 2 left · 3[34]:\d\d left/);
    await fireEvent.press(screen.getByTestId('flash-add-5'));
    expect(useCart.getState().lines[0]).toMatchObject({ menuItemId: fries.id, unitPrice: 49.5 });
    expect(useCart.getState().flashDrop).toEqual({ id: 5, menuItemId: fries.id });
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

  test('#6 diet chips appear when the menu has dietaryTags and filter the list', async () => {
    const eggless = makeItem({ id: 777, name: 'Eggless Brownie Shake', dietaryTags: ['EGGLESS'] });
    await homeWith({ items: [...catalog.items, eggless] });
    await fireEvent.press(screen.getByTestId('diet-EGGLESS'));
    expect(screen.getByText('Eggless Brownie Shake')).toBeTruthy();
    expect(screen.queryByText('Paneer Tikka Sando')).toBeNull();
  });

  test('#22 a Bronze customer (GET /me) sees a minLoyaltyTier=SILVER dish locked with an unlock hint', async () => {
    await signIn();
    const secret = makeItem({ id: 888, name: 'Truffle Smash Sando', minLoyaltyTier: 'SILVER' });
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.catalog('ANN'), { ...catalog, items: [...catalog.items, secret] });
    client.setQueryData(queryKeys.orders, { orders: [], yourUsual: [] });
    await renderWithProviders(<HomeScreen />, client);
    expect(screen.getByTestId('secret-lock-888')).toBeTruthy();
    expect(screen.getByTestId('secret-hint-888')).toHaveTextContent('Unlock at Silver Tier — 2 more orders');
    expect(screen.queryByTestId('secret-add-888')).toBeNull();
  });

  test('#5 My Usual shows saved creations (label, itemTag); one tap adds them with their options', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.orders, { orders: [], yourUsual: [] });
    client.setQueryData(queryKeys.savedCreations, {
      creations: [
        {
          id: 3,
          label: 'My Paneer',
          storeId: 1,
          menuItemId: paneer.id,
          optionIds: [12],
          itemTag: null,
          itemName: paneer.name,
          price: 219,
          imageUrl: null,
          isAvailable: true,
          createdAtIst: '2026-12-01T10:00:00+05:30',
        },
      ],
    });
    await renderWithProviders(<HomeScreen />, client);
    expect(screen.getByText('My Paneer')).toBeTruthy();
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

  test('#6 dish sheet shows portionInfo, kcal/protein, verified photos, allergen warning and saves SavedCreationIn', async () => {
    await signIn();
    usePassport.setState({ dietaryPrefs: ['NUT_FREE'] });
    const fetchMock = installFetch((url) => (url.includes('/saved-creations') ? { status: 201, body: { creation: { id: 1, label: 'x' } } } : undefined));
    const dish: MenuItem = {
      ...fries,
      id: 999,
      portionInfo: '1 tub · 180 g',
      caloriesKcal: 320,
      proteinG: 6,
      allergens: ['Peanuts'],
      verifiedPhotos: ['/uploads/c_0123456789abcdef0123456789abcdef.jpg'],
    };
    const onConfirm = jest.fn();
    await renderWithProviders(<CustomizeSheet item={dish} onClose={noop} onConfirm={onConfirm} />, seedBrowse(testQueryClient()));
    expect(screen.getByTestId('dish-portion')).toHaveTextContent('1 tub · 180 g');
    expect(screen.getByTestId('dish-macros')).toHaveTextContent('320 kcal · 6g Protein');
    expect(screen.getByTestId('dish-photo-0')).toBeTruthy();
    expect(screen.getByTestId('allergen-warning')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('save-usual'));
    await fireEvent.press(screen.getByTestId('customize-add'));
    expect(onConfirm).toHaveBeenCalled();
    await waitFor(() => expect(calls(fetchMock, '/saved-creations')).toHaveLength(1));
    expect(lastBody(fetchMock, '/saved-creations')).toMatchObject({ storeCode: 'ANN', menuItemId: 999, optionIds: [], label: expect.any(String) });
  });
});

/* ── Precision checkout (#8–#10, #13, #23, #3) ───────────────────────────── */

describe('Checkout precision cards', () => {
  const placed = makeOrder({ id: 77, status: 'NEW' });
  const routes = (extra: (url: string, init: RequestInit) => object | undefined = () => undefined) =>
    installFetch((url, init) => {
      const e = extra(url, init);
      if (e) return e;
      if (url.endsWith('/api/v1/app/quote')) {
        const b = bodyOf(init) as { useWalletBalance?: boolean };
        return { body: { ...quote, ...(b.useWalletBalance ? { walletBalance: 60, walletAmountUsed: 40, amountPayable: 241.4 } : {}) } };
      }
      if (url.endsWith('/api/v1/app/serviceability')) return { body: { serviceable: true, liveDeliveryEtaMins: 28, deliveryFee: 0, freeDeliveryAbove: 299 } };
      if (url.endsWith('/api/v1/app/orders') && init.method === 'POST') return { status: 201, body: { order: placed } };
      return undefined;
    });

  const openCheckout = async (client = seedBrowse(testQueryClient())) => {
    client.setQueryData(queryKeys.addresses, [homeAddress]);
    await renderWithProviders(<CheckoutScreen />, client);
    return client;
  };

  test('/quote always opts into apiVersion 4; cutlery, sauce and dips go into /orders by name', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    expect(screen.getByTestId('toggle-cutlery').props.value).toBe(false);
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ apiVersion: 4 }));
    expect(lastBody(fetchMock, '/quote')).not.toHaveProperty('includeCutlery');

    await fireEvent(screen.getByTestId('toggle-cutlery'), 'valueChange', true);
    await fireEvent(screen.getByTestId('toggle-sauces'), 'valueChange', true);
    await fireEvent.press(screen.getByTestId('dip-garlic-mayo'));
    await fireEvent.press(screen.getByTestId('dip-peri-peri'));
    expect(screen.getByTestId('dips-count')).toHaveTextContent('2/5');

    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(calls(fetchMock, '/api/v1/app/orders')).toHaveLength(1));
    expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({
      apiVersion: 4,
      includeCutlery: true,
      sauceOnSide: true,
      dipSelections: ['Garlic mayo', 'Peri-peri'],
    });
    const sent = lastBody(fetchMock, '/api/v1/app/orders') ?? {};
    for (const legacy of ['cutleryRequested', 'saucesOnSide', 'extraDips', 'useWallet', 'recipient', 'gift', 'gstInvoice']) expect(sent).not.toHaveProperty(legacy);
    expect(useCheckoutExtras.getState().cutlery).toBe(false); // reset after placing
  });

  test('#11 rider presets PATCH the address deliveryPresets enum', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes((url, init) =>
      url.endsWith(`/api/v1/app/addresses/${homeAddress.id}`) && init.method === 'PATCH'
        ? { body: { address: { ...homeAddress, deliveryPresets: (bodyOf(init) as { deliveryPresets: string[] }).deliveryPresets } } }
        : undefined,
    );
    await openCheckout();
    await fireEvent.press(screen.getByTestId('preset-LEAVE_AT_SECURITY'));
    await waitFor(() => expect(calls(fetchMock, `/addresses/${homeAddress.id}`)).toHaveLength(1));
    expect(lastBody(fetchMock, `/addresses/${homeAddress.id}`)).toEqual({ deliveryPresets: ['LEAVE_AT_SECURITY'] });
  });

  test('#9 wallet toggle sends useWalletBalance; the bill shows walletAmountUsed and amountPayable', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.wallet, { walletBalance: 60, transactions: [] });
    await openCheckout(client);
    await fireEvent(screen.getByTestId('toggle-wallet'), 'valueChange', true);
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ apiVersion: 4, useWalletBalance: true }));
    await waitFor(() => expect(screen.getByTestId('bill-wallet')).toBeTruthy());
    expect(screen.getByTestId('place-order')).toHaveTextContent(/241/);
    expect(lastBody(fetchMock, '/quote')).not.toHaveProperty('paymentMethod', 'WALLET');
  });

  test('#9 meal-pack toggle and Pass badge come from GET /subscriptions/me', async () => {
    await signIn();
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.mySubscriptions, {
      subscriptions: [],
      active: [sub({ planType: 'FREE_DELIVERY_PASS' }), sub({ id: 2, planType: 'MEAL_PACK' })],
    });
    await openCheckout(client);
    expect(screen.getByTestId('pass-badge')).toBeTruthy();
    await fireEvent(screen.getByTestId('toggle-mealpack'), 'valueChange', true);
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ useMealPackCredit: true }));
  });

  test('#10/#13 someone else + gift: recipient is validated, then sent as recipientName/recipientPhone/isGift', async () => {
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
    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(calls(fetchMock, '/api/v1/app/orders')).toHaveLength(1));
    expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({
      recipientName: 'Amma',
      recipientPhone: '9840012345',
      isGift: true,
      giftNote: 'Happy birthday!',
      hidePricesOnReceipt: true,
    });
  });

  test('#23 GST invoice pre-fills from the passport and sends billingCompanyName/billingGstin', async () => {
    await signIn();
    usePassport.setState({ companyName: 'Acme Pvt Ltd', gstin: '33AAACS1234A1Z5' });
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    await fireEvent(screen.getByTestId('toggle-gst'), 'valueChange', true);
    expect(screen.getByTestId('gst-company').props.value).toBe('Acme Pvt Ltd');
    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(calls(fetchMock, '/api/v1/app/orders')).toHaveLength(1));
    expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({ billingCompanyName: 'Acme Pvt Ltd', billingGstin: '33AAACS1234A1Z5' });
  });

  test('#3 dine-in: tableNumber in /quote and /orders, ₹0 delivery/packaging, pay at table', async () => {
    await signIn();
    usePrefs.setState({ fulfillment: 'DINE_IN', tableNumber: '12' });
    useCart.getState().add(draftFor(fries), cap);
    const fetchMock = routes();
    await openCheckout();
    expect(screen.getByTestId('dinein-preview')).toHaveTextContent(/Table 12/);
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ fulfillmentType: 'DINE_IN', tableNumber: '12', apiVersion: 4 }));
    expect(screen.queryByTestId('bill-packaging')).toBeNull();
    expect(screen.getByTestId('pay-PAY_AT_PICKUP')).toHaveTextContent(/Pay at Table/);
    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() =>
      expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({ fulfillmentType: 'DINE_IN', tableNumber: '12', paymentMethod: 'PAY_AT_PICKUP', addressId: null }),
    );
  });

  test('#4 a flash dish in the cart sends flashDropId to /quote and /orders', async () => {
    await signIn();
    useCart.getState().add({ ...draftFor(fries), unitPrice: 49.5 }, cap);
    useCart.getState().setFlashDrop({ id: 5, menuItemId: fries.id });
    const fetchMock = routes();
    await openCheckout();
    await waitFor(() => expect(lastBody(fetchMock, '/quote')).toMatchObject({ flashDropId: 5 }));
    await fireEvent.press(screen.getByTestId('place-order'));
    await waitFor(() => expect(lastBody(fetchMock, '/api/v1/app/orders')).toMatchObject({ flashDropId: 5 }));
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

/* ── #7 Group carts ──────────────────────────────────────────────────────── */

describe('Group carts', () => {
  const CODE = 'SND-7K2QXM';
  const cart = (over: Partial<GroupCart> = {}): GroupCart => ({
    code: CODE,
    status: 'OPEN',
    fulfillmentType: 'SELF_PICKUP',
    storeId: 1,
    perPersonBudgetCap: 250,
    isHost: false,
    expiresAtIst: '2026-12-10T13:00:00+05:30',
    version: 3,
    orderId: null,
    participants: [
      {
        participantName: 'Priya',
        itemsTotal: 189,
        remainingBudget: 61,
        items: [{ id: 11, menuItemId: 101, name: 'Paneer Tikka Sando', quantity: 1, optionIds: [11], note: '', unitPrice: 189, lineTotal: 189 }],
      },
      {
        participantName: 'Arun',
        itemsTotal: 99,
        remainingBudget: 151,
        items: [{ id: 12, menuItemId: 201, name: 'Masala Fries', quantity: 1, optionIds: [], note: '', unitPrice: 99, lineTotal: 99 }],
      },
    ],
    totals: { subtotal: 288, discount: 0, deliveryFee: 0, packagingFee: 10, cgst: 7.45, sgst: 7.45, grandTotal: 312.9 },
    splitSummary: [
      { participantName: 'Priya', itemsTotal: 189, shareOfFeesAndTax: 15.35, totalOwed: 204.35 },
      { participantName: 'Arun', itemsTotal: 99, shareOfFeesAndTax: 9.55, totalOwed: 108.55 },
    ],
    ...over,
  });

  test('host starts a group (GroupCartIn) and lands on its SND- code', async () => {
    await signIn();
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: 'new' });
    const fetchMock = installFetch((url) => (url.endsWith('/group-carts') ? { status: 201, body: { groupCart: cart({ isHost: true }) } } : undefined));
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('budget-250'));
    await fireEvent.press(screen.getByTestId('start-group'));
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith({ pathname: '/group/[code]', params: { code: CODE } }));
    expect(lastBody(fetchMock, '/group-carts')).toEqual({ storeCode: 'ANN', fulfillmentType: 'DELIVERY', hostName: 'Priya Raman', perPersonBudgetCap: 250 });
    expect(useGroupSeat.getState().seat).toEqual({ code: CODE, name: 'Priya Raman', editKeys: {} });
  });

  test('a guest joins by name, adds a pick (one POST per line), keeps its edit key and removes it with X-Edit-Key', async () => {
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: 'snd7k2qxm' });
    const withDivya = cart({
      participants: [
        ...cart().participants,
        {
          participantName: 'Divya',
          itemsTotal: 99,
          remainingBudget: 151,
          items: [{ id: 31, menuItemId: fries.id, name: 'Masala Fries', quantity: 1, optionIds: [], note: '', unitPrice: 99, lineTotal: 99 }],
        },
      ],
    });
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith(`/group-carts/${CODE}/items`) && init.method === 'POST') return { status: 201, body: { itemId: 31, editKey: 'ek_31', groupCart: withDivya } };
      if (url.endsWith(`/group-carts/${CODE}/items/31`) && init.method === 'DELETE') return { body: { groupCart: cart() } };
      if (url.endsWith(`/group-carts/${CODE}`)) return { body: { groupCart: cart() } };
      return undefined;
    });
    useCart.getState().add(draftFor(fries), cap);
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    expect(await screen.findByTestId('group-code')).toHaveTextContent(CODE);
    expect(within(screen.getByTestId('participant-0')).getByText('Priya')).toBeTruthy();
    expect(screen.queryByTestId('remove-line-11')).toBeNull(); // not ours, not the host

    await fireEvent.changeText(screen.getByTestId('member-name'), 'arun');
    expect(screen.getByTestId('name-taken')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('member-name'), 'Divya');
    await fireEvent.press(screen.getByTestId('join-group'));
    expect(await screen.findByTestId('budget-left')).toHaveTextContent(/left of ₹250/);

    await fireEvent.press(screen.getByTestId('sync-picks'));
    await waitFor(() => expect(calls(fetchMock, `/group-carts/${CODE}/items`)).toHaveLength(1));
    expect(lastBody(fetchMock, `/group-carts/${CODE}/items`)).toEqual({ participantName: 'Divya', menuItemId: fries.id, quantity: 1, optionIds: [] });
    expect(useGroupSeat.getState().seat?.editKeys).toEqual({ 31: 'ek_31' });
    expect(useCart.getState().lines).toHaveLength(0);

    await fireEvent.press(await screen.findByTestId('remove-line-31'));
    await waitFor(() => expect(calls(fetchMock, '/items/31')).toHaveLength(1));
    const del = calls(fetchMock, '/items/31')[0]?.[1] as RequestInit & { headers: Record<string, string> };
    expect(del.method).toBe('DELETE');
    expect(del.headers['X-Edit-Key']).toBe('ek_31');
    expect(screen.queryByTestId('group-checkout')).toBeNull(); // not the host
  });

  test('the host checks out once (GroupCheckoutIn) and shares the server splitSummary', async () => {
    await signIn();
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: CODE });
    useGroupSeat.getState().join(CODE, 'Priya');
    const order = makeOrder({ id: 55, tokenNumber: 'S-104', grandTotal: 312.9 });
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/checkout')) return { body: { order, splitSummary: cart().splitSummary, code: CODE } };
      if (url.endsWith(`/group-carts/${CODE}`)) return { body: { groupCart: cart({ isHost: true }) } };
      return undefined;
    });
    const shareSpy = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    expect(await screen.findByTestId('remove-line-12')).toBeTruthy(); // the host may remove any line
    await fireEvent.press(screen.getByTestId('group-checkout'));
    await fireEvent.press(screen.getByTestId('group-pay-PAY_AT_PICKUP'));
    expect(await screen.findByTestId('split-sheet')).toBeTruthy();
    expect(lastBody(fetchMock, '/checkout')).toEqual({ clientOrderId: expect.any(String), paymentMethod: 'PAY_AT_PICKUP', addressId: null, tableNumber: null });
    expect(screen.getByTestId('split-0')).toHaveTextContent(/Priya.*₹204\.35/);
    expect(screen.getByTestId('split-1')).toHaveTextContent(/Arun.*₹108\.55/);
    await fireEvent.press(screen.getByTestId('split-share'));
    expect(shareSpy.mock.calls[0]?.[0]).toMatchObject({ message: expect.stringContaining('Total ₹312.90') });
    shareSpy.mockRestore();
  });

  test('a cart the server cannot price shows its {error} and blocks checkout', async () => {
    await signIn();
    (useLocalSearchParams as jest.Mock).mockReturnValue({ code: CODE });
    installFetch((url) => (url.endsWith(`/group-carts/${CODE}`) ? { body: { groupCart: cart({ isHost: true, totals: { error: 'Masala Fries is sold out' } }) } } : undefined));
    await renderWithProviders(<GroupScreen />, seedBrowse(testQueryClient()));
    expect(await screen.findByTestId('group-totals-error')).toHaveTextContent('Masala Fries is sold out');
    expect(screen.getByTestId('group-checkout')).toBeDisabled();
  });
});

/* ── #11/#12 Smart address ───────────────────────────────────────────────── */

describe('Addresses: GPS pin, zone & gate photo', () => {
  test('GPS fills the form, shows the pin card with live serviceability, gate photo uploads', async () => {
    await signIn();
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/serviceability')) return { body: { serviceable: true, liveDeliveryEtaMins: 24, deliveryFee: 0, freeDeliveryAbove: 299, distanceKm: 2.1 } };
      if (url.endsWith('/uploads/customer-photo')) return { status: 201, body: { url: '/uploads/c_0123456789abcdef0123456789abcdef.jpg' } };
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
    expect([...(upload.body as FormData).keys()]).toEqual(['file']);
    expect((upload.headers as Record<string, string>)['Content-Type']).toBeUndefined();
  });
});

/* ── Tracker superpowers (#14–#20) ───────────────────────────────────────── */

describe('Tracker superpowers', () => {
  const TOKEN = 'tok_ABCdef12-345678901234';
  const view = (order: CustomerOrder) => <TrackerView order={order} live onCancel={noop} onRate={noop} onReceipt={noop} onReorder={noop} />;
  const fresh = (over: Partial<CustomerOrder> = {}) =>
    makeOrder({ id: 88, status: 'NEW', createdAtIst: new Date(Date.now() - 20_000).toISOString(), ...over });

  test('#14 "Forgot Something?" shows a live countdown and posts AddonIn {items}; the toast uses the new total', async () => {
    await signIn();
    const before = fresh();
    const fetchMock = installFetch((url) =>
      url.endsWith('/orders/88/addon') ? { body: { order: { ...before, grandTotal: before.grandTotal + 99, addonCount: 1 } } } : undefined,
    );
    await renderWithProviders(view(before), seedBrowse(testQueryClient()));
    expect(screen.getByTestId('grace-label')).toHaveTextContent(/Forgot something\? 2:[345]\d/);
    await fireEvent.press(screen.getByTestId('grace-addon'));
    await fireEvent.press(screen.getByTestId(`addon-plus-${fries.id}`));
    await fireEvent.press(screen.getByTestId('addon-confirm'));
    await waitFor(() => expect(calls(fetchMock, '/orders/88/addon')).toHaveLength(1));
    expect(lastBody(fetchMock, '/orders/88/addon')).toEqual({ items: [{ menuItemId: fries.id, quantity: 1, optionIds: [], tag: '' }] });
  });

  test('#14 the pill is gone after 180 s, once the order is ready, or when canAddItems is false', async () => {
    const { rerender } = await renderWithProviders(view(fresh({ createdAtIst: new Date(Date.now() - 200_000).toISOString() })), seedBrowse(testQueryClient()));
    expect(screen.queryByTestId('grace-addon')).toBeNull();
    await rerender(view(fresh({ status: 'READY' })));
    expect(screen.queryByTestId('grace-addon')).toBeNull();
    await rerender(view(fresh({ canAddItems: false })));
    expect(screen.queryByTestId('grace-addon')).toBeNull();
  });

  test('#16 pickup arrival posts {signal} and reads pickupArrivalSignal from the returned order', async () => {
    await signIn();
    const order = fresh({ fulfillmentType: 'SELF_PICKUP', status: 'READY' });
    const fetchMock = installFetch((url) =>
      url.endsWith('/arrival-signal') ? { body: { order: { ...order, pickupArrivalSignal: 'ARRIVED', pickupArrivalAtIst: '2026-12-10T10:10:00+05:30' } } } : undefined,
    );
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.order(88), order);
    await renderWithProviders(view(order), client);
    await fireEvent.press(screen.getByTestId('arrival-here'));
    await waitFor(() => expect(calls(fetchMock, '/orders/88/arrival-signal')).toHaveLength(1));
    expect(lastBody(fetchMock, '/orders/88/arrival-signal')).toEqual({ signal: 'ARRIVED' });
    expect(client.getQueryData<CustomerOrder>(queryKeys.order(88))?.pickupArrivalSignal).toBe('ARRIVED');
  });

  test('#15 share link, seal badge, wallet APOLOGY_CREDIT apology and live rider telemetry', async () => {
    await signIn();
    installFetch(() => undefined);
    const shareSpy = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    useRiderFixes.getState().set(88, { lat: 13.08, lng: 80.27, at: '2026-12-10T04:40:00+00:00' });
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.wallet, {
      walletBalance: 50,
      transactions: [
        { id: 9, type: 'APOLOGY_CREDIT', amountDelta: 50, balanceAfter: 50, note: 'Sorry, your order is running late', orderId: 88, createdAtIst: '2026-12-10T10:30:00+05:30' },
      ],
    });
    await renderWithProviders(view(fresh({ status: 'OUT_FOR_DELIVERY', shareTrackToken: TOKEN, sealVerified: true, etaMins: 4 })), client);
    expect(screen.getByTestId('seal-badge')).toHaveTextContent('Double-checked & tamper-sealed by Sandos Kitchen');
    expect(screen.getByTestId('delay-apology')).toHaveTextContent(/₹50 is in your Sandos Wallet/);
    expect(screen.getByTestId('rider-telemetry')).toHaveTextContent(/^Your rider is ~4 min away/);
    expect(screen.getByTestId('rider-telemetry')).toHaveTextContent(/updated 10:10 AM/);
    await fireEvent.press(screen.getByTestId('share-tracking'));
    expect(shareSpy.mock.calls[0]?.[0]).toMatchObject({ url: `${DEV_DEFAULT_SERVER_URL}/track/${TOKEN}` });
    shareSpy.mockRestore();
  });

  test('a full 11429a2 order renders: rider position from order.riderLocation, share link from shareTrackToken', async () => {
    installFetch(() => undefined);
    const order = makeV4Order({
      id: 88,
      status: 'OUT_FOR_DELIVERY',
      etaMins: 6,
      sealVerified: true,
      riderLocation: { lat: 13.08, lng: 80.27, updatedAtIst: '2026-12-10T10:12:00+05:30' },
    });
    await renderWithProviders(view(order), seedBrowse(testQueryClient()));
    expect(screen.getByTestId('rider-telemetry')).toHaveTextContent(/^Your rider is ~6 min away.*updated 10:12 AM/);
    expect(screen.getByTestId('share-tracking')).toBeTruthy();
    expect(screen.getByTestId('seal-badge')).toBeTruthy();
  });

  test('#15 no apology row for this order → no apology banner', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.wallet, { walletBalance: 0, transactions: [] });
    await renderWithProviders(view(fresh({ status: 'PREPARING' })), client);
    expect(screen.queryByTestId('delay-apology')).toBeNull();
  });

  test('#15 doorstep photo appears on completed deliveries', async () => {
    installFetch(() => undefined);
    await renderWithProviders(view(fresh({ status: 'COMPLETED', doorstepPhotoUrl: '/uploads/doorstep/88.jpg' })), seedBrowse(testQueryClient()));
    expect(screen.getByTestId('doorstep-photo')).toBeTruthy();
    expect(screen.queryByTestId('chat-open')).toBeNull();
  });

  test('#17 quick chat: GET …/messages (server presets), POST {body}', async () => {
    await signIn();
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/orders/88/messages') && init.method === 'POST')
        return {
          status: 201,
          body: {
            message: { id: 2, orderId: 88, senderRole: 'CUSTOMER', senderLabel: 'Priya', body: (bodyOf(init) as { body: string }).body, createdAtIst: '2026-12-10T10:05:00+05:30' },
          },
        };
      if (url.endsWith('/orders/88/messages'))
        return {
          body: {
            messages: [{ id: 1, orderId: 88, senderRole: 'KITCHEN', senderLabel: 'Sandos Kitchen', body: 'Packing now!', createdAtIst: '2026-12-10T10:04:00+05:30' }],
            presets: ['Please add extra napkins', 'Coming down in 2 mins'],
          },
        };
      return undefined;
    });
    await renderWithProviders(view(fresh({ status: 'PREPARING' })), seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('chat-open'));
    expect(await screen.findByText('Packing now!')).toBeTruthy();
    expect(screen.getByText('SANDOS KITCHEN')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('chat-preset-1'));
    expect(await screen.findByTestId('chat-msg-2')).toHaveTextContent('Coming down in 2 mins');
    expect(lastBody(fetchMock, '/orders/88/messages')).toEqual({ body: 'Coming down in 2 mins' });
  });

  test('#18 2-step support: pick a dish (or "Whole order") → issue → ticket (SupportTicketIn)', async () => {
    await signIn();
    const line = makeLine({ id: 'L1', name: 'Masala Fries', menuItemId: fries.id });
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/orders/88/support') && init.method === 'POST')
        return {
          status: 201,
          body: {
            ticket: {
              id: 7,
              orderId: 88,
              affectedItemName: 'Masala Fries',
              issueType: 'COLD',
              description: null,
              photoUrl: null,
              status: 'RESOLVED_WALLET',
              refundAmount: 99,
              resolutionNote: null,
              createdAtIst: '2026-12-10T10:20:00+05:30',
              resolvedAtIst: '2026-12-10T10:25:00+05:30',
            },
          },
        };
      if (url.endsWith('/api/v1/app/support')) return { body: { tickets: [] } };
      return undefined;
    });
    await renderWithProviders(
      view(fresh({ status: 'COMPLETED', items: [line], updatedAtIst: toIstIso(new Date(Date.now() - 30 * 60_000)) })),
      seedBrowse(testQueryClient()),
    );
    await fireEvent.press(screen.getByTestId('support-open'));
    expect(screen.getByTestId('support-item-1')).toHaveTextContent('Whole order');
    await fireEvent.press(screen.getByTestId('support-item-0'));
    await fireEvent.press(screen.getByTestId('support-issue-COLD'));
    await fireEvent.press(screen.getByTestId('support-submit'));
    expect(await screen.findByTestId('support-ticket-7')).toHaveTextContent('Cold · Masala Fries · ₹99.00 credited to your Sandos Wallet');
    expect(lastBody(fetchMock, '/orders/88/support')).toEqual({ affectedItemName: 'Masala Fries', issueType: 'COLD' });
  });

  test('#18 support is hidden 2 h after completion', async () => {
    installFetch(() => undefined);
    await renderWithProviders(view(fresh({ status: 'COMPLETED', updatedAtIst: toIstIso(new Date(Date.now() - 3 * 3600_000)) })), seedBrowse(testQueryClient()));
    expect(screen.queryByTestId('support-open')).toBeNull();
  });

  test('#20 GST PDF (and the gift receipt for gift orders) downloads with the bearer token', async () => {
    await signIn();
    installFetch(() => undefined);
    const { File } = jest.requireMock('expo-file-system') as { File: { downloadFileAsync: jest.Mock } };
    File.downloadFileAsync.mockClear();
    await renderWithProviders(view(fresh({ status: 'COMPLETED', isGift: true })), seedBrowse(testQueryClient()));
    await fireEvent.press(screen.getByTestId('gst-pdf'));
    await waitFor(() => expect(Sharing.shareAsync).toHaveBeenCalled());
    const [url, , opts] = File.downloadFileAsync.mock.calls[0] as [string, unknown, { headers: Record<string, string> }];
    expect(url).toBe(`${DEV_DEFAULT_SERVER_URL}/api/v1/app/orders/88/invoice.pdf`);
    expect(opts.headers.Authorization).toBe('Bearer acc');
    await fireEvent.press(screen.getByTestId('gift-receipt-pdf'));
    await waitFor(() => expect(File.downloadFileAsync).toHaveBeenCalledTimes(2));
    expect(File.downloadFileAsync.mock.calls[1]?.[0]).toBe(`${DEV_DEFAULT_SERVER_URL}/api/v1/app/orders/88/invoice.pdf?gift_receipt=true`);
  });

  test('rating sheet: dishFeedback {menuItemId, isPositive, tags} only when used', async () => {
    const onSubmit = jest.fn();
    await renderWithProviders(
      <RatingSheet visible fulfillment="SELF_PICKUP" lines={[makeLine({ id: 'L1', name: 'Masala Fries', menuItemId: fries.id })]} onClose={noop} onSubmit={onSubmit} />,
    );
    await fireEvent.press(screen.getByTestId('Food-star-4'));
    await fireEvent.press(screen.getByTestId('dish-down-L1'));
    await fireEvent.press(screen.getByTestId('dish-tag-L1-soggy'));
    await fireEvent.press(screen.getByTestId('submit-review'));
    expect(onSubmit).toHaveBeenCalledWith(
      expect.objectContaining({ foodRating: 4, dishFeedback: [{ menuItemId: fries.id, isPositive: false, tags: ['Soggy'] }] }),
    );
    expect(onSubmit.mock.calls[0]?.[0]).not.toHaveProperty('dishRatings');
    expect(onSubmit.mock.calls[0]?.[0]).not.toHaveProperty('photos');
  });
});

/* ── Wallet, pass, passport, rewards, profile (#12, #19, #21) ────────────── */

describe('Account screens', () => {
  test('#12 wallet shows walletBalance and a signed ledger', async () => {
    await signIn();
    installFetch((url) =>
      url.endsWith('/api/v1/app/wallet')
        ? {
            body: {
              walletBalance: 149,
              transactions: [
                { id: 1, type: 'APOLOGY_CREDIT', amountDelta: 50, balanceAfter: 50, note: 'Order #S-099', orderId: 99, createdAtIst: '2026-12-01T10:00:00+05:30' },
                { id: 2, type: 'SUPPORT_REFUND', amountDelta: 99, balanceAfter: 149, note: '', orderId: 88, createdAtIst: '2026-12-05T10:00:00+05:30' },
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

  test('#19 plans screen lists /plans and activates via POST /subscriptions/activate {planCode, paymentMode}', async () => {
    await signIn();
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/subscriptions/activate') && init.method === 'POST')
        return { status: 201, body: { subscription: sub({ id: 3, planType: 'MEAL_PACK', remainingMeals: 5 }), walletBalance: 51 } };
      if (url.endsWith('/subscriptions/me')) return { body: { subscriptions: [], active: [] } };
      if (url.endsWith('/api/v1/app/plans'))
        return { body: { plans: [sub({ planType: 'FREE_DELIVERY_PASS' }).plan, sub({ planType: 'MEAL_PACK' }).plan] } };
      if (url.endsWith('/api/v1/app/me')) return { body: { ...customer, walletBalance: 51 } };
      return undefined;
    });
    await renderWithProviders(<PassScreen />);
    expect(await screen.findByTestId('plan-OFFICE_LUNCH_5')).toHaveTextContent(/5 meals/);
    await fireEvent.press(screen.getByTestId('activate-OFFICE_LUNCH_5'));
    await waitFor(() => expect(calls(fetchMock, '/subscriptions/activate')).toHaveLength(1));
    expect(lastBody(fetchMock, '/subscriptions/activate')).toEqual({ planCode: 'OFFICE_LUNCH_5', paymentMode: 'WALLET' });
    await waitFor(() => expect(useSession.getState().customer?.walletBalance).toBe(51));
  });

  test('passport saves dietaryPrefs, spice, GSTIN and flash opt-in to PATCH /me', async () => {
    await signIn();
    const fetchMock = installFetch((url) => (url.endsWith('/api/v1/app/me') ? { body: customer } : undefined));
    await renderWithProviders(<PassportScreen />);
    await fireEvent.press(screen.getByTestId('passport-diet-JAIN'));
    await fireEvent.press(screen.getByTestId('passport-spice-MILD'));
    await fireEvent.changeText(screen.getByTestId('passport-gstin'), '33aaacs1234a1z5');
    await fireEvent(screen.getByTestId('passport-flash'), 'valueChange', false);
    await fireEvent.press(screen.getByTestId('passport-save'));
    await waitFor(() => expect(calls(fetchMock, '/api/v1/app/me')).toHaveLength(1));
    expect(lastBody(fetchMock, '/api/v1/app/me')).toEqual({
      dietaryPrefs: ['JAIN'],
      defaultSpiceLevel: 'MILD',
      companyName: '',
      gstin: '33AAACS1234A1Z5',
      flashDropsOptIn: false,
    });
  });

  test('#21 rewards: tier ladder and craving streak from GET /me', async () => {
    await signIn();
    installFetch(() => undefined);
    await renderWithProviders(<RewardsScreen />, testQueryClient());
    expect(screen.getByTestId('tier-name')).toHaveTextContent('Bronze member');
    expect(screen.getByTestId('tier-next')).toHaveTextContent(/^2 more orders to Silver/);
    expect(screen.getByTestId('streak-label')).toHaveTextContent('2/3 orders in 14 days → Free 75 pts');
    expect(screen.getAllByTestId(/^streak-dot-/)).toHaveLength(3);
  });

  test('profile links wallet, pass and passport, and hosts the language switch', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = testQueryClient();
    client.setQueryData(queryKeys.wallet, { walletBalance: 40, transactions: [] });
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
  test('a v3.1 server (404 on v4 routes, no v4 quote keys) degrades quietly: no wallet card, no crash', async () => {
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

  test('group edit keys, checkout extras and rider fixes never persist to storage', async () => {
    useGroupSeat.getState().join('SND-7K2QXM', 'Priya');
    useGroupSeat.getState().rememberKey(31, 'ek_s3cret');
    useCheckoutExtras.getState().patch({ recipientPhone: '9840012345', gstin: '33AAACS1234A1Z5' });
    const keys = await AsyncStorage.getAllKeys();
    const dump = (await AsyncStorage.multiGet(keys)).map(([, v]) => v ?? '').join('\n');
    expect(dump).not.toContain('ek_s3cret');
    expect(dump).not.toContain('9840012345');
  });
});
