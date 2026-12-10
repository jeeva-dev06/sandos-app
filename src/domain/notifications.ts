import type { CustomerNotification, PushData } from '@/api/types';
import { istDateKey } from './time';

/** Order id carried by a push payload or inbox row (number or numeric string), else null. */
export function orderIdFromPush(data: PushData | Record<string, unknown> | null | undefined): number | null {
  const raw = (data as { orderId?: unknown } | null | undefined)?.orderId;
  const n = typeof raw === 'number' ? raw : typeof raw === 'string' && /^\d{1,10}$/.test(raw.trim()) ? Number(raw) : NaN;
  return Number.isInteger(n) && n > 0 && n <= 2_147_483_647 ? n : null;
}

/** Where a tapped push should land: the live tracker for its order, else nowhere. */
export function trackerHrefForPush(data: PushData | Record<string, unknown> | null | undefined): `/tracker/${number}` | null {
  const id = orderIdFromPush(data);
  return id === null ? null : `/tracker/${id}`;
}

/** App routes a push or inbox row may open. Anything else in `data.route` is ignored. */
const SAFE_ROUTE = /^\/(?:tracker\/\d{1,10}|rewards|wallet|pass|notifications|orders)$/;

/**
 * Server routes (backend 11429a2) that name a screen by another path:
 * plan activation → "/subscriptions", a new flash drop → "/flash-drops"
 * (shown on Home), a support note → "/support" (the order's tracker, when
 * the payload names the order; else Orders).
 */
const SERVER_ROUTE_ALIAS: Record<string, string> = {
  '/subscriptions': '/pass',
  '/flash-drops': '/',
  '/support': '/orders',
};

export function safeRoute(route: unknown): string | null {
  if (typeof route !== 'string') return null;
  const r = route.trim();
  if (SAFE_ROUTE.test(r)) return r;
  return SERVER_ROUTE_ALIAS[r] ?? null;
}

/** Tracker for order rows, else the server's `data.route` if it is one of ours. */
export function notificationHref(n: Pick<CustomerNotification, 'type' | 'orderId' | 'data'>): string | null {
  if (n.type === 'ORDER_STATUS') {
    const href = trackerHrefForPush({ orderId: n.orderId ?? n.data?.orderId ?? undefined });
    if (href) return href;
  }
  return safeRoute(n.data?.route);
}

export interface NotificationGroup {
  title: 'Today' | 'Earlier';
  items: CustomerNotification[];
}

/** IST calendar day "YYYY-MM-DD" of an `…AtIst` stamp (offset or naive IST). */
function istDay(stamp: string): string | null {
  const m = /^(\d{4}-\d{2}-\d{2})/.exec(stamp);
  if (!m) return null;
  if (!/[zZ]|[+-]\d{2}:?\d{2}$/.test(stamp)) return m[1] as string;
  const d = new Date(stamp);
  return Number.isNaN(d.getTime()) ? (m[1] as string) : istDateKey(d);
}

/** Newest first, split into Today / Earlier by the IST calendar day. Empty groups are dropped. */
export function groupNotifications(list: CustomerNotification[], now: Date = new Date()): NotificationGroup[] {
  const today = istDateKey(now);
  const sorted = [...list].sort((a, b) => (a.createdAtIst < b.createdAtIst ? 1 : a.createdAtIst > b.createdAtIst ? -1 : b.id - a.id));
  const groups: NotificationGroup[] = [
    { title: 'Today', items: sorted.filter((n) => istDay(n.createdAtIst) === today) },
    { title: 'Earlier', items: sorted.filter((n) => istDay(n.createdAtIst) !== today) },
  ];
  return groups.filter((g) => g.items.length > 0);
}

/** Badge text: hidden at 0, capped at "9+". */
export function badgeLabel(unread: number): string | null {
  if (!Number.isFinite(unread) || unread <= 0) return null;
  return unread > 9 ? '9+' : String(Math.floor(unread));
}

/** Where a tapped / foreground push should open: its order's tracker, else a safe `data.route`. */
export function pushHref(data: PushData | Record<string, unknown> | null | undefined): string | null {
  return trackerHrefForPush(data) ?? safeRoute((data as { route?: unknown } | null | undefined)?.route);
}
