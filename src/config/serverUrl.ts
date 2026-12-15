import AsyncStorage from '@react-native-async-storage/async-storage';
import Constants from 'expo-constants';
import { create } from 'zustand';
import { clearTokens } from '@/auth/tokenStorage';
import { sessionEnded } from '@/auth/events';
import { StorageKeys } from '@/lib/storageKeys';
import { BrandConfig } from '@/config/brand';

/** Development default — the LAN address of the local sandos-backend. */
export const DEV_DEFAULT_SERVER_URL = 'http://192.168.1.6:8000';

const extra = (Constants.expoConfig?.extra ?? {}) as { productionApiUrl?: string };
export const PROD_DEFAULT_SERVER_URL = extra.productionApiUrl ?? BrandConfig.productionApiUrl;

export const DEFAULT_SERVER_URL = __DEV__ ? DEV_DEFAULT_SERVER_URL : PROD_DEFAULT_SERVER_URL;

export type UrlValidation =
  | { ok: true; url: string; origin: string; scheme: 'http' | 'https'; host: string }
  | { ok: false; error: string };

const URL_SHAPE = /^(https?):\/\/([^/?#\s:@]+)(?::(\d{1,5}))?(\/[^\s?#]*)?$/i;
const IPV4 = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/;
const LABEL = /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/i;

function isValidHost(host: string): boolean {
  if (host.toLowerCase() === 'localhost') return true;
  const ip = IPV4.exec(host);
  if (ip) return ip.slice(1).every((octet) => Number(octet) <= 255);
  if (host.length > 253) return false;
  const labels = host.split('.');
  if (labels.length < 2) return false;
  const tld = labels[labels.length - 1] ?? '';
  if (!/^[a-z]{2,63}$/i.test(tld)) return false;
  return labels.every((l) => LABEL.test(l));
}

/**
 * Strict server URL validation: only `http://` or `https://`, a real host
 * (localhost, IPv4 or a dotted domain), an optional port 1–65535, no
 * credentials, query string or fragment. Returns a normalised URL without a
 * trailing slash.
 */
export function validateServerUrl(input: string): UrlValidation {
  const raw = input.trim();
  if (!raw) return { ok: false, error: 'Enter a server URL' };
  const m = URL_SHAPE.exec(raw);
  if (!m) {
    return {
      ok: false,
      error: /^[a-z][a-z0-9+.-]*:/i.test(raw) && !/^https?:\/\//i.test(raw)
        ? 'Only http:// or https:// URLs are allowed'
        : 'Use the form http(s)://host[:port]',
    };
  }
  const scheme = (m[1] ?? '').toLowerCase() as 'http' | 'https';
  const host = (m[2] ?? '').toLowerCase();
  const port = m[3];
  const path = (m[4] ?? '').replace(/\/+$/, '');
  if (!isValidHost(host)) return { ok: false, error: 'That host name is not valid' };
  if (port !== undefined) {
    const n = Number(port);
    if (!Number.isInteger(n) || n < 1 || n > 65535) {
      return { ok: false, error: 'Port must be between 1 and 65535' };
    }
  }
  const origin = `${scheme}://${host}${port ? `:${Number(port)}` : ''}`;
  return { ok: true, url: `${origin}${path}`, origin, scheme, host };
}

/** `scheme://host[:port]` of a URL, used to detect host changes. */
export function originOf(url: string): string | null {
  const v = validateServerUrl(url);
  return v.ok ? v.origin : null;
}

/** Converts the HTTP base URL into the `/ws/app` socket URL (no credentials in it). */
export function toWebSocketUrl(baseUrl: string, path: string): string {
  return `${baseUrl.replace(/^http/i, 'ws')}${path}`;
}

interface ServerConfigState {
  baseUrl: string;
  hydrated: boolean;
  hydrate: () => Promise<void>;
  /**
   * Persists a new server URL. When the host (origin) changes, all tokens are
   * wiped from secure storage and the session is ended — credentials issued
   * by one server are never sent to another.
   */
  setBaseUrl: (input: string) => Promise<UrlValidation & { hostChanged?: boolean }>;
  resetToDefault: () => Promise<void>;
}

export const useServerConfig = create<ServerConfigState>((set, get) => ({
  baseUrl: DEFAULT_SERVER_URL,
  hydrated: false,
  hydrate: async () => {
    try {
      const saved = await AsyncStorage.getItem(StorageKeys.serverUrl);
      const v = saved ? validateServerUrl(saved) : null;
      set({ baseUrl: v && v.ok ? v.url : DEFAULT_SERVER_URL, hydrated: true });
    } catch {
      set({ hydrated: true });
    }
  },
  setBaseUrl: async (input) => {
    const v = validateServerUrl(input);
    if (!v.ok) return v;
    const previousOrigin = originOf(get().baseUrl);
    const hostChanged = previousOrigin !== v.origin;
    if (hostChanged) {
      await clearTokens();
      sessionEnded.emit('server_changed');
    }
    await AsyncStorage.setItem(StorageKeys.serverUrl, v.url);
    set({ baseUrl: v.url });
    return { ...v, hostChanged };
  },
  resetToDefault: async () => {
    await get().setBaseUrl(DEFAULT_SERVER_URL);
    await AsyncStorage.removeItem(StorageKeys.serverUrl);
  },
}));

export const getBaseUrl = (): string => useServerConfig.getState().baseUrl;
