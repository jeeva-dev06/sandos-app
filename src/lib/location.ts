import type * as LocationNS from 'expo-location';
import { lazyModule } from './native';

type LocationModule = typeof LocationNS;

const mod = () =>
  // eslint-disable-next-line @typescript-eslint/no-require-imports
  lazyModule<LocationModule>('expo-location', () => require('expo-location') as LocationModule);

export interface GpsFix {
  lat: number;
  lng: number;
  /** Metres; null when the platform gives none. */
  accuracy: number | null;
  /** Reverse-geocoded fields to pre-fill the address form (any may be empty). */
  line1: string;
  city: string;
  pincode: string;
}

export type GpsResult = { ok: true; fix: GpsFix } | { ok: false; reason: 'unavailable' | 'denied' | 'off' | 'failed'; message: string };

const round6 = (n: number) => Math.round(n * 1e6) / 1e6;

/** Asks for foreground permission (once), reads one fix, and reverse-geocodes it. Never throws. */
export async function currentGpsFix(): Promise<GpsResult> {
  const L = mod();
  if (!L) return { ok: false, reason: 'unavailable', message: 'Location isn’t available in this build — type the address instead.' };
  try {
    const perm = await L.requestForegroundPermissionsAsync();
    if (perm.status !== 'granted') {
      return { ok: false, reason: 'denied', message: 'Allow location access in Settings to drop a pin automatically.' };
    }
    if (!(await L.hasServicesEnabledAsync())) {
      return { ok: false, reason: 'off', message: 'Turn on location services, then try again.' };
    }
    const pos = await L.getCurrentPositionAsync({ accuracy: L.Accuracy.High });
    const lat = round6(pos.coords.latitude);
    const lng = round6(pos.coords.longitude);
    let line1 = '';
    let city = '';
    let pincode = '';
    try {
      const [place] = await L.reverseGeocodeAsync({ latitude: lat, longitude: lng });
      if (place) {
        line1 = [place.name, place.street].filter((s): s is string => !!s && s.trim().length > 0).filter((s, i, a) => a.indexOf(s) === i).join(', ');
        city = place.city ?? place.subregion ?? place.district ?? '';
        pincode = (place.postalCode ?? '').replace(/\D/g, '').slice(0, 6);
      }
    } catch {
      // Reverse geocoding is a convenience; the pin itself is what matters.
    }
    return { ok: true, fix: { lat, lng, accuracy: pos.coords.accuracy ?? null, line1, city, pincode } };
  } catch {
    return { ok: false, reason: 'failed', message: 'Couldn’t get a GPS fix. Step outside or near a window and try again.' };
  }
}

/** "13.082681, 80.270718" */
export const formatCoords = (lat: number, lng: number): string => `${lat.toFixed(6)}, ${lng.toFixed(6)}`;
