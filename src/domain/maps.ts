/**
 * Map logic shared by the live tracker and the address picker, ported from Android v3.3.1
 * (`GoogleMapsDomain.kt`, `MapTiles.kt` pre-dispatch rules, `storeAnchorPoint`). Pure, so it is unit-tested.
 */
import type { CustomerOrder, StoreBranch } from '@/api/types';
import type { MapsPlace, MapsRoute, RouteBody } from '@/api/v33';

export interface MapPoint {
  lat: number;
  lng: number;
}

/* ── Which map ────────────────────────────────────────────────────────────── */

export type MapsEngine = 'google' | 'apple' | 'none';

/**
 * Google Maps whenever the build carries a key (`GOOGLE_MAPS_API_KEY` → app.config). Without one, iOS uses
 * Apple Maps (PROVIDER_DEFAULT), so a dev build never shows grey tiles; Android has no keyless native map,
 * so it shows the static route card instead of a broken map.
 */
export function mapsEngineFor(hasGoogleKey: boolean, platform: string): MapsEngine {
  if (hasGoogleKey) return 'google';
  return platform === 'ios' ? 'apple' : 'none';
}

/** At most this many trailing characters of the key are ever shown, and never more than half a short one. */
export const MAPS_KEY_VISIBLE_CHARS = 4;

export function maskedKeyTail(tail: string | null | undefined): string {
  const k = (tail ?? '').trim();
  return k.slice(k.length - Math.min(MAPS_KEY_VISIBLE_CHARS, Math.floor(k.length / 2)));
}

/** The read-only line in the hidden server switcher. `keyTail` is already ≤ 4 chars (app.config). */
export function mapsEngineLabel(engine: MapsEngine, keyTail?: string | null): string {
  const tail = (keyTail ?? '').trim().slice(-MAPS_KEY_VISIBLE_CHARS);
  if (engine === 'google') return tail ? `Maps: Google Maps (key ...${tail})` : 'Maps: Google Maps';
  if (engine === 'apple') return 'Maps: Apple Maps fallback (no GOOGLE_MAPS_API_KEY)';
  return 'Maps: route card only (no GOOGLE_MAPS_API_KEY)';
}

/* ── Routes ───────────────────────────────────────────────────────────────── */

/** The server refuses (0, 0) and out-of-range points; so do we, before spending a request on them. */
export function isRoutable(p: MapPoint | null | undefined): p is MapPoint {
  return (
    !!p &&
    Number.isFinite(p.lat) &&
    Number.isFinite(p.lng) &&
    p.lat >= -90 &&
    p.lat <= 90 &&
    p.lng >= -180 &&
    p.lng <= 180 &&
    !(p.lat === 0 && p.lng === 0)
  );
}

export function routeBody(origin: MapPoint | null | undefined, destination: MapPoint | null | undefined): RouteBody | null {
  if (!isRoutable(origin) || !isRoutable(destination)) return null;
  return { origin: { lat: origin.lat, lng: origin.lng }, destination: { lat: destination.lat, lng: destination.lng } };
}

/**
 * Google's encoded polyline at precision 5 (what all three server providers answer with).
 * A malformed string gives an empty list rather than a crash.
 */
export function decodePolyline(encoded: string): MapPoint[] {
  const out: MapPoint[] = [];
  let index = 0;
  let lat = 0;
  let lng = 0;
  while (index < encoded.length) {
    const values = [0, 0];
    for (let k = 0; k < 2; k++) {
      let shift = 0;
      let result = 0;
      let b: number;
      do {
        if (index >= encoded.length) return [];
        b = encoded.charCodeAt(index++) - 63;
        if (b < 0 || b > 63) return [];
        result |= (b & 0x1f) << shift;
        shift += 5;
      } while (b >= 0x20 && shift < 35);
      values[k] = result & 1 ? ~(result >> 1) : result >> 1;
    }
    lat += values[0]!;
    lng += values[1]!;
    out.push({ lat: lat / 1e5, lng: lng / 1e5 });
  }
  return out;
}

