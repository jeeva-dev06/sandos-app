import AsyncStorage from '@react-native-async-storage/async-storage';
import Constants from 'expo-constants';
import * as Notifications from 'expo-notifications';
import { QueryClient } from '@tanstack/react-query';
import { __resetRefreshState } from '@/api/client';
import { checkServiceability, fetchNotifications, fetchRewards, fetchUpsells } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { StoreBranch, UpsellItem } from '@/api/types';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { merchantReply, pinDigits, riderName, riderTelUrl, showDeliveryHandoff } from '@/domain/handoff';
import { kitchenPulse, liveEtaMins } from '@/domain/kitchen';
import { badgeLabel, groupNotifications, orderIdFromPush, trackerHrefForPush } from '@/domain/notifications';
import { signedPoints, validateReferralCode } from '@/domain/rewards';
import { istDateKey } from '@/domain/time';
import { unlocksFreeDelivery, upsellLabel, visibleUpsells } from '@/domain/upsells';
import { applyLiveEvent } from '@/hooks/useLiveOrders';
import { resolveMediaUrl } from '@/lib/media';
import { __setNotificationsModule, obtainPushToken, releasePushToken, subscribeToNotifications, syncPushToken } from '@/lib/notifications';
import { StorageKeys } from '@/lib/storageKeys';
import { makeItem, makeNotification, makeOrder, store } from './helpers/fixtures';
import { installFetch } from './helpers/http';

const BASE = 'http://192.168.1.6:8000';
const PROJECT = '0f6d3a5e-1c2b-4d8e-9a7f-3b2c1d0e9f8a';
type Fn = jest.Mock;
const N = Notifications as unknown as {
  getPermissionsAsync: Fn;
  requestPermissionsAsync: Fn;
  getExpoPushTokenAsync: Fn;
  getLastNotificationResponseAsync: Fn;
  __listeners: { received: ((n: unknown) => void)[]; response: ((r: unknown) => void)[] };
};
// jest-expo's Constants is frozen; this suite needs to steer the runtime (Expo Go vs build) and EAS id.
jest.mock('expo-constants', () => {
  const constants = { executionEnvironment: 'standalone', expoConfig: { name: 'Sandos', slug: 'sandos', extra: {} } };
  return {
    __esModule: true,
    default: constants,
    ExecutionEnvironment: { Bare: 'bare', Standalone: 'standalone', StoreClient: 'storeClient' },
  };
});
const consts = Constants as unknown as { executionEnvironment: string; expoConfig: { extra: Record<string, unknown> } };
function setExtra(extra: Record<string, unknown>): void {
  consts.expoConfig = { ...consts.expoConfig, extra };
}

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
});

describe('resolveMediaUrl', () => {
  test('prefixes relative /uploads paths with the active server', () => {
    expect(resolveMediaUrl('/uploads/dishes/burger.jpg', BASE)).toBe(`${BASE}/uploads/dishes/burger.jpg`);
    expect(resolveMediaUrl('uploads/dishes/burger.jpg', BASE)).toBe(`${BASE}/uploads/dishes/burger.jpg`);
  });

  test('strips duplicate slashes from both sides but keeps the scheme', () => {
    expect(resolveMediaUrl('//uploads//dishes///burger.jpg', `${BASE}/`)).toBeNull(); // protocol-relative is refused
    expect(resolveMediaUrl('/uploads//dishes///burger.jpg', `${BASE}///`)).toBe(`${BASE}/uploads/dishes/burger.jpg`);
    expect(resolveMediaUrl('/uploads/a.jpg?v=2//x', `${BASE}/`)).toBe(`${BASE}/uploads/a.jpg?v=2//x`);
  });

  test('passes absolute https URLs through untouched', () => {
    expect(resolveMediaUrl('https://cdn.sandos.app/dishes/burger.jpg', BASE)).toBe('https://cdn.sandos.app/dishes/burger.jpg');
    expect(resolveMediaUrl('HTTPS://cdn.sandos.app//dishes/burger.jpg', BASE)).toBe('HTTPS://cdn.sandos.app/dishes/burger.jpg');
  });

  test('null, empty, unsafe schemes or an invalid base fall back to the placeholder (null)', () => {
    expect(resolveMediaUrl(null, BASE)).toBeNull();
    expect(resolveMediaUrl(undefined, BASE)).toBeNull();
    expect(resolveMediaUrl('', BASE)).toBeNull();
    expect(resolveMediaUrl('   ', BASE)).toBeNull();
    expect(resolveMediaUrl('javascript:alert(1)', BASE)).toBeNull();
    expect(resolveMediaUrl('file:///etc/passwd', BASE)).toBeNull();
    expect(resolveMediaUrl('/uploads/a.jpg', '')).toBeNull();
  });
});

