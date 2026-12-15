/**
 * Push notifications, done defensively.
 *
 * - `expo-notifications` is loaded lazily and never inside Expo Go (remote push
 *   was removed from Expo Go; importing it there warns and token calls throw on
 *   Android) or on web. Everything here then becomes a quiet no-op.
 * - A remote token is fetched only on a physical device with an EAS project id;
 *   emulators and unconfigured builds still get foreground + tap handling.
 * - The permission prompt is shown at most once, right after sign-in, never on
 *   cold start. It never blocks the UI.
 * - The token is device-identifying: it is never logged, and it is cleared on
 *   the server at sign-out so a shared phone stops receiving the last
 *   customer's order updates.
 */
import { Platform } from 'react-native';
import AsyncStorage from '@react-native-async-storage/async-storage';
import Constants, { ExecutionEnvironment } from 'expo-constants';
import * as Device from 'expo-device';
import type * as NotificationsNS from 'expo-notifications';
import { PUSH_PAYLOAD_VERSION, type PushData, type UpdateMeBody } from '@/api/types';
import { originOf } from '@/config/serverUrl';
import { log } from './log';
import { StorageKeys } from './storageKeys';
import { BrandConfig } from '@/config/brand';

type NotificationsModule = typeof NotificationsNS;

export const ORDER_CHANNEL_ID = 'orders';

export type PushPermission = 'granted' | 'denied' | 'undetermined' | 'unavailable';

let loaded: NotificationsModule | null | undefined;

export function isExpoGo(): boolean {
  return Constants.executionEnvironment === ExecutionEnvironment.StoreClient;
}

/** The notifications module, or null where it must not be used. */
export function notificationsModule(): NotificationsModule | null {
  if (loaded !== undefined) return loaded;
  if (Platform.OS === 'web' || isExpoGo()) {
    loaded = null;
    return loaded;
  }
  try {
    // eslint-disable-next-line @typescript-eslint/no-require-imports
    loaded = require('expo-notifications') as NotificationsModule;
  } catch {
    loaded = null;
  }
  return loaded;
}

/** Test seam. */
export function __setNotificationsModule(mod: NotificationsModule | null | undefined): void {
  loaded = mod;
}

export function easProjectId(): string | null {
  const fromExtra = (Constants.expoConfig?.extra as { eas?: { projectId?: unknown } } | undefined)?.eas?.projectId;
  const fromEas = (Constants as unknown as { easConfig?: { projectId?: unknown } }).easConfig?.projectId;
  const id = typeof fromExtra === 'string' ? fromExtra : typeof fromEas === 'string' ? fromEas : null;
  return id && /^[0-9a-f-]{36}$/i.test(id) ? id : null;
}

let handlerSet = false;

/** In the foreground the app shows its own subtle banner, so the OS banner stays quiet. */
export function configureNotificationHandling(): void {
  const N = notificationsModule();
  if (!N || handlerSet) return;
  try {
    N.setNotificationHandler({
      handleNotification: async () => ({
        shouldShowBanner: false,
        shouldShowList: true,
        shouldPlaySound: false,
        shouldSetBadge: false,
      }),
    });
    handlerSet = true;
  } catch (e) {
    log.warn('notifications: handler unavailable', e);
  }
}

async function ensureAndroidChannel(N: NotificationsModule): Promise<void> {
  if (Platform.OS !== 'android') return;
  await N.setNotificationChannelAsync(ORDER_CHANNEL_ID, {
    name: 'Order updates',
    description: 'Kitchen and delivery status of your Sandos orders',
    importance: N.AndroidImportance.HIGH,
    vibrationPattern: [0, 180, 120, 180],
    lightColor: '#E8501A',
  });
}

export async function getPushPermission(): Promise<PushPermission> {
  const N = notificationsModule();
  if (!N) return 'unavailable';
  try {
    const p = await N.getPermissionsAsync();
    if (p.granted) return 'granted';
    return p.canAskAgain === false || p.status === 'denied' ? 'denied' : 'undetermined';
  } catch {
    return 'unavailable';
  }
}

/**
 * Asks once (when `prompt`) and returns the Expo push token, or null when push
 * is unavailable, declined, or this build/device cannot receive remote pushes.
 */
