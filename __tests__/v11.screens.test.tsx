import AsyncStorage from '@react-native-async-storage/async-storage';
import { Linking, Share } from 'react-native';
import * as Clipboard from 'expo-clipboard';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { __resetRefreshState } from '@/api/client';
import { queryKeys } from '@/api/queryClient';
import type { StoreBranch } from '@/api/types';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { itemCap } from '@/domain/cart';
import { istDateKey } from '@/domain/time';
import { draftFor } from '@/hooks/useCartActions';
import { useCart } from '@/store/cart';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { KitchenPulsePill } from '@/components/kitchen/KitchenPulsePill';
import { DishImage } from '@/components/ui';
import { CheckoutScreen } from '@/screens/CheckoutScreen';
import { HomeScreen } from '@/screens/HomeScreen';
import { NotificationsScreen } from '@/screens/NotificationsScreen';
import { RewardsScreen } from '@/screens/RewardsScreen';
import { TrackerView } from '@/screens/TrackerScreen';
import { catalog, fries, homeAddress, makeNotification, makeOrder, paneer, quote, rewards, store } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const customer = { phone: '9876543210', name: 'Priya Raman', email: null, loyaltyPoints: 130, totalOrders: 7 };
const noop = () => undefined;

async function signIn() {
  await setTokens('acc', 'ref');
  useSession.setState({ status: 'authenticated', customer, signedInAt: null });
}

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
  useSession.setState({ status: 'guest', customer: null, signedInAt: null });
  usePrefs.setState({ fulfillment: 'DELIVERY', storeCode: 'ANN', addressId: null, theme: 'light' });
  useCart.setState({ storeCode: 'ANN', lines: [], offerCode: null, redeemPoints: false, clientOrderId: null });
  (router.push as jest.Mock).mockClear();
});

describe('media + kitchen pulse', () => {
  test('dish photos resolve /uploads paths against the active server, placeholder when missing', async () => {
    await renderWithProviders(
      <>
        <DishImage uri="/uploads/dishes/burger.jpg" size={56} testID="with-photo" />
        <DishImage uri="" size={56} testID="no-photo" />
      </>,
    );
    expect(screen.getByTestId('with-photo-img').props.source).toEqual({ uri: `${DEV_DEFAULT_SERVER_URL}/uploads/dishes/burger.jpg` });
    expect(screen.queryByTestId('no-photo-img')).toBeNull();
  });

  test.each([
    ['LOW', 18, 'Kitchen Fast · ~18 mins'],
    ['MODERATE', 26, 'Steady Rush · ~26 mins'],
    ['BUSY', 35, 'Peak Kitchen · ~35 mins'],
  ] as const)('%s load renders its dot and live ETA', async (load, eta, label) => {
    const live: StoreBranch = { ...store, liveKitchenLoad: load, liveDeliveryEtaMins: eta };
    await renderWithProviders(<KitchenPulsePill store={live} fulfillment="DELIVERY" />);
    expect(screen.getByTestId('kitchen-pulse')).toHaveTextContent(label);
    expect(screen.getByTestId(`kitchen-pulse-dot-${load}`)).toBeTruthy();
  });

  test('Home header shows the live pulse from /stores plus the bell with its unread dot', async () => {
    await signIn();
    installFetch(() => undefined);
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.stores, [{ ...store, liveKitchenLoad: 'MODERATE', liveDeliveryEtaMins: 26 }]);
    client.setQueryData(queryKeys.orders, { orders: [], yourUsual: [] });
    client.setQueryData(queryKeys.addresses, []);
    client.setQueryData(queryKeys.notifications, { notifications: [makeNotification()], unreadCount: 3 });
    await renderWithProviders(<HomeScreen />, client);

    expect(screen.getByTestId('kitchen-pulse')).toHaveTextContent('Steady Rush · ~26 mins');
    expect(screen.getByTestId('notification-badge')).toHaveTextContent('3');
    await fireEvent.press(screen.getByTestId('notification-bell'));
    expect(router.push).toHaveBeenCalledWith('/notifications');
    await fireEvent.press(screen.getByTestId('loyalty-chip'));
    expect(router.push).toHaveBeenCalledWith('/rewards');
  });
});

