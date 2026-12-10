/**
 * Lock-screen order progress: ONE local notification per active order,
 * replaced in place (same identifier) on every status change and removed when
 * the order completes or is cancelled. Uses the same lazily-loaded
 * notifications module as push, so it is a no-op in Expo Go, on web and in
 * builds without notification permission.
 */
import { Platform } from 'react-native';
import type { CustomerOrder } from '@/api/types';
import { progressContent } from '@/domain/liveProgress';
import { ORDER_CHANNEL_ID, notificationsModule } from './notifications';

/** Last status shown per order, so unchanged statuses don't re-alert. */
const shown = new Map<number, string>();

export async function updateLiveProgress(order: Pick<CustomerOrder, 'id' | 'status' | 'fulfillmentType' | 'tokenNumber'>): Promise<boolean> {
  const N = notificationsModule();
  if (!N) return false;
  const content = progressContent(order);
  try {
    if (content.dismiss) {
      shown.delete(order.id);
      await N.dismissNotificationAsync(content.identifier).catch(() => undefined);
      await N.cancelScheduledNotificationAsync(content.identifier).catch(() => undefined);
      return true;
    }
    if (shown.get(order.id) === order.status) return true;
    const perm = await N.getPermissionsAsync();
    if (!perm.granted) return false;
    shown.set(order.id, order.status);
    await N.scheduleNotificationAsync({
      identifier: content.identifier,
      content: {
        title: content.title,
        body: content.body,
        data: { orderId: order.id, route: `/tracker/${order.id}`, liveProgress: true },
        sticky: Platform.OS === 'android',
        autoDismiss: false,
        sound: false,
        priority: 'default',
      },
      trigger: Platform.OS === 'android' ? { channelId: ORDER_CHANNEL_ID } : null,
    });
    return true;
  } catch {
    return false;
  }
}

/** Test helper. */
export function __resetLiveProgress(): void {
  shown.clear();
}
