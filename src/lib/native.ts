/**
 * Lazy native capabilities. Each optional module is `require`d only when a
 * feature is used, inside try/catch, so a build, Expo Go or a test runner
 * without that native module never crashes on launch — the feature simply
 * reports itself unavailable.
 */
import { Platform } from 'react-native';
import Constants, { ExecutionEnvironment } from 'expo-constants';

export const isExpoGoClient = (): boolean => Constants.executionEnvironment === ExecutionEnvironment.StoreClient;

const cache = new Map<string, unknown>();
const overrides = new Map<string, unknown>();

/**
 * `load()` runs at most once per module name. `nativeOnly` modules (not shipped
 * in Expo Go) are skipped there and on web.
 */
export function lazyModule<T>(name: string, load: () => T, { nativeOnly = false } = {}): T | null {
  if (overrides.has(name)) return (overrides.get(name) as T | null) ?? null;
  if (cache.has(name)) return cache.get(name) as T | null;
  let mod: T | null = null;
  if (!(nativeOnly && (isExpoGoClient() || Platform.OS === 'web'))) {
    try {
      mod = load();
    } catch {
      mod = null;
    }
  }
  cache.set(name, mod);
  return mod;
}

/** Test seam: force a module (or null) for `name`; `undefined` clears the override. */
export function __setNativeModule(name: string, mod: unknown): void {
  if (mod === undefined) overrides.delete(name);
  else overrides.set(name, mod);
  cache.delete(name);
}