describe('checkout: serviceability & upsells', () => {
  const cap = (id: number) => itemCap(catalog.items.find((i) => i.id === id));

  test('an unserviceable address shows a clear notice and 1-tap switches to Self-Pickup', async () => {
    await signIn();
    useCart.getState().add(draftFor(paneer, [{ groupId: 1, optionId: 11 }], null, 1), cap);
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/api/v1/app/quote')) return { body: quote };
      if (url.endsWith('/api/v1/app/serviceability'))
        return { body: { serviceable: false, storeCode: 'ANN', pincode: '600040', reason: 'Outside our 6 km delivery radius', pickupAvailable: true } };
      return undefined;
    });
    const client = seedBrowse(testQueryClient());
    client.setQueryData(queryKeys.addresses, [homeAddress]);
    await renderWithProviders(<CheckoutScreen />, client);

    const notice = await screen.findByTestId('unserviceable-notice');
    expect(within(notice).getByText('Outside our 6 km delivery radius')).toBeTruthy();
    await waitFor(() => expect(screen.getByTestId('checkout-blocker')).toHaveTextContent('This address is outside the delivery zone'));
    expect(bodyOf(fetchMock.mock.calls.find(([u]) => String(u).endsWith('/serviceability'))?.[1])).toEqual({
      storeCode: 'ANN',
      pincode: '600040',
      lat: null,
      lng: null,
    });

    await fireEvent.press(screen.getByTestId('switch-to-pickup'));
    expect(usePrefs.getState().fulfillment).toBe('SELF_PICKUP');
    expect(await screen.findByTestId('pickup-preview')).toBeTruthy();
    expect(screen.queryByTestId('unserviceable-notice')).toBeNull();
  });

  test('"Complete Your Meal" shows the free-delivery pill; + ADD puts it in the cart and re-quotes', async () => {
    useCart.getState().add(draftFor(paneer, [{ groupId: 1, optionId: 11 }], null, 1), cap);
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/api/v1/app/quote')) return { body: quote };
      if (url.endsWith('/api/v1/app/upsells'))
        return {
          body: {
            items: [
              { menuItemId: fries.id, name: fries.name, price: 99, imageUrl: '/uploads/dishes/fries.jpg', isVeg: true, highlight: 'UNLOCKS_FREE_DELIVERY' },
              { menuItemId: paneer.id, name: paneer.name, price: 189, isVeg: true, highlight: 'PAIRS_WELL' }, // already in cart
            ],
          },
        };
      return undefined;
    });
    await renderWithProviders(<CheckoutScreen />, seedBrowse(testQueryClient()));

    const rail = await screen.findByTestId('upsell-rail', {}, { timeout: 2000 });
    expect(within(rail).getByText('UNLOCKS FREE DELIVERY')).toBeTruthy();
    expect(screen.queryByTestId(`upsell-${paneer.id}`)).toBeNull();
    const upsellBody = bodyOf(fetchMock.mock.calls.find(([u]) => String(u).endsWith('/upsells'))?.[1]);
    expect(upsellBody).toEqual({ storeCode: 'ANN', fulfillmentType: 'DELIVERY', items: [{ menuItemId: 101, quantity: 1, optionIds: [11], tag: '' }] });

    await fireEvent.press(screen.getByTestId(`upsell-add-${fries.id}`));
    expect(useCart.getState().lines.map((l) => l.menuItemId)).toEqual([paneer.id, fries.id]);
    await waitFor(() => {
      const quotes = fetchMock.mock.calls.filter(([u]) => String(u).endsWith('/quote'));
      const last = bodyOf(quotes[quotes.length - 1]?.[1]) as { items: { menuItemId: number }[] };
      expect(last.items.map((i) => i.menuItemId)).toEqual([paneer.id, fries.id]);
    });
  });
});

