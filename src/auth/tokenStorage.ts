import * as SecureStore from 'expo-secure-store';
import { SecureKeys } from '@/lib/storageKeys';

/**
 * Access & refresh tokens are persisted ONLY in expo-secure-store
 * (Keychain / Android Keystore). An in-memory mirror avoids a native
 * round-trip on every request.
 */

const options: SecureStore.SecureStoreOptions = {
  keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY,
};

let memAccess: string | null | undefined;
let memRefresh: string | null | undefined;

export async function getAccessToken(): Promise<string | null> {
  if (memAccess === undefined) {
    memAccess = await SecureStore.getItemAsync(SecureKeys.accessToken, options);
  }
  return memAccess;
}

export async function getRefreshToken(): Promise<string | null> {
  if (memRefresh === undefined) {
    memRefresh = await SecureStore.getItemAsync(SecureKeys.refreshToken, options);
  }
  return memRefresh;
}

export async function setTokens(accessToken: string, refreshToken: string): Promise<void> {
  memAccess = accessToken;
  memRefresh = refreshToken;
  await Promise.all([
    SecureStore.setItemAsync(SecureKeys.accessToken, accessToken, options),
    SecureStore.setItemAsync(SecureKeys.refreshToken, refreshToken, options),
  ]);
}

export async function clearTokens(): Promise<void> {
  memAccess = null;
  memRefresh = null;
  await Promise.all([
    SecureStore.deleteItemAsync(SecureKeys.accessToken, options),
    SecureStore.deleteItemAsync(SecureKeys.refreshToken, options),
  ]);
}

export async function hasSession(): Promise<boolean> {
  return (await getRefreshToken()) !== null || (await getAccessToken()) !== null;
}

/** Test helper: forget the in-memory mirror so the next read hits SecureStore. */
export function __resetTokenMemory(): void {
  memAccess = undefined;
  memRefresh = undefined;
}
