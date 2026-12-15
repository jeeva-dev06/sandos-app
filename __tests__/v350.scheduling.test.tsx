/**
 * v3.5.0 kitchen scheduling (sandos-backend f98ceab) and the force-update gate: the iOS scheduling module
 * mirrors Android's SchedulingDomain.kt, and the update button never fails silently.
 */
import { Linking } from 'react-native';
import { act, fireEvent, screen } from '@testing-library/react-native';
import { AppGate, openStoreLink } from '@/components/AppGate';
import {
  MAX_SCHEDULE_DAYS,
  PREORDER_PREFIX,
  isPreorderToken,
  isUpcoming,
  orderTypeBadgeKey,
  orderTypeOf,
  prepStartLabel,
  scheduledSlotLabel,
  showsLiveEta,
  slotInWindow,
  slotLabel,
  statusKey,
} from '@/domain/scheduling';
import { statusHeadline } from '@/domain/tracker';
import { etaPill } from '@/domain/liveTracker';
import { formatToken } from '@/lib/format';
import { en, ta } from '@/i18n/strings';
import { CATERING_MAX_DISHES, cateringDateIn, cateringDateOk, cateringProblem } from '@/screens/CateringScreen';
import { usePrefs } from '@/store/prefs';
import { Text } from 'react-native';
import { makeOrder } from './helpers/fixtures';
import { renderWithProviders, testQueryClient } from './helpers/render';

// 15 Dec 2026, 10:00 IST.
const NOW = new Date('2026-12-15T04:30:00Z');

/* ── Order type, kitchen queue and #P- tokens ─────────────────────────────── */

describe('scheduling: order type and kitchen queue', () => {
  test('orderType parses the three backend values and falls back to STANDARD', () => {
    expect(orderTypeOf({ orderType: 'SCHEDULED' })).toBe('SCHEDULED');
    expect(orderTypeOf({ orderType: 'bulk' as never })).toBe('BULK');
    expect(orderTypeOf({ orderType: 'STANDARD' })).toBe('STANDARD');
    expect(orderTypeOf({})).toBe('STANDARD');
    expect(orderTypeOf({ orderType: 'SOMETHING_NEW' as never })).toBe('STANDARD');
    expect(orderTypeBadgeKey({ orderType: 'SCHEDULED' })).toBe('order.type.SCHEDULED');
    expect(orderTypeBadgeKey({ orderType: 'BULK' })).toBe('order.type.BULK');
    expect(orderTypeBadgeKey({ orderType: 'STANDARD' })).toBeNull();
  });

  test('UPCOMING only while the kitchen has not taken it (NEW); then the real status', () => {
    const upcoming = makeOrder({ orderType: 'SCHEDULED', kitchenQueue: 'UPCOMING', status: 'NEW' });
    expect(isUpcoming(upcoming)).toBe(true);
    expect(isUpcoming({ ...upcoming, kitchenQueue: 'upcoming' as never })).toBe(true);
    expect(isUpcoming({ ...upcoming, status: 'PREPARING' })).toBe(false);
    expect(isUpcoming({ ...upcoming, kitchenQueue: 'ACTIVE' })).toBe(false);
    expect(isUpcoming(makeOrder({ status: 'NEW' }))).toBe(false);
    expect(statusKey(upcoming)).toBe('tracker.status.UPCOMING');
    expect(statusKey({ ...upcoming, kitchenQueue: 'ACTIVE' })).toBe('tracker.status.NEW');
    expect(statusHeadline(upcoming)).toBe('Scheduled');
    expect(statusHeadline({ ...upcoming, kitchenQueue: 'ACTIVE' })).not.toBe('Scheduled');
    expect(showsLiveEta(upcoming)).toBe(false);
    expect(showsLiveEta({ ...upcoming, kitchenQueue: 'ACTIVE' })).toBe(true);
    expect(en['tracker.status.UPCOMING']).toBe('Scheduled');
    expect(ta['tracker.status.UPCOMING']).toBe('திட்டமிடப்பட்டது');
  });

  test('#P- pre-order tokens are recognised and keep their prefix', () => {
    expect(PREORDER_PREFIX).toBe('#P-');
    expect(isPreorderToken('#P-0001')).toBe(true);
    expect(isPreorderToken('P-0042')).toBe(true);
    expect(isPreorderToken(' #p-7 ')).toBe(true);
    expect(isPreorderToken('#S-001')).toBe(false);
    expect(formatToken('#P-0001')).toBe('#P-0001');
    expect(formatToken('P-0001')).toBe('#P-0001');
  });

  test('slot labels: time today, weekday + date on any other IST day', () => {
    expect(slotLabel(new Date('2026-12-15T07:00:00Z'), NOW)).toBe('12:30 PM');
    expect(slotLabel(new Date('2026-12-16T07:00:00Z'), NOW)).toBe('Wed 16 Dec, 12:30 PM');
    // 11:30 PM IST on the 15th is still "today"; 00:30 IST on the 16th is not (UTC dates differ).
    expect(slotLabel(new Date('2026-12-15T18:00:00Z'), NOW)).toBe('11:30 PM');
    expect(slotLabel(new Date('2026-12-15T19:00:00Z'), NOW)).toBe('Wed 16 Dec, 12:30 AM');
  });

  test('prepStartAt (UTC offset from the server) is shown in IST, only while upcoming', () => {
    const order = makeOrder({
      orderType: 'SCHEDULED',
      kitchenQueue: 'UPCOMING',
      status: 'NEW',
      scheduledFor: '2026-12-16T12:30:00+05:30',
      prepStartAt: '2026-12-16T06:15:00+00:00',
    });
    expect(scheduledSlotLabel(order, NOW)).toBe('Wed 16 Dec, 12:30 PM');
    expect(prepStartLabel(order, NOW)).toBe('Wed 16 Dec, 11:45 AM');
    expect(prepStartLabel({ ...order, kitchenQueue: 'ACTIVE' }, NOW)).toBeNull();
    expect(prepStartLabel({ ...order, prepStartAt: null }, NOW)).toBeNull();
    expect(scheduledSlotLabel({ ...order, scheduledFor: null }, NOW)).toBeNull();
    // Bulk: 120 min lead.
    const bulk = { ...order, orderType: 'BULK' as const, scheduledFor: '2026-12-20T12:30:00+05:30', prepStartAt: '2026-12-20T05:00:00+00:00' };
    expect(prepStartLabel(bulk, NOW)).toBe('Sun 20 Dec, 10:30 AM');
  });

  test('the map pill says Scheduled instead of Kitchen prepping for an upcoming order', () => {
    expect(etaPill('KITCHEN_PREPPING', null, 12, 'Wed 16 Dec, 12:30 PM')).toEqual({
      key: 'map.scheduled',
      vars: { time: 'Wed 16 Dec, 12:30 PM' },
      live: false,
    });
    expect(etaPill('KITCHEN_PREPPING', null, 12).key).toBe('map.kitchenPrepping');
  });
});