describe('tracker: delivery handoff & merchant reply', () => {
  const view = (o: ReturnType<typeof makeOrder>) =>
    renderWithProviders(<TrackerView order={o} live onCancel={noop} onRate={noop} onReceipt={noop} onReorder={noop} />);

  test('OUT_FOR_DELIVERY delivery: rider card with 1-tap call and the 4-digit handoff PIN', async () => {
    const open = jest.spyOn(Linking, 'openURL').mockResolvedValue(undefined);
    await view(makeOrder({ status: 'OUT_FOR_DELIVERY', deliveryPartnerName: 'Karthik', deliveryPartnerPhone: '9123456780', deliveryPin: '4821' }));
    expect(screen.getByTestId('rider-name')).toHaveTextContent('Karthik');
    expect(within(screen.getByTestId('handoff-pin')).getByText('SHARE PIN WITH RIDER')).toBeTruthy();
    expect([0, 1, 2, 3].map((i) => screen.getByTestId(`pin-digit-${i}`).props.children)).toEqual(['4', '8', '2', '1']);
    await fireEvent.press(screen.getByTestId('call-rider'));
    expect(open).toHaveBeenCalledWith('tel:+919123456780');
    open.mockRestore();
  });

  test('unnamed rider defaults; no phone → no call button; no handoff before dispatch or for pickup', async () => {
    const first = await view(makeOrder({ status: 'OUT_FOR_DELIVERY', deliveryPartnerName: null, deliveryPin: '0007' }));
    expect(screen.getByTestId('rider-name')).toHaveTextContent('Sandos Delivery Partner');
    expect(screen.queryByTestId('call-rider')).toBeNull();
    await first.unmount();

    const second = await view(makeOrder({ status: 'READY', deliveryPin: '4821' }));
    expect(screen.queryByTestId('delivery-handoff')).toBeNull();
    await second.unmount();

    await view(makeOrder({ status: 'OUT_FOR_DELIVERY', fulfillmentType: 'SELF_PICKUP', deliveryPin: '4821' }));
    expect(screen.queryByTestId('handoff-pin')).toBeNull();
  });

  test('COMPLETED order shows the customer rating with the "Reply from Sandos" note', async () => {
    await view(
      makeOrder({
        status: 'COMPLETED',
        hasReview: true,
        review: { id: 3, orderId: 9001, foodRating: 4, tags: [], comment: 'Loved the sourdough', createdAtIst: '2026-12-09T21:00:00+05:30', merchantReply: 'Thank you, Priya — see you soon!' },
      }),
    );
    expect(screen.getByTestId('your-review')).toHaveTextContent(/Loved the sourdough/);
    expect(within(screen.getByTestId('merchant-reply')).getByText('REPLY FROM SANDOS')).toBeTruthy();
    expect(screen.getByText('Thank you, Priya — see you soon!')).toBeTruthy();
  });
});

