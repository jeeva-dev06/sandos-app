/**
 * v3.4.0 live tracker: the maths behind the hero map, mirrored line for line from Android
 * (`android-native/…/domain/features/LiveTrackerDomain.kt`) so both apps move the rider identically.
 *
 * What the backend sends: a `RIDER_LOCATION` frame on `/ws/app` ({orderId, lat, lng, at} and, on the v4.4
 * rider route, `etaMins` and the order) the moment a rider phone reports a fix, and the same fix as
 * `order.riderLocation` {lat, lng, updatedAtIst} on GET /orders/{id}, which the tracker polls every ~3 s while
 * the order is OUT_FOR_DELIVERY. Neither carries a heading, so the scooter's bearing comes from the road
 * (or from the previous fix when the rider is off the road).
 */
import type { CustomerOrder } from '@/api/types';
import type { StringKey } from '@/i18n';
import { PHASE_LABEL_KEY, isRoutable, lerpPoint, metresBetween, type MapPoint, type RiderMapPhase } from './maps';

/* ── Live fixes ───────────────────────────────────────────────────────────── */

/** While an order is OUT_FOR_DELIVERY the tracker re-reads it this often, as the socket's fallback. */
export const RIDER_POLL_MS = 3_000;

export interface RiderFixFrame {
  orderId: number;
  lat: number;
  lng: number;
  at?: string | null;
  etaMins?: number | null;
}

/** The fix a RIDER_LOCATION frame carries, when it is a real one ((0, 0) is a phone without a fix). */
export function riderFixOf(frame: Pick<RiderFixFrame, 'lat' | 'lng' | 'at'>): { lat: number; lng: number; at: string | null } | null {
  const p = { lat: Number(frame.lat), lng: Number(frame.lng) };
  return isRoutable(p) ? { ...p, at: frame.at ?? null } : null;
}

/** The order with the rider moved to `fix` (and the server's fresh ETA); untouched unless OUT_FOR_DELIVERY. */
export function withRiderFix<T extends Pick<CustomerOrder, 'status' | 'riderLocation' | 'etaMins'>>(
  order: T,
  fix: { lat: number; lng: number; at?: string | null },
  etaMins?: number | null,
): T {
  if (String(order.status).trim().toUpperCase() !== 'OUT_FOR_DELIVERY') return order;
  return {
    ...order,
    riderLocation: { lat: fix.lat, lng: fix.lng, updatedAtIst: fix.at ?? null },
    etaMins: etaMins != null && etaMins >= 0 ? etaMins : order.etaMins,
  };
}

/* ── Bearing ──────────────────────────────────────────────────────────────── */

const rad = (d: number) => (d * Math.PI) / 180;
const deg = (r: number) => (r * 180) / Math.PI;

/** Any angle as 0 ≤ d < 360. */
export function normalizeBearing(degrees: number): number {
  const d = degrees % 360;
  return d < 0 ? d + 360 : d === 0 ? 0 : d;
}

/** Initial great-circle bearing from `from` to `to`, degrees clockwise from north. */
export function bearingBetween(from: MapPoint, to: MapPoint): number {
  const lat1 = rad(from.lat);
  const lat2 = rad(to.lat);
  const dLng = rad(to.lng - from.lng);
  const y = Math.sin(dLng) * Math.cos(lat2);
  const x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLng);
  return normalizeBearing(deg(Math.atan2(y, x)));
}

/** The signed turn from `from` to `to` the short way round: −180 < delta ≤ 180 (350° → 10° is +20°). */
export function shortestArcDelta(from: number, to: number): number {
  const d = ((normalizeBearing(to) - normalizeBearing(from) + 540) % 360) - 180;
  return d === -180 ? 180 : d;
}

/** Rotates `fraction` of the way from `from` to `to` along the shorter arc. */
export function lerpBearing(from: number, to: number, fraction: number): number {
  const f = Math.min(1, Math.max(0, fraction));
  return normalizeBearing(from + shortestArcDelta(from, to) * f);
}