/** Encoder (the backend's `encode_polyline`), used by tests and for round trips. */
export function encodePolyline(points: MapPoint[]): string {
  let out = '';
  let lastLat = 0;
  let lastLng = 0;
  for (const p of points) {
    const lat = Math.round(p.lat * 1e5);
    const lng = Math.round(p.lng * 1e5);
    for (const delta of [lat - lastLat, lng - lastLng]) {
      let v = delta < 0 ? ~(delta << 1) : delta << 1;
      while (v >= 0x20) {
        out += String.fromCharCode((0x20 | (v & 0x1f)) + 63);
        v >>= 5;
      }
      out += String.fromCharCode(v + 63);
    }
    lastLat = lat;
    lastLng = lng;
  }
  return out;
}

/** The server's road polyline when it decodes to a usable line, else a straight two-point line. */
export function routeLine(route: MapsRoute | null | undefined, origin: MapPoint, destination: MapPoint): MapPoint[] {
  const road = route?.encoded_polyline ? decodePolyline(route.encoded_polyline) : [];
  return road.length >= 2 && road.every(isRoutable) ? road : [origin, destination];
}

/** True when the line drawn is a real road (Google or OSRM), not the straight-line fallback. */
export function isRoadRoute(route: MapsRoute | null | undefined): boolean {
  return !!route && (route.provider === 'google' || route.provider === 'osrm') && decodePolyline(route.encoded_polyline).length >= 2;
}

/** Rounded the way the server keys its route cache, so a jittery GPS fix does not refetch the same route. */
export function routeCacheKey(origin: MapPoint, destination: MapPoint): string {
  return [origin.lat, origin.lng, destination.lat, destination.lng].map((n) => n.toFixed(4)).join(',');
}

export interface GeoBounds {
  south: number;
  west: number;
  north: number;
  east: number;
}

/** Corners around every routable point; a single point still gets a street-level frame. */
export function boundsOf(points: (MapPoint | null | undefined)[], minSpanDegrees = 0.004): GeoBounds | null {
  const usable = points.filter(isRoutable);
  if (usable.length === 0) return null;
  let s = Math.min(...usable.map((p) => p.lat));
  let n = Math.max(...usable.map((p) => p.lat));
  let w = Math.min(...usable.map((p) => p.lng));
  let e = Math.max(...usable.map((p) => p.lng));
  if (n - s < minSpanDegrees) {
    const mid = (n + s) / 2;
    s = mid - minSpanDegrees / 2;
    n = mid + minSpanDegrees / 2;
  }
  if (e - w < minSpanDegrees) {
    const mid = (e + w) / 2;
    w = mid - minSpanDegrees / 2;
    e = mid + minSpanDegrees / 2;
  }
  return { south: Math.max(-90, s), west: Math.max(-180, w), north: Math.min(90, n), east: Math.min(180, e) };
}

/** react-native-maps region for bounds, with a margin so pins never sit on the edge. */
export function regionFor(b: GeoBounds, padding = 1.35) {
  return {
    latitude: (b.south + b.north) / 2,
    longitude: (b.west + b.east) / 2,
    latitudeDelta: (b.north - b.south) * padding,
    longitudeDelta: (b.east - b.west) * padding,
  };
}

export function lerpPoint(from: MapPoint, to: MapPoint, fraction: number): MapPoint {
  const f = Math.min(1, Math.max(0, fraction));
  return { lat: from.lat + (to.lat - from.lat) * f, lng: from.lng + (to.lng - from.lng) * f };
}

/** Rough ground distance in metres (equirectangular), plenty for "did the pin really move". */
export function metresBetween(a: MapPoint, b: MapPoint): number {
  const k = 111_320;
  const dLat = (a.lat - b.lat) * k;
  const dLng = (a.lng - b.lng) * k * Math.cos((((a.lat + b.lat) / 2) * Math.PI) / 180);
  return Math.sqrt(dLat * dLat + dLng * dLng);
}

