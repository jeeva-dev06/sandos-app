import AsyncStorage from '@react-native-async-storage/async-storage';
import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { __resetRefreshState } from '@/api/client';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { draftFor } from '@/hooks/useCartActions';
import { itemCap } from '@/domain/cart';
import { useCart } from '@/store/cart';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { AuthScreen } from '@/screens/AuthScreen';
import { CheckoutScreen } from '@/screens/CheckoutScreen';
import { HomeScreen } from '@/screens/HomeScreen';
import { ProfileScreen } from '@/screens/ProfileScreen';
import { catalog, makeOrder, paneer, quote } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = { phone: '9876543210', name: 'Priya Raman', email: null, loyaltyPoints: 120, totalOrders: 7 };

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'guest', customer: null });
  usePrefs.setState({ fulfillment: 'DELIVERY', storeCode: 'ANN', addressId: null, theme: 'light' });
  useCart.setState({ storeCode: 'ANN', lines: [], offerCode: null, redeemPoints: false, clientOrderId: null });
  (router.push as jest.Mock).mockClear();
  (router.replace as jest.Mock).mockClear();
});

describe('Home', () => {
  test('renders the cached menu instantly with offers, live stock badges and the direct strip', async () => {
    installFetch(() => undefined);
    await renderWithProviders(<HomeScreen />, seedBrowse(testQueryClient()));

    expect(screen.getByText('Direct from Sandos · ₹0 Platform Fee · Live Kitchen Prices')).toBeTruthy();
    expect(screen.getByTestId('fulfillment-toggle')).toBeTruthy();
    // Only ALL + APP offers; APP gets the badge.
    expect(within(screen.getByTestId('offer-APPFIRST')).getByText('APP EXCLUSIVE')).toBeTruthy();
    expect(within(screen.getByTestId('offer-FLAT75')).queryByText('APP EXCLUSIVE')).toBeNull();
    expect(screen.queryByTestId('offer-OLDPROMO')).toBeNull();
    expect(screen.queryByTestId('offer-COUNTER10')).toBeNull();
    // Dish cards with live kitchen state.
    expect(screen.getByText('Paneer Tikka Sando')).toBeTruthy();
    expect(within(screen.getByTestId('stock-101')).getByText('ONLY 3 LEFT')).toBeTruthy();
    expect(within(screen.getByTestId('stock-202')).getByText('SOLD OUT')).toBeTruthy();
    expect(screen.getByText('4.6')).toBeTruthy();
    expect(screen.getByText('₹229')).toBeTruthy(); // struck original of the discounted chicken
    expect(screen.queryByTestId('home-skeleton')).toBeNull();
  });

  test('ADD → stepper, Veg Only filter, and the KOT tag flows through the customise sheet', async () => {
    installFetch(() => undefined);
    await renderWithProviders(<HomeScreen />, seedBrowse(testQueryClient()));

    await fireEvent.press(screen.getByTestId('add-Masala Fries'));
    expect(screen.getByTestId('qty-Masala Fries')).toHaveTextContent('1');
    await fireEvent.press(screen.getByTestId('inc-Masala Fries'));
    expect(screen.getByTestId('qty-Masala Fries')).toHaveTextContent('2');

    await fireEvent.press(screen.getByTestId('filter-veg'));
    expect(screen.queryByText('Peri Peri Chicken Sando')).toBeNull();
    await fireEvent.press(screen.getByTestId('filter-veg'));
    expect(screen.getByText('Peri Peri Chicken Sando')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('add-Paneer Tikka Sando'));
    const sheet = screen.getByTestId('customize-sheet');
    await fireEvent.press(within(sheet).getByTestId('opt-12'));
    await fireEvent.press(within(sheet).getByTestId('kot-For Mom'));
    expect(screen.getByTestId('customize-add')).toHaveTextContent('ADD ITEM · ₹209');
    await fireEvent.press(screen.getByTestId('customize-add'));

    const paneerLine = useCart.getState().lines.find((l) => l.menuItemId === paneer.id);
    expect(paneerLine).toMatchObject({ itemTag: 'For Mom', modifiers: [{ groupId: 1, optionId: 12 }], unitPrice: 209 });
  });
});

