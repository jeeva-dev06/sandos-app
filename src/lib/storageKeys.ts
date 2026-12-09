/** AsyncStorage keys (non-sensitive data only — tokens live in SecureStore). */
export const StorageKeys = {
  serverUrl: 'sandos:server-url',
  prefs: 'sandos:prefs',
  cart: 'sandos:cart',
  catalogPrefix: 'sandos:catalog:',
} as const;

/** SecureStore keys. */
export const SecureKeys = {
  accessToken: 'sandos.accessToken',
  refreshToken: 'sandos.refreshToken',
} as const;