export async function obtainPushToken({ prompt }: { prompt: boolean }): Promise<string | null> {
  const N = notificationsModule();
  if (!N) return null;
  try {
    await ensureAndroidChannel(N);
    let permission = await getPushPermission();
    if (permission === 'undetermined' && prompt) {
      const asked = await AsyncStorage.getItem(StorageKeys.pushAsked);
      if (!asked) {
        await AsyncStorage.setItem(StorageKeys.pushAsked, '1');
        const res = await N.requestPermissionsAsync({ ios: { allowAlert: true, allowBadge: true, allowSound: true } });
        permission = res.granted ? 'granted' : 'denied';
      }
    }
    if (permission !== 'granted') return null;
    const projectId = easProjectId();
    if (!Device.isDevice || !projectId) return null; // emulator / no EAS project: local handling only
    const token = await N.getExpoPushTokenAsync({ projectId });
    return typeof token?.data === 'string' && token.data.length <= 512 ? token.data : null;
  } catch (e) {
    log.warn('notifications: push registration skipped', e);
    return null;
  }
}

function syncedKey(baseUrl: string): string {
  return `${StorageKeys.pushSyncedPrefix}${originOf(baseUrl) ?? baseUrl}`;
}

/**
 * Registers (prompting only when asked) and PATCHes
 * `/me {pushToken, pushPayloadVersion: 2}` when the token (or the payload
 * version this build understands) changed. v2 pushes carry progress, stage,
 * ETA and — while OUT_FOR_DELIVERY — the delivery PIN, which is shown but
 * never logged or persisted.
 */
export async function syncPushToken(opts: {
  prompt: boolean;
  baseUrl: string;
  patch: (body: UpdateMeBody) => Promise<unknown>;
}): Promise<boolean> {
  const token = await obtainPushToken({ prompt: opts.prompt });
  if (!token) return false;
  const key = syncedKey(opts.baseUrl);
  const synced = `${token}|v${PUSH_PAYLOAD_VERSION}`;
  if ((await AsyncStorage.getItem(key)) === synced) return true;
  try {
    await opts.patch({ pushToken: token, pushPayloadVersion: PUSH_PAYLOAD_VERSION });
    await AsyncStorage.setItem(key, synced);
    return true;
  } catch (e) {
    log.warn('notifications: token sync failed', e);
    return false;
  }
}

/** Sign-out: stop this device receiving the customer's pushes (best effort, bounded). */
export async function releasePushToken(opts: {
  baseUrl: string;
  patch: (body: UpdateMeBody) => Promise<unknown>;
  timeoutMs?: number;
}): Promise<void> {
  const key = syncedKey(opts.baseUrl);
  const had = await AsyncStorage.getItem(key);
  if (!had) return;
  await AsyncStorage.removeItem(key);
  await Promise.race([
    opts.patch({ pushToken: '' }).catch(() => undefined),
    new Promise((resolve) => setTimeout(resolve, opts.timeoutMs ?? 3_000)),
  ]);
}

export interface IncomingNotification {
  id: string;
  title: string;
  body: string;
  data: PushData;
}

function toIncoming(n: NotificationsNS.Notification): IncomingNotification {
  const content = n.request.content;
  return {
    id: n.request.identifier,
    title: content.title ?? BrandConfig.brandName,
    body: content.body ?? '',
    data: (content.data ?? {}) as PushData,
  };
}

/**
 * Foreground arrivals → `onForeground`; taps (including the one that cold-
 * started the app) → `onOpen`. Returns an unsubscribe function.
 */
export function subscribeToNotifications(handlers: {
  onForeground: (n: IncomingNotification) => void;
  onOpen: (n: IncomingNotification) => void;
}): () => void {
  const N = notificationsModule();
  if (!N) return () => undefined;
  const opened = new Set<string>();
  const open = (n: NotificationsNS.Notification) => {
    const incoming = toIncoming(n);
    if (opened.has(incoming.id)) return;
    opened.add(incoming.id);
    handlers.onOpen(incoming);
  };
  const subs: { remove: () => void }[] = [];
  try {
    subs.push(N.addNotificationReceivedListener((n) => handlers.onForeground(toIncoming(n))));
    subs.push(N.addNotificationResponseReceivedListener((r) => open(r.notification)));
    void N.getLastNotificationResponseAsync()
      .then((r) => {
        if (r) open(r.notification);
      })
      .catch(() => undefined);
  } catch (e) {
    log.warn('notifications: listeners unavailable', e);
  }
  return () => {
    for (const s of subs) s.remove();
  };
}