describe('live kitchen pulse', () => {
  const live = (over: Partial<StoreBranch>): StoreBranch => ({ ...store, ...over });

  test('LOW / MODERATE / BUSY map to honest labels with the live ETA for the chosen mode', () => {
    expect(kitchenPulse(live({ liveKitchenLoad: 'LOW', liveDeliveryEtaMins: 18 }), 'DELIVERY')).toMatchObject({
      label: 'Kitchen Fast · ~18 mins',
      tone: 'veg',
    });
    expect(kitchenPulse(live({ liveKitchenLoad: 'MODERATE', liveDeliveryEtaMins: 26 }), 'DELIVERY')?.label).toBe('Steady Rush · ~26 mins');
    expect(kitchenPulse(live({ liveKitchenLoad: 'BUSY', liveDeliveryEtaMins: 35, livePickupEtaMins: 22 }), 'SELF_PICKUP')).toMatchObject({
      label: 'Peak Kitchen · ~22 mins',
      tone: 'accent',
    });
  });

  test('no load from a v3.0 server → no pill; ETA falls back to the branch estimate', () => {
    expect(kitchenPulse(store, 'DELIVERY')).toBeNull();
    expect(liveEtaMins(store, 'DELIVERY')).toBe(30);
    expect(liveEtaMins(store, 'SELF_PICKUP')).toBe(15);
    expect(kitchenPulse(live({ liveKitchenLoad: 'LOW' }), 'DELIVERY')?.label).toBe('Kitchen Fast · ~30 mins');
  });
});

describe('delivery handoff', () => {
  test('rider card + PIN only for DELIVERY orders that are OUT_FOR_DELIVERY', () => {
    expect(showDeliveryHandoff({ fulfillmentType: 'DELIVERY', status: 'OUT_FOR_DELIVERY' })).toBe(true);
    expect(showDeliveryHandoff({ fulfillmentType: 'DELIVERY', status: 'READY' })).toBe(false);
    expect(showDeliveryHandoff({ fulfillmentType: 'SELF_PICKUP', status: 'OUT_FOR_DELIVERY' })).toBe(false);
    expect(showDeliveryHandoff({ fulfillmentType: 'DELIVERY', status: 'COMPLETED' })).toBe(false);
  });

  test('rider name defaults, phone becomes a safe tel: URL, PIN must be exactly 4 digits', () => {
    expect(riderName({ deliveryPartnerName: '  ' })).toBe('Sandos Delivery Partner');
    expect(riderName({ deliveryPartnerName: 'Karthik' })).toBe('Karthik');
    expect(riderTelUrl('98765 43210')).toBe('tel:+919876543210');
    expect(riderTelUrl('+91 98765-43210')).toBe('tel:+919876543210');
    expect(riderTelUrl('12345')).toBeNull();
    expect(riderTelUrl(null)).toBeNull();
    expect(pinDigits('4821')).toEqual(['4', '8', '2', '1']);
    expect(pinDigits('48210')).toBeNull();
    expect(pinDigits(null)).toBeNull();
  });

  test('merchant reply shows only on COMPLETED orders that have one', () => {
    const review = { id: 1, orderId: 9001, foodRating: 5, tags: [], createdAtIst: '2026-12-09T20:00:00', merchantReply: ' Thank you, Priya! ', repliedAtIst: null };
    expect(merchantReply(makeOrder({ status: 'COMPLETED', review }))).toBe('Thank you, Priya!');
    expect(merchantReply(makeOrder({ status: 'READY', review }))).toBeNull();
    expect(merchantReply(makeOrder({ status: 'COMPLETED', review: { ...review, merchantReply: null } }))).toBeNull();
  });
});