/* ── IST bounds ───────────────────────────────────────────────────────────── */

describe('scheduling: IST bounds', () => {
  test('a pre-order slot must be in the future and within the backend’s 7 days', () => {
    expect(MAX_SCHEDULE_DAYS).toBe(7);
    expect(slotInWindow(null, NOW)).toBe(true);
    expect(slotInWindow('2026-12-15T12:30:00+05:30', NOW)).toBe(true);
    // Naive timestamps are IST (the backend reads them in store time too).
    expect(slotInWindow('2026-12-15T12:30:00', NOW)).toBe(true);
    expect(slotInWindow('2026-12-15T09:59:00+05:30', NOW)).toBe(false);
    expect(slotInWindow('2026-12-15T10:00:00+05:30', NOW)).toBe(false);
    expect(slotInWindow('2026-12-22T10:00:00+05:30', NOW)).toBe(true);
    expect(slotInWindow('2026-12-22T10:01:00+05:30', NOW)).toBe(false);
    expect(slotInWindow('not a time', NOW)).toBe(false);
  });

  test('catering dates run from tomorrow to 90 days ahead in IST, even late at night UTC', () => {
    // 23:30 UTC on the 14th is already 05:00 IST on the 15th: "tomorrow" is the 16th.
    const lateUtc = new Date('2026-12-14T23:30:00Z');
    expect(cateringDateIn(1, lateUtc)).toBe('2026-12-16');
    expect(cateringDateOk('2026-12-15', lateUtc)).toBe(false);
    expect(cateringDateOk('2026-12-16', lateUtc)).toBe(true);
    expect(cateringDateOk(cateringDateIn(90, lateUtc), lateUtc)).toBe(true);
    expect(cateringDateOk(cateringDateIn(91, lateUtc), lateUtc)).toBe(false);
    expect(cateringDateOk('16-12-2026', lateUtc)).toBe(false);
  });

  test('catering limits match CateringRequestIn', () => {
    expect(cateringProblem(9, 1)).toBe('catering.minHeadcount');
    expect(cateringProblem(1001, 1)).toBe('catering.maxHeadcount');
    expect(cateringProblem(25, 0)).toBe('catering.pickDish');
    expect(cateringProblem(25, CATERING_MAX_DISHES + 1)).toBe('catering.maxDishes');
    expect(cateringProblem(10, 1)).toBeNull();
    expect(cateringProblem(1000, CATERING_MAX_DISHES)).toBeNull();
  });

  test('every new string has both languages with matching placeholders', () => {
    const keys = [
      'checkout.slotPassed',
      'checkout.placeCta',
      'checkout.blocked.minimum',
      'preorder.setFor',
      'preorder.chip',
      'gate.updateFailed',
      'gate.updateCta',
      'gate.updateTitle',
      'tracker.callFailed',
      'tracker.upcomingHint',
      'map.scheduled',
    ] as const;
    const vars = (s: string) => (s.match(/\{\w+\}/g) ?? []).sort();
    for (const k of keys) {
      expect(en[k]).toBeTruthy();
      expect(ta[k]).toBeTruthy();
      expect(vars(ta[k]!)).toEqual(vars(en[k]));
    }
  });
});