/* ── Kitchen pin ──────────────────────────────────────────────────────────── */

/** The server's own fallback branch point (`BRANCH_FALLBACK_LAT/LNG`): the Thoraipakkam kitchen. */
export const BACKEND_BRANCH_FALLBACK: MapPoint = { lat: 12.9416, lng: 80.2362 };

const CHENNAI_BRANCH_ANCHORS: [string, MapPoint][] = [
  ['THORAIPAKKAM', BACKEND_BRANCH_FALLBACK],
  ['ANNA', { lat: 13.085, lng: 80.2101 }],
  ['ADYAR', { lat: 13.0012, lng: 80.2565 }],
  ['VELACHERY', { lat: 12.9792, lng: 80.2206 }],
  ['TNAGAR', { lat: 13.0418, lng: 80.2341 }],
  ['OMR', { lat: 12.9165, lng: 80.2275 }],
  ['NUNGAM', { lat: 13.0569, lng: 80.2425 }],
];

type StoreWithCoords = Pick<StoreBranch, 'code' | 'name'> & {
  storeLat?: number | null;
  storeLng?: number | null;
  lat?: number | null;
  lng?: number | null;
};

/**
 * The kitchen pin for the active branch: its own coordinates whenever the server sends them, otherwise a
 * known anchor for the branch name, otherwise the server's own fallback (never a central-Chennai guess).
 */
export function storeAnchorPoint(store: StoreWithCoords | null | undefined): MapPoint {
  const lat = store?.storeLat ?? store?.lat;
  const lng = store?.storeLng ?? store?.lng;
  if (lat != null && lng != null && isRoutable({ lat, lng })) return { lat, lng };
  const hay = `${store?.code ?? ''} ${store?.name ?? ''}`.toUpperCase();
  return CHENNAI_BRANCH_ANCHORS.find(([key]) => hay.includes(key))?.[1] ?? BACKEND_BRANCH_FALLBACK;
}

/** The drop pin: the order's own delivery snapshot coordinates, when routable. */
export function dropPoint(order: Pick<CustomerOrder, 'deliveryAddress'>): MapPoint | null {
  const a = order.deliveryAddress;
  const p = a?.lat != null && a.lng != null ? { lat: a.lat, lng: a.lng } : null;
  return isRoutable(p) ? p : null;
}

/* ── Pre-dispatch rider-map phase ─────────────────────────────────────────── */

export type RiderMapPhase = 'KITCHEN_PREPPING' | 'AWAITING_RIDER' | 'ROUTE_ACTIVE' | 'LIVE_GPS' | 'DELIVERED';

export const PHASE_LABEL_KEY = {
  KITCHEN_PREPPING: 'map.kitchenPrepping',
  AWAITING_RIDER: 'map.awaitingRider',
  ROUTE_ACTIVE: 'map.estimatedRoute',
  LIVE_GPS: 'map.liveGps',
  DELIVERED: 'map.delivered',
} as const;

const PREP_STATUSES = new Set(['NEW', 'PLACED', 'CONFIRMED', 'ACCEPTED', 'PREPARING', 'SCHEDULED']);
const DONE_STATUSES = new Set(['COMPLETED', 'DELIVERED', 'CANCELLED', 'CANCELED', 'REJECTED', 'REFUNDED']);
const DISPATCHED = new Set(['OUT_FOR_DELIVERY', 'PICKED_UP', 'ON_THE_WAY']);

/**
 * "Kitchen prepping", then "Awaiting rider" once the food is ready or a rider is assigned; the moving rider
 * marker appears only once the order is OUT_FOR_DELIVERY (estimated along the road, or live GPS).
 */