describe('rewards & referrals', () => {
  test('ledger shows signed points with running balance; copy and share the referral code', async () => {
    await signIn();
    installFetch(() => undefined);
    const share = jest.spyOn(Share, 'share').mockResolvedValue({ action: 'sharedAction', activityType: undefined });
    const client = testQueryClient();
    client.setQueryData(queryKeys.rewards, rewards);
    await renderWithProviders(<RewardsScreen />, client);

    expect(screen.getByTestId('rewards-balance')).toHaveTextContent(/130\s+points/);
    expect(screen.getByText('₹1 = 1 pt · redeem at checkout')).toBeTruthy();
    expect(screen.getByTestId('referral-count')).toHaveTextContent('2 referred');
    expect(screen.getByTestId('txn-points-2')).toHaveTextContent('+50');
    expect(screen.getByTestId('txn-points-3')).toHaveTextContent('-20');
    expect(within(screen.getByTestId('txn-2')).getByText('Referral bonus')).toBeTruthy();
    expect(within(screen.getByTestId('txn-3')).getByText('Bal 130')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('copy-referral'));
    expect(Clipboard.setStringAsync).toHaveBeenCalledWith('SANDOS-PR1234');
    await fireEvent.press(screen.getByTestId('share-referral'));
    expect(share).toHaveBeenCalledWith({ message: expect.stringContaining('SANDOS-PR1234') });
    share.mockRestore();
  });

  test('apply-code box validates locally, then POSTs the normalised code and hides itself', async () => {
    await signIn();
    const fetchMock = installFetch((url) =>
      url.endsWith('/api/v1/app/referrals/apply')
        ? { body: { ok: true, message: 'Code applied!', rewards: { ...rewards, canApplyReferral: false, appliedReferralCode: 'SANDOS-AB12CD' } } }
        : url.endsWith('/api/v1/app/me')
          ? { body: customer }
          : undefined,
    );
    const client = testQueryClient();
    client.setQueryData(queryKeys.rewards, rewards);
    await renderWithProviders(<RewardsScreen />, client);

    await fireEvent.changeText(screen.getByTestId('referral-input'), 'friend50');
    await fireEvent.press(screen.getByTestId('apply-referral-submit'));
    expect(screen.getByText('Codes look like SANDOS-AB12CD')).toBeTruthy();
    expect(fetchMock.mock.calls.some(([u]) => String(u).endsWith('/referrals/apply'))).toBe(false);

    await fireEvent.changeText(screen.getByTestId('referral-input'), 'sandos ab12cd');
    await fireEvent.press(screen.getByTestId('apply-referral-submit'));
    await waitFor(() => expect(screen.queryByTestId('apply-referral')).toBeNull());
    const call = fetchMock.mock.calls.find(([u]) => String(u).endsWith('/referrals/apply'));
    expect(bodyOf(call?.[1])).toEqual({ code: 'SANDOS-AB12CD' });
  });
});

describe('notifications inbox', () => {
  test('groups Today / Earlier, marks all read in one tap, and opens the tracker for order updates', async () => {
    await signIn();
    const today = `${istDateKey()}T10:00:00+05:30`;
    const inbox = [
      makeNotification({ id: 11, createdAtIst: today }),
      makeNotification({ id: 12, kind: 'OFFER', title: 'APPFIRST is live', orderId: null, createdAtIst: today }),
      makeNotification({ id: 13, isRead: true, title: 'Delivered', createdAtIst: '2026-01-02T20:00:00+05:30' }),
    ];
    let readAll = false;
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/api/v1/app/notifications/read-all') && init.method === 'POST') {
        readAll = true;
        return { body: { ok: true, unreadCount: 0 } };
      }
      if (url.includes('/api/v1/app/notifications?'))
        return { body: { notifications: inbox.map((n) => ({ ...n, isRead: n.isRead || readAll })), unreadCount: readAll ? 0 : 2 } };
      return undefined;
    });
    const client = testQueryClient();
    client.setQueryData(queryKeys.notifications, { unreadCount: 2, notifications: inbox });
    await renderWithProviders(<NotificationsScreen />, client);

    expect(within(screen.getByTestId('group-Today')).getByText('APPFIRST is live')).toBeTruthy();
    expect(within(screen.getByTestId('group-Earlier')).getByText('Delivered')).toBeTruthy();
    expect(screen.getByTestId('unread-11')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('mark-all-read'));
    await waitFor(() => expect(screen.queryByTestId('unread-11')).toBeNull());
    expect(screen.queryByTestId('mark-all-read')).toBeNull();
    expect(fetchMock.mock.calls.some(([u, i]) => String(u).endsWith('/notifications/read-all') && (i as RequestInit).method === 'POST')).toBe(true);

    await fireEvent.press(screen.getByTestId('notification-11'));
    expect(router.push).toHaveBeenCalledWith('/tracker/9001');
    await act(async () => undefined);
  });
});