/* ── Road projection & slicing ────────────────────────────────────────────── */

/** A fix this close to the road is drawn on it; further away the rider has left the route. */
export const SNAP_TO_ROAD_METRES = 40;

export interface RoadProjection {
  /** Segment `index` (line[index] → line[index + 1]) … */
  index: number;
  /** … at this fraction along it. */
  fraction: number;
  point: MapPoint;
  /** Metres from the start of the road (the kitchen) to `point`. */
  alongMetres: number;
  /** Metres from the raw fix to `point`. */
  offRouteMetres: number;
  onRoad: boolean;
}

const EARTH_METRES = 6_371_000;

/** Local flat-earth offset of `p` from `origin` in metres (x east, y north): exact enough within a city. */
function localXY(origin: MapPoint, p: MapPoint): [number, number] {
  const x = rad(p.lng - origin.lng) * Math.cos(rad((origin.lat + p.lat) / 2)) * EARTH_METRES;
  const y = rad(p.lat - origin.lat) * EARTH_METRES;
  return [x, y];
}

/** Total length of `line` in metres. */
export function lineLengthMetres(line: MapPoint[]): number {
  let total = 0;
  for (let i = 1; i < line.length; i++) total += metresBetween(line[i - 1]!, line[i]!);
  return total;
}

const projection = (index: number, fraction: number, point: MapPoint, alongMetres: number, offRouteMetres: number): RoadProjection => ({
  index,
  fraction,
  point,
  alongMetres,
  offRouteMetres,
  onRoad: offRouteMetres <= SNAP_TO_ROAD_METRES,
});

/** The closest point of `line` to `p`; null for an empty line. */
export function projectOntoRoute(line: MapPoint[], p: MapPoint): RoadProjection | null {
  if (line.length === 0) return null;
  if (line.length === 1) return projection(0, 0, line[0]!, 0, metresBetween(line[0]!, p));
  let best: RoadProjection | null = null;
  let along = 0;
  for (let i = 0; i < line.length - 1; i++) {
    const a = line[i]!;
    const b = line[i + 1]!;
    const seg = metresBetween(a, b);
    const [bx, by] = localXY(a, b);
    const [px, py] = localXY(a, p);
    const len2 = bx * bx + by * by;
    const f = len2 <= 0 ? 0 : Math.min(1, Math.max(0, (px * bx + py * by) / len2));
    const q = lerpPoint(a, b, f);
    const off = metresBetween(q, p);
    if (best === null || off < best.offRouteMetres - 1e-9) best = projection(i, f, q, along + seg * f, off);
    along += seg;
  }
  return best;
}

/** The road split at the rider: `covered` kitchen → rider (dimmed trail), `remaining` rider → drop (bright). */
export interface RouteSplit {
  covered: MapPoint[];
  remaining: MapPoint[];
  remainingMetres: number;
}

/**
 * Slices the road at the rider. On the road, the split is at the rider's projection so the bright line
 * shrinks as they ride; off the road, the remaining part is the straight hop to the nearest road point plus
 * the rest of the road.
 */
export function splitRoute(line: MapPoint[], rider: MapPoint): RouteSplit {
  if (line.length < 2) {
    const last = line[line.length - 1];
    return { covered: [], remaining: [rider, ...line], remainingMetres: last ? metresBetween(rider, last) : 0 };
  }
  const proj = projectOntoRoute(line, rider)!;
  const covered = [...line.slice(0, proj.index + 1), proj.point];
  const ahead = line.slice(proj.index + 1);
  const roadLeft = metresBetween(proj.point, line[proj.index + 1]!) + lineLengthMetres(ahead);
  return proj.onRoad
    ? { covered, remaining: [proj.point, ...ahead], remainingMetres: roadLeft }
    : { covered, remaining: [rider, proj.point, ...ahead], remainingMetres: proj.offRouteMetres + roadLeft };
}

/* ── Gliding between fixes ────────────────────────────────────────────────── */