export function riderMapPhase(
  order: Pick<CustomerOrder, 'status' | 'deliveryPartnerName' | 'riderLocation'>,
): RiderMapPhase {
  const status = String(order.status).trim().toUpperCase();
  if (DONE_STATUSES.has(status)) return 'DELIVERED';
  // v3.4.0: the scooter appears only once the order is out for delivery, even if a fix arrives earlier.
  if (DISPATCHED.has(status) && order.riderLocation && isRoutable(order.riderLocation)) return 'LIVE_GPS';
  if (DISPATCHED.has(status)) return 'ROUTE_ACTIVE';
  if (status === 'READY' || (order.deliveryPartnerName ?? '').trim() !== '') return 'AWAITING_RIDER';
  if (PREP_STATUSES.has(status)) return 'KITCHEN_PREPPING';
  return 'AWAITING_RIDER';
}

export const phaseShowsRider = (p: RiderMapPhase): boolean => p === 'ROUTE_ACTIVE' || p === 'LIVE_GPS';

/** Where an estimated rider sits, `fraction` of the way along the road by distance. */
export function pointAlong(line: MapPoint[], fraction: number): MapPoint | null {
  if (line.length === 0) return null;
  if (line.length === 1) return line[0]!;
  const legs = line.slice(1).map((p, i) => metresBetween(line[i]!, p));
  const total = legs.reduce((a, b) => a + b, 0);
  if (total <= 0) return line[0]!;
  let remaining = total * Math.min(1, Math.max(0, fraction));
  for (let i = 0; i < legs.length; i++) {
    const leg = legs[i]!;
    if (remaining <= leg || i === legs.length - 1) {
      return lerpPoint(line[i]!, line[i + 1]!, leg <= 0 ? 1 : remaining / leg);
    }
    remaining -= leg;
  }
  return line[line.length - 1]!;
}

/** Rider position: the live fix when there is one, else an estimate along the road from the order's progress. */
export function riderPoint(
  order: Pick<CustomerOrder, 'status' | 'deliveryPartnerName' | 'riderLocation' | 'progressPercent'>,
  line: MapPoint[],
): MapPoint | null {
  const phase = riderMapPhase(order);
  if (!phaseShowsRider(phase)) return null;
  if (phase === 'LIVE_GPS' && order.riderLocation) return { lat: order.riderLocation.lat, lng: order.riderLocation.lng };
  const pct = order.progressPercent ?? 70;
  // Progress 60→100 covers the ride itself; before that the rider is still at the kitchen.
  return pointAlong(line, Math.min(1, Math.max(0, (pct - 60) / 40)));
}

/* ── Places session & pin-drop ────────────────────────────────────────────── */

const SESSION_TOKEN = /^[A-Za-z0-9_-]{1,64}$/;
export const isValidSessionToken = (token: string): boolean => SESSION_TOKEN.test(token);

