import type { ConfigContext, ExpoConfig } from 'expo/config';

/**
 * Build-time configuration layered on app.json.
 *
 * GOOGLE_MAPS_API_KEY comes from the environment only: a local `.env` (gitignored) for `expo start`, or an
 * EAS secret / environment variable for cloud builds. It is never written to git. With no key the app builds
 * without the Google Maps SDK and the maps fall back to Apple Maps on iOS, so a dev build never shows grey tiles.
 *
 * The full key only reaches the native projects (`ios.config`, `android.config`), which Expo strips from the
 * public manifest; JavaScript sees whether a key exists and, for the hidden diagnostic line, its last 4 chars.
 */

/** Keys are plain [A-Za-z0-9_-]; a value pasted with quotes or stray whitespace would otherwise be invalid. */
export function sanitiseMapsKey(raw: string | undefined | null): string {
  return (raw ?? '')
    .trim()
    .replace(/^['"]+|['"]+$/g, '')
    .replace(/[^A-Za-z0-9_-]/g, '');
}

/** At most 4 trailing characters, and never more than half of a short key. */
export function keyTail(key: string): string {
  return key.slice(key.length - Math.min(4, Math.floor(key.length / 2)));
}

const UPI_SCHEMES = ['tez', 'gpay', 'phonepe', 'paytmmp', 'bhim', 'upi', 'credpay', 'amazonpay'];

const MAPS_PLUGINS = ['react-native-maps', './plugins/withSandosMaps'];

export default ({ config }: ConfigContext): ExpoConfig => {
  const mapsKey = sanitiseMapsKey(process.env.GOOGLE_MAPS_API_KEY ?? process.env.MAPS_API_KEY);
  const hasKey = mapsKey.length > 0;
  const base = config as ExpoConfig;
  const plugins = (base.plugins ?? []).filter((p) => !MAPS_PLUGINS.includes(String(Array.isArray(p) ? p[0] : p)));

  return {
    ...base,
    name: base.name ?? 'Sandos',
    slug: base.slug ?? 'sandos-app',
    version: '3.4.0',
    ios: {
      ...base.ios,
      buildNumber: '32',
      ...(hasKey ? { config: { ...base.ios?.config, googleMapsApiKey: mapsKey } } : {}),
      infoPlist: {
        ...base.ios?.infoPlist,
        LSApplicationQueriesSchemes: UPI_SCHEMES,
        NSLocationWhenInUseUsageDescription:
          'Sandos uses your location to drop a precise delivery pin and check that our kitchen delivers to you.',
        NSCameraUsageDescription: 'Sandos uses the camera to scan your table QR code for dine-in orders.',
        NSMicrophoneUsageDescription: 'Sandos uses the microphone only while you hold voice search.',
        NSSpeechRecognitionUsageDescription: 'Sandos turns your voice into a menu search.',
        NSFaceIDUsageDescription: 'Sandos uses Face ID to unlock your saved session and confirm payments.',
        NSPhotoLibraryUsageDescription: 'Sandos lets you attach a photo of your building gate, a dish, or an order issue.',
      },
    },
    android: {
      ...base.android,
      versionCode: 32,
      ...(hasKey ? { config: { ...base.android?.config, googleMaps: { apiKey: mapsKey } } } : {}),
    },
    plugins: [
      ...plugins,
      // The Google Maps SDK is linked only when there is a key to drive it; otherwise Apple Maps (iOS).
      // The plugin reads the key from the native-only config above, so it never lands in the public manifest.
      './plugins/withSandosMaps',
    ],
    extra: {
      ...base.extra,
      productionApiUrl: 'https://sandos-backend.onrender.com',
      googleMapsEnabled: hasKey,
      googleMapsKeyTail: hasKey ? keyTail(mapsKey) : '',
    },
  };
};
