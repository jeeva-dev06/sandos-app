/** AsyncStorage keys (non-sensitive data only — tokens live in SecureStore). */
export const StorageKeys = {
  serverUrl: 'sandos:server-url',
  prefs: 'sandos:prefs',
  cart: 'sandos:cart',
  catalogPrefix: 'sandos:catalog:',
  /** Set once the OS push prompt has been shown (never nag twice). */
  pushAsked: 'sandos:push-asked',
  /** Last Expo push token synced to the server, per server origin. */
  pushSyncedPrefix: 'sandos:push-synced:',
  /** Dietary & GST passport (cleared at sign-out). */
  passport: 'sandos:passport',
} as const;

/** SecureStore keys. */
export const SecureKeys = {
  accessToken: 'sandos.accessToken',
  refreshToken: 'sandos.refreshToken',
} as const;