/** RFC 4122 v4 UUID from any byte source (expo-crypto in the app, a fixed source in tests). */
export function uuidV4(randomBytes: (n: number) => Uint8Array): string {
  const b = randomBytes(16);
  b[6] = (b[6]! & 0x0f) | 0x40;
  b[8] = (b[8]! & 0x3f) | 0x80;
  const h = Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

/**
 * One Places search session: every autocomplete call while the customer types shares one UUID token, and the
 * place-details call that ends the session uses it too; the next search starts a fresh one (Google bills a
 * session as one unit).
 */
export class PlacesSession {
  private current: string | null = null;

  constructor(private readonly newToken: () => string) {}

  tokenForQuery(): string {
    if (!this.current) {
      const token = this.newToken();
      if (!isValidSessionToken(token)) throw new Error('invalid session token');
      this.current = token;
    }
    return this.current;
  }

  finish(): string | null {
    const t = this.current;
    this.current = null;
    return t;
  }

  reset(): void {
    this.current = null;
  }

  get isOpen(): boolean {
    return this.current !== null;
  }
}

export const shouldAutocomplete = (input: string): boolean => input.trim().length >= 2;
export const canGeocode = (input: string): boolean => {
  const n = input.trim().length;
  return n >= 3 && n <= 300;
};

export const REVERSE_GEOCODE_DEBOUNCE_MS = 600;
export const PIN_MOVE_THRESHOLD_METRES = 8;

/**
 * Pin-drop look-ups: each `onRegionChangeComplete` restarts a 600 ms wait, so only the spot the customer
 * settles on is looked up, and a pin that has not really moved is not looked up again.
 */
export class ReverseGeocodeDebouncer<T> {
  private timer: ReturnType<typeof setTimeout> | null = null;
  private lastLooked: MapPoint | null = null;
  private generation = 0;

  constructor(
    private readonly lookup: (p: MapPoint) => Promise<T>,
    private readonly onResult: (p: MapPoint, result: T) => void,
    private readonly onError: (p: MapPoint, e: unknown) => void = () => {},
    private readonly delayMs = REVERSE_GEOCODE_DEBOUNCE_MS,
  ) {}

  /** True when a look-up was scheduled. */
  submit(point: MapPoint): boolean {
    if (!isRoutable(point)) return false;
    this.cancel();
    if (this.lastLooked && metresBetween(this.lastLooked, point) < PIN_MOVE_THRESHOLD_METRES) return false;
    const gen = ++this.generation;
    this.timer = setTimeout(() => {
      this.timer = null;
      this.lookup(point).then(
        (r) => {
          if (gen !== this.generation) return;
          this.lastLooked = point;
          this.onResult(point, r);
        },
        (e) => {
          if (gen === this.generation) this.onError(point, e);
        },
      );
    }, this.delayMs);
    return true;
  }

  /** A place picked from search already has its address: the camera move to it is not looked up. */
  markKnown(point: MapPoint): void {
    this.cancel();
    this.lastLooked = point;
  }

  cancel(): void {
    if (this.timer) clearTimeout(this.timer);
    this.timer = null;
    this.generation++;
  }
}

/* ── Picked place → address form ──────────────────────────────────────────── */

export interface PickedAddress {
  line1: string;
  line2: string | null;
  city: string;
  pincode: string;
  lat: number;
  lng: number;
  formatted: string;
}

function component(place: MapsPlace, ...types: string[]): string | null {
  for (const type of types) {
    const hit = place.address_components?.find((c) => (c.types ?? []).includes(type))?.long_name;
    if (hit && hit.trim()) return hit.trim();
  }
  return null;
}

export function pickedAddress(place: MapsPlace): PickedAddress {
  const pincode = (component(place, 'postal_code') ?? '').replace(/\D/g, '').slice(0, 6);
  const city = component(place, 'locality', 'administrative_area_level_3', 'administrative_area_level_2') ?? '';
  const streetParts = [
    component(place, 'premise', 'subpremise'),
    [component(place, 'street_number'), component(place, 'route')].filter(Boolean).join(' ') || null,
  ].filter((x): x is string => !!x);
  const street = [...new Set(streetParts)].join(', ');
  const areaParts = [
    component(place, 'sublocality_level_2', 'neighborhood'),
    component(place, 'sublocality_level_1', 'sublocality'),
  ].filter((x): x is string => !!x);
  const area = [...new Set(areaParts)].join(', ') || null;
  const parts = place.formatted_address.split(',').map((s) => s.trim());
  const fallbackParts: string[] = [];
  for (const p of parts) {
    if (!p || p.toLowerCase() === city.toLowerCase() || (pincode && p.includes(pincode))) break;
    fallbackParts.push(p);
    if (fallbackParts.length === 2) break;
  }
  const line1 = (street || area || fallbackParts.join(', ') || place.formatted_address).slice(0, 200);
  const line2 = area && street && !line1.includes(area) ? area.slice(0, 200) : null;
  return { line1, line2, city: city.slice(0, 80), pincode, lat: place.lat, lng: place.lng, formatted: place.formatted_address };
}

export function samePlace(a: MapPoint | null | undefined, b: MapPoint | null | undefined, tolerance = 1e-5): boolean {
  return !!a && !!b && Math.abs(a.lat - b.lat) < tolerance && Math.abs(a.lng - b.lng) < tolerance;
}