describe('Cart & Checkout', () => {
  function fillCart() {
    const byId = new Map(catalog.items.map((i) => [i.id, i]));
    const cap = (id: number) => itemCap(byId.get(id));
    useCart.getState().add(draftFor(paneer, [{ groupId: 1, optionId: 11 }], 'For Mom', 2), cap);
    useCart.getState().setOfferCode('APPFIRST');
  }

  test('renders the server-authoritative bill, savings card and free delivery', async () => {
    fillCart();
    const fetchMock = installFetch((url) => (url.endsWith('/api/v1/app/quote') ? { body: quote } : undefined));
    await renderWithProviders(<CheckoutScreen />, seedBrowse(testQueryClient()));

    expect(await screen.findByTestId('bill-breakdown')).toBeTruthy();
    expect(screen.getByText('CGST 2.5%')).toBeTruthy();
    expect(screen.getByText('SGST 2.5%')).toBeTruthy();
    expect(within(screen.getByTestId('bill-delivery')).getByText('FREE')).toBeTruthy();
    expect(within(screen.getByTestId('bill-delivery')).getByText('₹30')).toBeTruthy();
    expect(screen.getByTestId('bill-grand-total')).toHaveTextContent('₹281.40');
    expect(screen.getByTestId('direct-savings')).toHaveTextContent(/^You save ₹86 vs\. aggregator apps/);
    expect(screen.getByTestId('free-delivery-message')).toHaveTextContent(/FREE delivery unlocked$/);
    expect(screen.getByTestId('applied-offer')).toHaveTextContent('APPFIRST applied');
    expect(screen.getByText('“For Mom”')).toBeTruthy();

    const quoteBody = bodyOf(fetchMock.mock.calls.find(([u]) => String(u).endsWith('/quote'))?.[1]) as { items: unknown[]; offerCode: string };
    expect(quoteBody.offerCode).toBe('APPFIRST');
    expect(quoteBody.items).toEqual([{ menuItemId: 101, quantity: 2, modifiers: [{ groupId: 1, optionId: 11 }], itemTag: 'For Mom' }]);

    // Guests are routed to OTP login from checkout.
    await fireEvent.press(screen.getByTestId('place-order'));
    expect(router.push).toHaveBeenCalledWith({ pathname: '/auth', params: { reason: 'checkout' } });
  });

  test('places the order once with an idempotent clientOrderId even on double-tap', async () => {
    fillCart();
    await setTokens('acc', 'ref');
    useSession.setState({ status: 'authenticated', customer });
    usePrefs.setState({ fulfillment: 'SELF_PICKUP' });
    const placed = makeOrder({ id: 77, fulfillmentType: 'SELF_PICKUP', paymentMethod: 'PAY_AT_PICKUP' });
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/api/v1/app/quote')) return { body: quote };
      if (url.endsWith('/api/v1/app/orders') && init.method === 'POST') return { body: { order: placed } };
      if (url.includes('/api/v1/app/me')) return { body: { customer } };
      if (url.includes('/api/v1/app/orders')) return { body: { orders: [placed], yourUsual: [] } };
      return undefined;
    });
    await renderWithProviders(<CheckoutScreen />, seedBrowse(testQueryClient()));
    expect(await screen.findByTestId('pickup-preview')).toBeTruthy();
    await waitFor(() => expect(screen.getByTestId('place-order')).toHaveTextContent('Place Order · ₹281.40'));

    const button = screen.getByTestId('place-order');
    // Second tap lands while the first request is still in flight.
    await fireEvent.press(button);
    await fireEvent.press(button);

    await waitFor(() => expect(router.replace).toHaveBeenCalledWith({ pathname: '/tracker/[id]', params: { id: '77' } }));
    const posts = fetchMock.mock.calls.filter(([u, i]) => String(u).endsWith('/api/v1/app/orders') && (i as RequestInit).method === 'POST');
    expect(posts).toHaveLength(1);
    const body = bodyOf(posts[0]?.[1]) as Record<string, unknown>;
    expect(body).toMatchObject({
      storeCode: 'ANN',
      fulfillmentType: 'SELF_PICKUP',
      paymentMethod: 'PAY_AT_PICKUP',
      offerCode: 'APPFIRST',
      addressId: null,
      scheduledFor: null,
    });
    expect(String(body.clientOrderId)).toMatch(/^[0-9a-f-]{36}$/);
    expect(useCart.getState().lines).toHaveLength(0);
  });
});