describe('push deep links & inbox grouping', () => {
  test('push payloads route to /tracker/[orderId] and reject junk ids', () => {
    expect(trackerHrefForPush({ orderId: 9001 })).toBe('/tracker/9001');
    expect(trackerHrefForPush({ orderId: '42' })).toBe('/tracker/42');
    expect(orderIdFromPush({ orderId: '42abc' })).toBeNull();
    expect(orderIdFromPush({ orderId: -3 })).toBeNull();
    expect(orderIdFromPush({ orderId: '../../me' })).toBeNull();
    expect(trackerHrefForPush({})).toBeNull();
    expect(trackerHrefForPush(null)).toBeNull();
  });

  test('inbox groups into Today / Earlier (IST) newest first, badge caps at 9+', () => {
    const now = new Date('2026-12-09T15:00:00Z'); // 20:30 IST
    const groups = groupNotifications(
      [
        makeNotification({ id: 1, createdAtIst: '2026-12-08T23:50:00+05:30' }),
        makeNotification({ id: 2, createdAtIst: '2026-12-09T09:00:00+05:30' }),
        makeNotification({ id: 3, createdAtIst: '2026-12-09T20:10:00+05:30' }),
        makeNotification({ id: 4, createdAtIst: '2026-12-08T19:00:00Z' }), // 00:30 IST on the 9th
      ],
      now,
    );
    expect(groups.map((g) => [g.title, g.items.map((n) => n.id)])).toEqual([
      ['Today', [3, 2, 4]],
      ['Earlier', [1]],
    ]);
    expect(istDateKey(now)).toBe('2026-12-09');
    expect([badgeLabel(0), badgeLabel(3), badgeLabel(12)]).toEqual([null, '3', '9+']);
  });
});

describe('rewards & upsell helpers', () => {
  test('ledger points are always signed; referral codes are normalised and validated', () => {
    expect([signedPoints(50), signedPoints(-20), signedPoints(0)]).toEqual(['+50', '-20', '0']);
    expect(validateReferralCode(' sandos ab12cd ')).toEqual({ ok: true, code: 'SANDOS-AB12CD' });
    expect(validateReferralCode('SANDOSAB12CD')).toEqual({ ok: true, code: 'SANDOS-AB12CD' });
    expect(validateReferralCode('FRIEND50')).toMatchObject({ ok: false });
    expect(validateReferralCode('')).toMatchObject({ ok: false, error: 'Enter a referral code' });
    expect(validateReferralCode('SANDOS-PR1234', 'SANDOS-PR1234')).toMatchObject({ ok: false });
  });

  test('upsell pills read cleanly and skip dishes already in the cart or not orderable', () => {
    expect(upsellLabel({ upsellTag: 'Unlocks Free Delivery' })).toBe('Unlocks Free Delivery');
    expect(upsellLabel({ upsellTag: '  ' })).toBe('Pairs Well');
    expect(unlocksFreeDelivery({ upsellTag: 'Unlocks Free Delivery' })).toBe(true);
    expect(unlocksFreeDelivery({ upsellTag: 'Bestseller' })).toBe(false);
    const u = (id: number): UpsellItem => ({ ...makeItem({ id }), upsellTag: 'Pairs Well', effectivePrice: 99 });
    expect(visibleUpsells([u(1), u(2), u(2), u(3), u(4)], new Set([1]), (id) => id !== 4).map((x) => x.id)).toEqual([2, 3]);
  });
});

describe('v3.1 routes degrade quietly on a v3.0 server', () => {
  test('404 from serviceability / upsells / notifications / rewards → null, not an error', async () => {
    await setTokens('acc', 'ref');
    installFetch(() => undefined); // every route 404s
    await expect(checkServiceability({ storeCode: 'ANN', pincode: '600040' })).resolves.toBeNull();
    await expect(fetchUpsells({ storeCode: 'ANN', fulfillmentType: 'DELIVERY', cartItemIds: [], currentSubtotal: 0 })).resolves.toBeNull();
    await expect(fetchNotifications()).resolves.toBeNull();
    await expect(fetchRewards()).resolves.toBeNull();
  });

  test('CATALOG_UPDATED / OFFERS_UPDATED (no branch in the frame) refresh the catalog and stores', async () => {
    const qc = new QueryClient();
    const spy = jest.spyOn(qc, 'invalidateQueries');
    applyLiveEvent(qc, { type: 'OFFERS_UPDATED', event: 'OFFERS_UPDATED', catalogVersion: 43 });
    expect(spy).toHaveBeenCalledWith({ queryKey: ['catalog'] });
    expect(spy).toHaveBeenCalledWith({ queryKey: queryKeys.stores });
    qc.clear();
  });
});