/* ── Force update: never a silent dead button ─────────────────────────────── */

jest.mock('@/hooks/useAppConfig', () => ({ useAppConfig: jest.fn() }));
const useAppConfig = jest.requireMock('@/hooks/useAppConfig').useAppConfig as jest.Mock;

/** Presses and lets the async handler (openURL, then setState) settle inside act. */
async function pressAndSettle(testID: string) {
  await act(async () => {
    await fireEvent.press(screen.getAllByTestId(testID)[0]!);
    await new Promise((r) => setTimeout(r, 0));
  });
}

describe('force-update gate', () => {
  const gate = (over: Record<string, unknown>) =>
    useAppConfig.mockReturnValue({ data: { forceUpdate: true, maintenanceMode: false, ...over }, refetch: jest.fn(), isError: false });

  afterEach(async () => {
    jest.restoreAllMocks();
    await act(async () => usePrefs.setState({ locale: 'en' }));
  });

  test('openStoreLink reports missing and failed links instead of swallowing them', async () => {
    const open = jest.spyOn(Linking, 'openURL');
    open.mockResolvedValueOnce(undefined);
    await expect(openStoreLink('https://apps.apple.com/app/sandos')).resolves.toBe('opened');
    open.mockRejectedValueOnce(new Error('no handler'));
    await expect(openStoreLink('itms-apps://apps.apple.com/app/sandos')).resolves.toBe('failed');
    await expect(openStoreLink('')).resolves.toBe('missing');
    await expect(openStoreLink(null)).resolves.toBe('missing');
    expect(open).toHaveBeenCalledTimes(2);
  });

  test('a store link the phone cannot open shows a clear message (English)', async () => {
    gate({ storeLink: 'itms-apps://apps.apple.com/app/sandos' });
    jest.spyOn(Linking, 'openURL').mockRejectedValueOnce(new Error('no handler'));
    await renderWithProviders(<AppGate><Text>app</Text></AppGate>, testQueryClient());
    expect(screen.queryByText('app')).toBeNull();
    expect(screen.getByText('Update required')).toBeTruthy();
    expect(screen.queryByTestId('gate-update-failed')).toBeNull();
    await pressAndSettle('gate-update');
    expect(screen.getByTestId('gate-update-failed')).toHaveTextContent(/Couldn't open the App Store/);
  });

  test('no store link at all is reported too, in Tamil', async () => {
    usePrefs.setState({ locale: 'ta' });
    gate({ storeLink: null });
    const open = jest.spyOn(Linking, 'openURL');
    await renderWithProviders(<AppGate><Text>app</Text></AppGate>, testQueryClient());
    expect(screen.getByText(ta['gate.updateTitle']!)).toBeTruthy();
    await pressAndSettle('gate-update');
    expect(open).not.toHaveBeenCalled();
    expect(screen.getByTestId('gate-update-failed')).toHaveTextContent(/App Store-ஐ திறக்க முடியவில்லை/);
  });

  test('a store link that opens leaves no error; maintenance is localised and Check again refetches', async () => {
    gate({ storeLink: 'https://apps.apple.com/app/sandos' });
    jest.spyOn(Linking, 'openURL').mockResolvedValueOnce(undefined);
    await renderWithProviders(<AppGate><Text>app</Text></AppGate>, testQueryClient());
    await pressAndSettle('gate-update');
    expect(screen.queryByTestId('gate-update-failed')).toBeNull();

    const refetch = jest.fn();
    useAppConfig.mockReturnValue({ data: { forceUpdate: false, maintenanceMode: true }, refetch, isError: false });
    await act(async () => usePrefs.setState({ locale: 'ta' }));
    await act(async () => {
      await renderWithProviders(<AppGate><Text>app</Text></AppGate>, testQueryClient());
    });
    expect(screen.getAllByText(ta['gate.maintenanceTitle']!).length).toBeGreaterThan(0);
    await fireEvent.press(screen.getAllByTestId('gate-check-again')[0]!);
    expect(refetch).toHaveBeenCalled();
  });

  test('no config yet: the app boots straight through', async () => {
    useAppConfig.mockReturnValue({ data: undefined, refetch: jest.fn(), isError: false });
    await renderWithProviders(<AppGate><Text>app</Text></AppGate>, testQueryClient());
    expect(screen.getByText('app')).toBeTruthy();
  });
});
