/**
 * v3.4.0 live tracker (same maths and copy as Android's V34LiveTrackerTest): bearing interpolation, road
 * slicing with the shrinking ETA pill, rider visibility before / after dispatch, live fixes over the socket and
 * polling, and the hero map itself (glide, follow / recenter, expand, simulated preview).
 */
import { act, fireEvent, screen } from '@testing-library/react-native';
import { queryKeys } from '@/api/queryClient';
import type { CustomerOrder } from '@/api/types';
import { V33Endpoints } from '@/api/v33';
import { TrackerMap } from '@/components/maps/TrackerMap';
import {
  ARRIVING_SOON_METRES,
  AT_DOOR_METRES,
  CameraFollow,
  RIDER_GLIDE_MS,
  RIDER_POLL_MS,
  arrivalStage,
  bearingBetween,
  cameraTargets,
  easeInOut,
  etaMinutes,
  etaPill,
  glideFrame,
  glidePath,
  kmLabel,
  lerpBearing,
  lineLengthMetres,
  normalizeBearing,
  projectOntoRoute,
  radarRing,
  riderFixOf,
  roadBearingAt,
  shortestArcDelta,
  simulatedRiderPoint,
  splitRoute,
  withRiderFix,
} from '@/domain/liveTracker';
import { metresBetween, riderMapPhase, type MapPoint } from '@/domain/maps';
import { orderPollInterval } from '@/hooks/useAccount';
import { applyLiveEvent } from '@/hooks/useLiveOrders';
import { en, ta } from '@/i18n/strings';
import { en34, ta34 } from '@/i18n/stringsV34';
import { ServerUrlPanel } from '@/screens/ProfileScreen';
import { useRiderFixes, useRiderPreview } from '@/store/live';
import { makeOrder } from './helpers/fixtures';
import { installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

// Kitchen → ~2.2 km north → ~2.2 km east (the drop): the same road as the Android test.
const kitchen = { lat: 12.9, lng: 80.2 };
const corner = { lat: 12.92, lng: 80.2 };
const drop = { lat: 12.92, lng: 80.22 };
const road = [kitchen, corner, drop];

/* ── Bearing ──────────────────────────────────────────────────────────────── */

describe('bearing', () => {
  test('normalised and pointing the right way', () => {
    expect(normalizeBearing(-10)).toBe(350);
    expect(normalizeBearing(370)).toBe(10);
    expect(bearingBetween(kitchen, corner)).toBeCloseTo(0, 1);
    expect(bearingBetween(corner, drop)).toBeCloseTo(90, 0);
    expect(bearingBetween(corner, kitchen)).toBeCloseTo(180, 1);
  });

  test('turns the short way across north (350° → 10°)', () => {
    expect(shortestArcDelta(350, 10)).toBe(20);
    expect(shortestArcDelta(10, 350)).toBe(-20);
    expect(lerpBearing(350, 10, 0.5)).toBeCloseTo(0, 9);
    expect(lerpBearing(350, 10, 0.25)).toBeCloseTo(355, 9);
    expect(lerpBearing(355, 5, 0.5)).toBeCloseTo(0, 9);
    expect(lerpBearing(355, 15, 0.5)).toBeCloseTo(5, 9);
    expect(lerpBearing(350, 10, 1)).toBeCloseTo(10, 9);
    expect(shortestArcDelta(0, 180)).toBe(180);
    for (let i = 0; i <= 10; i++) {
      const b = lerpBearing(350, 10, i / 10);
      expect(b >= 350 || b <= 10 + 1e-9).toBe(true);
    }
  });
});

/* ── Road slicing & ETA pill ──────────────────────────────────────────────── */

describe('road slicing', () => {
  test('a fix near the road snaps onto it', () => {
    const p = projectOntoRoute(road, { lat: 12.91, lng: 80.2001 })!;
    expect(p.index).toBe(0);
    expect(p.fraction).toBeCloseTo(0.5, 2);
    expect(p.onRoad).toBe(true);
    expect(projectOntoRoute(road, { lat: 12.91, lng: 80.21 })!.onRoad).toBe(false);
  });

  test('covered trail + shrinking remainder meet at the rider', () => {
    const total = lineLengthMetres(road);
    const start = splitRoute(road, { lat: 12.905, lng: 80.2 });
    const later = splitRoute(road, { lat: 12.92, lng: 80.21 });
    expect(start.covered[0]).toEqual(kitchen);
    expect(start.remaining[start.remaining.length - 1]).toEqual(drop);
    expect(start.covered[start.covered.length - 1]).toEqual(start.remaining[0]);
    expect(lineLengthMetres(start.covered) + start.remainingMetres).toBeCloseTo(total, -1);
    expect(later.remainingMetres).toBeLessThan(start.remainingMetres);
    expect(later.covered).toContainEqual(corner);
    expect(later.remaining).not.toContainEqual(corner);
  });

  test('an off-route rider still counts the hop back to the road', () => {
    const off = { lat: 12.91, lng: 80.205 };
    const split = splitRoute(road, off);
    expect(split.remaining[0]).toEqual(off);
    expect(split.remainingMetres).toBeGreaterThan(metresBetween({ lat: 12.91, lng: 80.2 }, corner) + metresBetween(corner, drop));
  });

  test('ETA pill: "Arriving in X mins · Y.Z km" → "Arriving soon" (<300 m) → "Rider at your door" (<60 m)', () => {
    const en1 = etaPill('LIVE_GPS', 2_450, null);
    expect(en1).toEqual({ key: 'live.arrivingIn', vars: { n: 8, km: '2.5' }, live: true });
    expect(etaPill('LIVE_GPS', 2_450, 6).vars).toEqual({ n: 6, km: '2.5' });
    expect(etaPill('LIVE_GPS', ARRIVING_SOON_METRES - 1, 4).key).toBe('live.arrivingSoon');
    expect(etaPill('ROUTE_ACTIVE', AT_DOOR_METRES - 1, 1).key).toBe('live.atDoor');
    expect(arrivalStage(300)).toBe('EN_ROUTE');
    expect(arrivalStage(60)).toBe('ARRIVING_SOON');
    expect(arrivalStage(59.9)).toBe('AT_DOOR');
    expect(etaMinutes(10, null)).toBe(1);
    expect(kmLabel(299)).toBe('0.3');
    expect(kmLabel(11_998)).toBe('12.0');
    const stages = [
      { lat: 12.905, lng: 80.2 },
      { lat: 12.92, lng: 80.218 },
      { lat: 12.92, lng: 80.2197 },
    ].map((r) => etaPill('LIVE_GPS', splitRoute(road, r).remainingMetres, null).key);
    expect(stages).toEqual(['live.arrivingIn', 'live.arrivingSoon', 'live.atDoor']);
  });

  test('before dispatch the pill says what the kitchen is doing', () => {
    expect(etaPill('KITCHEN_PREPPING', null, 12)).toEqual({ key: 'map.kitchenPrepping', live: false });
    expect(etaPill('AWAITING_RIDER', 900, 5).key).toBe('map.awaitingRider');
  });
});

/* ── Glide ────────────────────────────────────────────────────────────────── */

describe('glide', () => {
  test('around corners along the road, never straight through them', () => {
    const from = { lat: 12.915, lng: 80.2 };
    const to = { lat: 12.92, lng: 80.205 };
    const path = glidePath(road, from, to);
    expect(path).toEqual([from, corner, to]);
    expect(metresBetween(glideFrame(path, 0.5)!.point, corner)).toBeLessThan(15);
    expect(metresBetween(glideFrame([from, to], 0.5)!.point, corner)).toBeGreaterThan(300);
    expect(glideFrame(path, 0.25)!.bearing).toBeCloseTo(0, 0);
    expect(glideFrame(path, 0.75)!.bearing).toBeCloseTo(90, 0);
    expect(glideFrame(path, 1)!.point).toEqual(to);
    expect(RIDER_GLIDE_MS).toBeGreaterThanOrEqual(1_500);
    expect(RIDER_GLIDE_MS).toBeLessThanOrEqual(2_000);
  });

  test('backward or off-route fixes glide straight', () => {
    expect(glidePath(road, { lat: 12.92, lng: 80.21 }, { lat: 12.91, lng: 80.2 })).toHaveLength(2);
    expect(glidePath(road, { lat: 12.91, lng: 80.21 }, { lat: 12.915, lng: 80.21 })).toHaveLength(2);
    expect(easeInOut(0)).toBe(0);
    expect(easeInOut(1)).toBe(1);
    expect(easeInOut(0.5)).toBe(0.5);
    expect(roadBearingAt(road, { lat: 12.92, lng: 80.21 })).toBeCloseTo(90, 0);
  });
});

/* ── Rider visibility & live fixes ────────────────────────────────────────── */

describe('rider visibility and live fixes', () => {
  const fix = { lat: 12.91, lng: 80.2, updatedAtIst: null };

  test('hidden before dispatch even with a fix; shown once OUT_FOR_DELIVERY', () => {
    for (const status of ['NEW', 'PREPARING', 'READY']) {
      const phase = riderMapPhase({ status, riderLocation: fix, deliveryPartnerName: 'Karthik' } as never);
      expect(['KITCHEN_PREPPING', 'AWAITING_RIDER']).toContain(phase);
    }
    expect(riderMapPhase({ status: 'OUT_FOR_DELIVERY', riderLocation: fix, deliveryPartnerName: null } as never)).toBe('LIVE_GPS');
    expect(riderMapPhase({ status: 'OUT_FOR_DELIVERY', riderLocation: null, deliveryPartnerName: null } as never)).toBe('ROUTE_ACTIVE');
  });

  test('a fix moves only an order that is out for delivery; (0, 0) is no fix', () => {
    const f = riderFixOf({ lat: 12.91, lng: 80.2, at: 'x' })!;
    expect(withRiderFix(makeOrder({ status: 'OUT_FOR_DELIVERY', etaMins: 9 }), f, 4)).toEqual(
      expect.objectContaining({ riderLocation: { lat: 12.91, lng: 80.2, updatedAtIst: 'x' }, etaMins: 4 }),
    );
    expect(withRiderFix(makeOrder({ status: 'PREPARING' }), f, 4).riderLocation ?? null).toBeNull();
    expect(riderFixOf({ lat: 0, lng: 0 })).toBeNull();
  });

  test('a bare RIDER_LOCATION frame updates the cached order at once', () => {
    const qc = testQueryClient();
    qc.setQueryData(queryKeys.order(7), makeOrder({ id: 7, status: 'OUT_FOR_DELIVERY', etaMins: 9 }));
    applyLiveEvent(qc, { type: 'RIDER_LOCATION', event: 'RIDER_LOCATION', orderId: 7, lat: 12.915, lng: 80.2, at: '2026-12-14T12:00:00+00:00', etaMins: 3 });
    const o = qc.getQueryData<CustomerOrder>(queryKeys.order(7))!;
    expect(o.riderLocation).toEqual({ lat: 12.915, lng: 80.2, updatedAtIst: '2026-12-14T12:00:00+00:00' });
    expect(o.etaMins).toBe(3);
    expect(useRiderFixes.getState().byOrder[7]).toEqual(expect.objectContaining({ lat: 12.915, etaMins: 3 }));
    applyLiveEvent(qc, { type: 'RIDER_LOCATION', event: 'RIDER_LOCATION', orderId: 7, lat: 0, lng: 0, at: 'y' });
    expect(qc.getQueryData<CustomerOrder>(queryKeys.order(7))!.riderLocation!.lat).toBe(12.915);
  });

  test('polls every ~3 s while out for delivery, as the socket fallback', () => {
    expect(RIDER_POLL_MS).toBe(3_000);
    expect(orderPollInterval({ status: 'OUT_FOR_DELIVERY' }, true)).toBe(3_000);
    expect(orderPollInterval({ status: 'PREPARING' }, true)).toBe(false);
    expect(orderPollInterval({ status: 'PREPARING' }, false)).toBe(20_000);
    expect(orderPollInterval({ status: 'COMPLETED' }, false)).toBe(false);
  });

  test('camera follows until a gesture, then waits for Recenter; preview rides the road', () => {
    const follow = new CameraFollow();
    expect(follow.following).toBe(true);
    follow.onUserGesture();
    expect(follow.following).toBe(false);
    follow.onRecenter();
    expect(follow.following).toBe(true);
    const rider = { lat: 12.915, lng: 80.2 };
    expect(cameraTargets(kitchen, drop, road, rider)).toEqual([rider, drop]);
    const a = simulatedRiderPoint(road, 0)!;
    const b = simulatedRiderPoint(road, 30_000)!;
    expect(projectOntoRoute(road, b)!.alongMetres).toBeGreaterThan(projectOntoRoute(road, a)!.alongMetres);
    expect(simulatedRiderPoint([], 0)).toBeNull();
    expect(radarRing(0, 100).radius).toBe(0);
    expect(radarRing(1, 100).alpha).toBe(0);
    expect(useRiderPreview.getState().simulate).toBe(false);
  });

  test('every live-tracker string has English and Tamil with the same placeholders', () => {
    for (const k of Object.keys(en34) as (keyof typeof en34)[]) {
      expect(en[k]).toBe(en34[k]);
      expect(ta[k]).toBe(ta34[k]);
      const vars = (s: string) => (s.match(/\{\w+\}/g) ?? []).sort();
      expect(vars(ta34[k])).toEqual(vars(en34[k]));
    }
  });
});

/* ── Hero map ─────────────────────────────────────────────────────────────── */

const deliveryOrder = (status: string, riderLocation: MapPoint | null = null, id = 601) =>
  makeOrder({
    id,
    status: status as never,
    fulfillmentType: 'DELIVERY',
    etaMins: null,
    riderLocation: riderLocation ? { ...riderLocation, updatedAtIst: null } : null,
    deliveryAddress: {
      label: 'HOME',
      recipientName: 'Asha',
      recipientPhone: '9876543210',
      addressLine1: '12 Lake View Rd',
      city: 'Chennai',
      pincode: '600097',
      lat: 12.955,
      lng: 80.245,
    } as never,
  });

describe('hero live map', () => {
  beforeEach(() => {
    useRiderFixes.getState().clear();
    useRiderPreview.setState({ simulate: false });
    installFetch(() => undefined); // no road route: the straight kitchen → drop line
  });

  test('before dispatch: dashed planned road, no rider, no LIVE badge', async () => {
    await renderWithProviders(<TrackerMap order={deliveryOrder('PREPARING', { lat: 12.95, lng: 80.24 })} />, seedBrowse(testQueryClient()));
    expect(screen.getByTestId('tracker-route')).toBeTruthy();
    expect(screen.queryByTestId('pin-rider')).toBeNull();
    expect(screen.queryByTestId('live-badge')).toBeNull();
    expect(screen.getByTestId('live-eta-text')).toHaveTextContent(/Kitchen/i);
  });

  test('out for delivery: LIVE pill with minutes and km, road split at the rider, flat scooter', async () => {
    await renderWithProviders(<TrackerMap order={deliveryOrder('OUT_FOR_DELIVERY', { lat: 12.945, lng: 80.24 })} />, seedBrowse(testQueryClient()));
    expect(screen.getByTestId('live-badge')).toHaveTextContent('LIVE');
    expect(screen.getByTestId('live-eta-text')).toHaveTextContent(/^Arriving in \d+ mins · \d+\.\d km$/);
    expect(screen.getByTestId('route-covered')).toBeTruthy();
    expect(screen.getByTestId('route-remaining').props.strokeColor).toBe('#FF5722');
    const riderPin = screen.getByTestId('pin-rider');
    expect(riderPin.props.flat).toBe(true);
    expect(typeof riderPin.props.rotation).toBe('number');
    expect(screen.queryByTestId('tracker-route')).toBeNull();
  });

  test('a new fix glides the same marker over ~1.8 s instead of teleporting', async () => {
    jest.useFakeTimers();
    try {
      const client = seedBrowse(testQueryClient());
      const { rerender } = await renderWithProviders(<TrackerMap order={deliveryOrder('OUT_FOR_DELIVERY', { lat: 12.945, lng: 80.24 })} />, client);
      const start = screen.getByTestId('pin-rider').props.coordinate;
      await rerender(<TrackerMap order={deliveryOrder('OUT_FOR_DELIVERY', { lat: 12.95, lng: 80.243 })} />);
      await act(async () => {
        jest.advanceTimersByTime(RIDER_GLIDE_MS / 2);
      });
      const mid = screen.getByTestId('pin-rider').props.coordinate;
      expect(mid.latitude).toBeGreaterThan(start.latitude);
      expect(mid.latitude).toBeLessThan(12.95);
      await act(async () => {
        jest.advanceTimersByTime(RIDER_GLIDE_MS);
      });
      expect(screen.getByTestId('pin-rider').props.coordinate).toEqual({ latitude: 12.95, longitude: 80.243 });
    } finally {
      jest.useRealTimers();
    }
  });

  test('dragging pauses auto-follow until Recenter; Expand toggles to Collapse', async () => {
    await renderWithProviders(<TrackerMap order={deliveryOrder('OUT_FOR_DELIVERY', { lat: 12.945, lng: 80.24 })} />, seedBrowse(testQueryClient()));
    expect(screen.queryByTestId('live-follow-paused')).toBeNull();
    await fireEvent(screen.getByTestId('tracker-mapview'), 'panDrag');
    expect(screen.getByTestId('live-follow-paused')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('map-recenter'));
    expect(screen.queryByTestId('live-follow-paused')).toBeNull();
    await fireEvent(screen.getByTestId('tracker-mapview'), 'regionChangeComplete', {}, { isGesture: true });
    expect(screen.getByTestId('live-follow-paused')).toBeTruthy();
    expect(screen.getByTestId('live-expand')).toHaveTextContent('Expand');
    await fireEvent.press(screen.getByTestId('live-expand'));
    expect(screen.getByTestId('live-expand')).toHaveTextContent('Collapse');
  });

  test('preview toggle lives in the hidden server panel and is off by default', async () => {
    await renderWithProviders(<ServerUrlPanel />);
    const toggle = screen.getByTestId('simulate-rider-toggle');
    expect(toggle.props.value).toBe(false);
    await fireEvent(toggle, 'valueChange', true);
    expect(useRiderPreview.getState().simulate).toBe(true);
    expect(screen.getByText('Preview simulated rider motion')).toBeTruthy();
  });

  test('with the preview on, a demo rider rides the road even before dispatch', async () => {
    useRiderPreview.setState({ simulate: true });
    jest.useFakeTimers();
    try {
      await renderWithProviders(<TrackerMap order={deliveryOrder('PREPARING', null, 602)} />, seedBrowse(testQueryClient()));
      await act(async () => {
        jest.advanceTimersByTime(RIDER_GLIDE_MS + 100);
      });
      expect(screen.getByTestId('live-simulated')).toBeTruthy();
      const first = screen.getByTestId('pin-rider').props.coordinate;
      // The next demo fix ~3 s later moves the rider on along the road, towards the drop.
      await act(async () => {
        jest.advanceTimersByTime(3_000);
      });
      await act(async () => {
        jest.advanceTimersByTime(RIDER_GLIDE_MS + 100);
      });
      const next = screen.getByTestId('pin-rider').props.coordinate;
      expect(next).not.toEqual(first);
      expect(next.latitude).toBeLessThan(first.latitude);
    } finally {
      jest.useRealTimers();
    }
  });
});