describe('push registration (Expo Go & emulator safe)', () => {
  beforeEach(() => {
    __setNotificationsModule(undefined);
    consts.executionEnvironment = 'standalone';
    setExtra({ eas: { projectId: PROJECT } });
    N.getPermissionsAsync.mockResolvedValue({ granted: false, status: 'undetermined', canAskAgain: true });
    N.requestPermissionsAsync.mockClear();
    N.getExpoPushTokenAsync.mockClear();
  });

  test('inside Expo Go the module is never loaded and nothing is requested', async () => {
    consts.executionEnvironment = 'storeClient';
    await expect(obtainPushToken({ prompt: true })).resolves.toBeNull();
    expect(N.requestPermissionsAsync).not.toHaveBeenCalled();
    expect(subscribeToNotifications({ onForeground: jest.fn(), onOpen: jest.fn() })).toEqual(expect.any(Function));
  });

  test('asks once after sign-in, PATCHes /me {pushToken, pushPayloadVersion: 2} once, and clears it on sign-out', async () => {
    N.requestPermissionsAsync.mockResolvedValue({ granted: true, status: 'granted', canAskAgain: true });
    const patch = jest.fn(async () => ({}));
    await expect(syncPushToken({ prompt: true, baseUrl: BASE, patch })).resolves.toBe(true);
    expect(N.requestPermissionsAsync).toHaveBeenCalledTimes(1);
    expect(N.getExpoPushTokenAsync).toHaveBeenCalledWith({ projectId: PROJECT });
    // v4.0 opt-in: v2 push data (progress, stage, ETA, delivery PIN while out for delivery).
    expect(patch).toHaveBeenCalledWith({ pushToken: 'ExponentPushToken[test-device]', pushPayloadVersion: 2 });

    // Same token next launch → no second PATCH; permission is never re-asked.
    N.getPermissionsAsync.mockResolvedValue({ granted: true, status: 'granted', canAskAgain: true });
    await syncPushToken({ prompt: true, baseUrl: BASE, patch });
    expect(patch).toHaveBeenCalledTimes(1);
    expect(N.requestPermissionsAsync).toHaveBeenCalledTimes(1);

    // A build synced before v4 (token stored without the version) registers once more with v2.
    await AsyncStorage.setItem(`${StorageKeys.pushSyncedPrefix}${BASE}`, 'ExponentPushToken[test-device]');
    await syncPushToken({ prompt: true, baseUrl: BASE, patch });
    expect(patch).toHaveBeenCalledTimes(2);
    expect(patch).toHaveBeenLastCalledWith({ pushToken: 'ExponentPushToken[test-device]', pushPayloadVersion: 2 });

    await releasePushToken({ baseUrl: BASE, patch, timeoutMs: 50 });
    expect(patch).toHaveBeenLastCalledWith({ pushToken: '' });
  });

  test('no EAS project id (dev build / emulator) → no remote token, still no crash', async () => {
    setExtra({});
    N.getPermissionsAsync.mockResolvedValue({ granted: true, status: 'granted', canAskAgain: true });
    await expect(obtainPushToken({ prompt: false })).resolves.toBeNull();
    expect(N.getExpoPushTokenAsync).not.toHaveBeenCalled();
  });

  test('a tapped notification (also the cold-start one) opens its order exactly once', async () => {
    const response = { notification: { request: { identifier: 'n-1', content: { title: 'Out for delivery', body: '', data: { orderId: '55' } } } } };
    N.getLastNotificationResponseAsync.mockResolvedValueOnce(response);
    const onOpen = jest.fn();
    const stop = subscribeToNotifications({ onForeground: jest.fn(), onOpen });
    await new Promise((r) => setTimeout(r, 0));
    N.__listeners.response.forEach((fn) => fn(response)); // same notification delivered again
    expect(onOpen).toHaveBeenCalledTimes(1);
    expect(trackerHrefForPush(onOpen.mock.calls[0][0].data)).toBe('/tracker/55');
    stop();
    expect(N.__listeners.response).toHaveLength(0);
  });
});