describe('OTP login', () => {
  test('shows the dev autofill pill only when the backend returns devOtp, then signs in', async () => {
    const onDone = jest.fn();
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/auth/request-otp')) return { body: { message: 'OTP sent', expiresInSeconds: 300, devOtp: '482913' } };
      if (url.endsWith('/auth/verify-otp')) return { body: { accessToken: 'acc', refreshToken: 'ref', customer } };
      return undefined;
    });
    await renderWithProviders(<AuthScreen reason="checkout" onDone={onDone} />);
    expect(screen.getByText('Sign in to place your order — your cart is saved.')).toBeTruthy();

    await fireEvent.changeText(screen.getByTestId('phone-input'), '98765 43210');
    await fireEvent.press(screen.getByTestId('send-otp'));
    expect(await screen.findByTestId('otp-input')).toBeTruthy();
    expect(screen.getByTestId('resend-timer')).toHaveTextContent('Resend code in 0:30');
    // The code itself is never rendered — only an autofill affordance.
    expect(screen.queryByText('482913')).toBeNull();
    await fireEvent.press(screen.getByTestId('dev-otp-pill'));

    await waitFor(() => expect(onDone).toHaveBeenCalled());
    const verify = fetchMock.mock.calls.find(([u]) => String(u).endsWith('/auth/verify-otp'));
    expect(bodyOf(verify?.[1])).toEqual({ phone: '9876543210', otp: '482913' });
    expect(useSession.getState()).toMatchObject({ status: 'authenticated', customer: { name: 'Priya Raman' } });
  });

  test('no devOtp → no autofill pill; invalid numbers cannot request an OTP', async () => {
    installFetch(() => ({ body: { message: 'OTP sent', expiresInSeconds: 300 } }));
    await renderWithProviders(<AuthScreen onDone={() => undefined} />);
    await fireEvent.changeText(screen.getByTestId('phone-input'), '1234567890');
    expect(screen.getByText('Enter a valid Indian mobile number')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('phone-input'), '9123456789');
    await fireEvent.press(screen.getByTestId('send-otp'));
    expect(await screen.findByTestId('otp-input')).toBeTruthy();
    expect(screen.queryByTestId('dev-otp-pill')).toBeNull();
  });
});

describe('Profile', () => {
  test('tapping the version 5× reveals the developer server URL setting with strict validation', async () => {
    useSession.setState({ status: 'authenticated', customer });
    installFetch(() => undefined);
    await renderWithProviders(<ProfileScreen />);
    expect(screen.getByTestId('loyalty-card')).toHaveTextContent(/120\s+points/);
    expect(screen.queryByTestId('server-url-panel')).toBeNull();

    for (let i = 0; i < 5; i += 1) await fireEvent.press(screen.getByTestId('app-version'));
    expect(screen.getByTestId('server-url-panel')).toBeTruthy();
    expect(screen.getByTestId('server-url-input').props.value).toBe(DEV_DEFAULT_SERVER_URL);

    await fireEvent.changeText(screen.getByTestId('server-url-input'), 'ftp://192.168.1.6');
    await fireEvent.press(screen.getByTestId('server-url-save'));
    expect(screen.getByText('Only http:// or https:// URLs are allowed')).toBeTruthy();
    expect(useServerConfig.getState().baseUrl).toBe(DEV_DEFAULT_SERVER_URL);
  });

  test('theme toggle switches to the espresso dark palette', async () => {
    installFetch(() => undefined);
    await renderWithProviders(<ProfileScreen />);
    await fireEvent(screen.getByTestId('theme-toggle'), 'valueChange', true);
    expect(usePrefs.getState().theme).toBe('dark');
    expect(screen.getByText('Espresso')).toBeTruthy();
  });
});
