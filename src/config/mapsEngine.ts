import Constants from 'expo-constants';
import { Platform } from 'react-native';
import { mapsEngineFor, mapsEngineLabel, type MapsEngine } from '@/domain/maps';

/*
 * What app.config.ts baked in: whether a GOOGLE_MAPS_API_KEY was present at build time and, for the hidden
 * diagnostic line only, its last 4 characters. The key itself lives in the native projects, never in JS.
 */
const extra = (Constants.expoConfig?.extra ?? {}) as { googleMapsEnabled?: boolean; googleMapsKeyTail?: string };

export const GOOGLE_MAPS_ENABLED = extra.googleMapsEnabled === true;
export const GOOGLE_MAPS_KEY_TAIL = typeof extra.googleMapsKeyTail === 'string' ? extra.googleMapsKeyTail.slice(-4) : '';

export const currentMapsEngine = (): MapsEngine => mapsEngineFor(GOOGLE_MAPS_ENABLED, Platform.OS);
export const currentMapsLabel = (): string => mapsEngineLabel(currentMapsEngine(), GOOGLE_MAPS_KEY_TAIL);