/** One fix to the next takes this long on screen: the rider glides, never teleports. */
export const RIDER_GLIDE_MS = 1_800;

/** A jump this long is a GPS reset, not a ride: it is still animated, but straight. */
export const MAX_ROAD_GLIDE_METRES = 1_500;

/**
 * The path the marker follows from `from` to `to`: along the road when both fixes are on it and the rider
 * moved forward, else a straight line. The first point is always `from` and the last always `to`.
 */
export function glidePath(line: MapPoint[], from: MapPoint, to: MapPoint): MapPoint[] {
  const straight = [from, to];
  if (line.length < 2 || metresBetween(from, to) > MAX_ROAD_GLIDE_METRES) return straight;
  const a = projectOntoRoute(line, from);
  const b = projectOntoRoute(line, to);
  if (!a || !b || !a.onRoad || !b.onRoad || b.alongMetres <= a.alongMetres) return straight;
  const between = a.index === b.index ? [] : line.slice(a.index + 1, b.index + 1);
  return [from, ...between, to];
}

/** A position and heading `fraction` of the way along `path` (by distance). */
export interface GlideFrame {
  point: MapPoint;
  bearing: number | null;
}

export function glideFrame(path: MapPoint[], fraction: number): GlideFrame | null {
  if (path.length === 0) return null;
  if (path.length === 1) return { point: path[0]!, bearing: null };
  const legs = path.slice(1).map((p, i) => metresBetween(path[i]!, p));
  const total = legs.reduce((a, b) => a + b, 0);
  if (total <= 0) return { point: path[path.length - 1]!, bearing: null };
  let remaining = total * Math.min(1, Math.max(0, fraction));
  for (let i = 0; i < legs.length; i++) {
    const leg = legs[i]!;
    if (remaining <= leg || i === legs.length - 1) {
      const f = leg <= 0 ? 1 : Math.min(1, Math.max(0, remaining / leg));
      const bearing = leg < 0.5 ? null : bearingBetween(path[i]!, path[i + 1]!);
      return { point: lerpPoint(path[i]!, path[i + 1]!, f), bearing };
    }
    remaining -= leg;
  }
  return { point: path[path.length - 1]!, bearing: null };
}

/** The road's heading at `p`, for the first frame (and for a rider standing still on the road). */
export function roadBearingAt(line: MapPoint[], p: MapPoint): number | null {
  const proj = projectOntoRoute(line, p);
  if (!proj || !proj.onRoad || line.length < 2) return null;
  const i = Math.min(proj.index, line.length - 2);
  return bearingBetween(line[i]!, line[i + 1]!);
}

/** Ease-in-out for the glide (cubic), so each hop starts and lands softly. */
export function easeInOut(t: number): number {
  const x = Math.min(1, Math.max(0, t));
  return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
}

/* ── Live ETA pill ────────────────────────────────────────────────────────── */

/** Under this many metres to go: "Arriving soon". */
export const ARRIVING_SOON_METRES = 300;
/** Under this many metres to go: "Rider at your door". */
export const AT_DOOR_METRES = 60;
/** City scooter pace used when the server has not sent an ETA: 20 km/h. */
export const RIDER_METRES_PER_MIN = 20_000 / 60;

export type ArrivalStage = 'EN_ROUTE' | 'ARRIVING_SOON' | 'AT_DOOR';

export function arrivalStage(remainingMetres: number): ArrivalStage {
  if (remainingMetres < AT_DOOR_METRES) return 'AT_DOOR';
  if (remainingMetres < ARRIVING_SOON_METRES) return 'ARRIVING_SOON';
  return 'EN_ROUTE';
}

/** Minutes to the door: the server's live figure when it has one, else road metres at scooter pace (≥ 1). */
export function etaMinutes(remainingMetres: number, serverEtaMins?: number | null): number {
  if (serverEtaMins != null && serverEtaMins > 0) return serverEtaMins;
  return Math.max(1, Math.ceil(remainingMetres / RIDER_METRES_PER_MIN));
}

