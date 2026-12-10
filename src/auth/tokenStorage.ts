import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';
import { SecureKeys } from '@/lib/storageKeys';

/**
 * Access & refresh tokens are persisted ONLY in expo-secure-store
 * (Keychain / Android Keystore) on native devices. On web, they fallback
 * to sessionStorage. An in-memory mirror avoids a native round-trip on
 * every request.
 */

const options: SecureStore.SecureStoreOptions = {
  keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
};

const isWeb = Platform.OS === 'web';

let memAccess: string | null | undefined;
let memRefresh: string | null | undefined;

export async function getAccessToken(): Promise<string | null> {
  if (memAccess === undefined) {
    if (isWeb) {
      memAccess = typeof window !== 'undefined' ? window.sessionStorage.getItem(SecureKeys.accessToken) : null;
    } else {
      memAccess = await SecureStore.getItemAsync(SecureKeys.accessToken, options);
    }
  }
  return memAccess ?? null;
}

export async function getRefreshToken(): Promise<string | null> {
  if (memRefresh === undefined) {
    if (isWeb) {
      memRefresh = typeof window !== 'undefined' ? window.sessionStorage.getItem(SecureKeys.refreshToken) : null;
    } else {
      memRefresh = await SecureStore.getItemAsync(SecureKeys.refreshToken, options);
    }
  }
  return memRefresh ?? null;
}

export async function setTokens(accessToken: string, refreshToken: string): Promise<void> {
  memAccess = accessToken;
  memRefresh = refreshToken;

  if (isWeb) {
    if (typeof window !== 'undefined') {
      window.sessionStorage.setItem(SecureKeys.accessToken, accessToken);
      window.sessionStorage.setItem(SecureKeys.refreshToken, refreshToken);
    }
  } else {
    await Promise.all([
      SecureStore.setItemAsync(SecureKeys.accessToken, accessToken, options),
      SecureStore.setItemAsync(SecureKeys.refreshToken, refreshToken, options),
    ]);
  }
}

export async function clearTokens(): Promise<void> {
  memAccess = null;
  memRefresh = null;

  if (isWeb) {
    if (typeof window !== 'undefined') {
      window.sessionStorage.removeItem(SecureKeys.accessToken);
      window.sessionStorage.removeItem(SecureKeys.refreshToken);
    }
  } else {
    await Promise.all([
      SecureStore.deleteItemAsync(SecureKeys.accessToken, options),
      SecureStore.deleteItemAsync(SecureKeys.refreshToken, options),
    ]);
  }
}

export async function hasSession(): Promise<boolean> {
  return (await getRefreshToken()) !== null || (await getAccessToken()) !== null;
}

/** Test helper: forget the in-memory mirror so the next read hits SecureStore (or sessionStorage). */
export function __resetTokenMemory(): void {
  memAccess = undefined;
  memRefresh = undefined;
}
