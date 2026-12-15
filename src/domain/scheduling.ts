/*
 * v4.6.1 kitchen scheduling (sandos-backend services/kitchen_schedule.py, mirrored by Android's
 * domain/features/SchedulingDomain.kt):
 *  - orderType: STANDARD (cooked now), SCHEDULED (a slot the customer booked), BULK (a confirmed catering order);
 *  - kitchenQueue: UPCOMING while the kitchen holds the order for later, ACTIVE once released to prep;
 *  - prepStartAt: when the kitchen starts it (slot minus 45 min for SCHEDULED, 120 min for BULK);
 *  - an order booked for a later business day carries a pre-order token "#P-0001" instead of "#S-…".
 */
import type { CustomerOrder, OrderType } from '@/api/types';
import type { StringKey } from '@/i18n/strings';
import { formatIstTime, istDateKey, parseIst } from './time';

export const PREORDER_PREFIX = '#P-';

type Scheduled = Pick<CustomerOrder, 'status'> &
  Partial<Pick<CustomerOrder, 'orderType' | 'kitchenQueue' | 'prepStartAt' | 'scheduledFor'>>;

/** The order's type: STANDARD for older servers or any value this build does not know. */
export function orderTypeOf(order: Partial<Pick<CustomerOrder, 'orderType'>>): OrderType {
  const v = String(order.orderType ?? '').trim().toUpperCase();
  return v === 'SCHEDULED' || v === 'BULK' ? v : 'STANDARD';
}

/** Waiting in the kitchen's upcoming lane: the kitchen has not started it, so it is not "preparing". */
export const isUpcoming = (order: Scheduled): boolean =>
  String(order.kitchenQueue ?? '').toUpperCase() === 'UPCOMING' && order.status === 'NEW';

export const isPreorderToken = (token: string): boolean => token.trim().replace(/^#/, '').toUpperCase().startsWith('P-');

/** The Bulk / Scheduled badge key, or null for an order cooked now. */
export function orderTypeBadgeKey(order: Partial<Pick<CustomerOrder, 'orderType'>>): StringKey | null {
  switch (orderTypeOf(order)) {
    case 'SCHEDULED':
      return 'order.type.SCHEDULED';
    case 'BULK':
      return 'order.type.BULK';
    default:
      return null;
  }
}

/** The status line key: "Scheduled" while upcoming, otherwise the kitchen status. */
export function statusKey(order: Scheduled): StringKey {
  return isUpcoming(order) ? 'tracker.status.UPCOMING' : (`tracker.status.${order.status}` as StringKey);
}

const DAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/** "12:30 PM" today, "Tue 16 Dec, 12:30 PM" on any other IST day. */
export function slotLabel(at: Date, now: Date = new Date()): string {
  const time = formatIstTime(at);
  if (istDateKey(at) === istDateKey(now)) return time;
  const d = new Date(at.getTime() + 330 * 60_000);
  return `${DAYS[d.getUTCDay()]} ${d.getUTCDate()} ${MONTHS[d.getUTCMonth()]}, ${time}`;
}

/** The scheduled slot label, or null without a slot. */
export function scheduledSlotLabel(order: Scheduled, now: Date = new Date()): string | null {
  const at = parseIst(order.scheduledFor ?? null);
  return at ? slotLabel(at, now) : null;
}

/** When the kitchen starts an upcoming order, or null when it is not upcoming / the server did not say. */
export function prepStartLabel(order: Scheduled, now: Date = new Date()): string | null {
  if (!isUpcoming(order)) return null;
  const at = parseIst(order.prepStartAt ?? null);
  return at ? slotLabel(at, now) : null;
}

/** ETA and live progress are for orders the kitchen is cooking: never for one it holds for later. */
export const showsLiveEta = (order: Scheduled): boolean => !isUpcoming(order);

/** The backend takes a pre-order only for a future time within the next 7 days (else a 422). */
export const MAX_SCHEDULE_DAYS = 7;

/**
 * False when a picked pre-order slot can no longer be sent: it passed while the cart sat open, or it lies past
 * the backend's 7-day window. No slot (ASAP / "in N minutes") is always fine.
 */
export function slotInWindow(at: string | null | undefined, now: Date = new Date()): boolean {
  if (!at) return true;
  const when = parseIst(at);
  if (!when) return false;
  return when.getTime() > now.getTime() && when.getTime() <= now.getTime() + MAX_SCHEDULE_DAYS * 86_400_000;
}