/** "1.2" km to one decimal. */
export function kmLabel(metres: number): string {
  const tenths = Math.round(Math.max(0, metres) / 100);
  return `${Math.floor(tenths / 10)}.${tenths % 10}`;
}

export interface EtaPill {
  key: StringKey;
  vars?: Record<string, string | number>;
  live: boolean;
}

/**
 * Before dispatch: "Kitchen prepping" / "Awaiting rider" (no rider on the map). Out for delivery:
 * "Arriving in X mins · Y.Z km", then "Arriving soon" under 300 m, then "Rider at your door" under 60 m.
 */
export function etaPill(
  phase: RiderMapPhase,
  remainingMetres: number | null,
  serverEtaMins?: number | null,
  upcomingSlot?: string | null,
): EtaPill {
  // v4.6.1: an order the kitchen holds for a later slot is "Scheduled · 12:30 PM", never "Kitchen prepping".
  if (phase === 'KITCHEN_PREPPING' && upcomingSlot) return { key: 'map.scheduled', vars: { time: upcomingSlot }, live: false };
  if (phase === 'KITCHEN_PREPPING' || phase === 'AWAITING_RIDER' || phase === 'DELIVERED') {
    return { key: PHASE_LABEL_KEY[phase], live: false };
  }
  if (remainingMetres == null) return { key: PHASE_LABEL_KEY[phase], live: phase === 'LIVE_GPS' };
  switch (arrivalStage(remainingMetres)) {
    case 'AT_DOOR':
      return { key: 'live.atDoor', live: true };
    case 'ARRIVING_SOON':
      return { key: 'live.arrivingSoon', live: true };
    case 'EN_ROUTE':
      return { key: 'live.arrivingIn', vars: { n: etaMinutes(remainingMetres, serverEtaMins), km: kmLabel(remainingMetres) }, live: true };
  }
}

/* ── Camera ───────────────────────────────────────────────────────────────── */

/**
 * The camera follows the ride (fit rider + drop, re-framed as they close in) until the customer drags or
 * zooms; then it stays where they put it until they tap Recenter.
 */
export class CameraFollow {
  private _following = true;

  get following(): boolean {
    return this._following;
  }

  onUserGesture(): void {
    this._following = false;
  }

  onRecenter(): void {
    this._following = true;
  }
}

/** The points the camera frames: rider + drop once the rider is out, else the kitchen, the road and the drop. */
export function cameraTargets(kitchen: MapPoint, drop: MapPoint, line: MapPoint[], rider: MapPoint | null): MapPoint[] {
  return rider ? [rider, drop] : [...line, kitchen, drop];
}

/** Re-frame only after the rider has moved this far since the last framing (no camera jitter on every fix). */
export const REFRAME_AFTER_METRES = 120;

/* ── Preview: simulated rider (hidden server panel, default Off) ──────────── */

/** One simulated ride along the fetched road takes this long, then starts again. */
export const SIMULATED_RIDE_MS = 60_000;
/** Simulated fixes are produced this often (like a real rider phone). */
export const SIMULATED_FIX_EVERY_MS = 3_000;

/** Where the demo rider is `elapsedMs` into the loop: never at the kitchen or the drop exactly. */
export function simulatedRiderPoint(line: MapPoint[], elapsedMs: number, rideMs = SIMULATED_RIDE_MS): MapPoint | null {
  if (line.length === 0 || rideMs <= 0) return null;
  const f = 0.05 + 0.93 * ((elapsedMs % rideMs) / rideMs);
  return glideFrame(line, f)?.point ?? null;
}

/* ── Halo ─────────────────────────────────────────────────────────────────── */

/** Radar pulse: radius and alpha at `t` (0..1) through one ring. */
export function radarRing(t: number, maxRadius: number): { radius: number; alpha: number } {
  const x = Math.min(1, Math.max(0, t));
  return { radius: maxRadius * x, alpha: 0.45 * (1 - x) };
}
