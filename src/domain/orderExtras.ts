import {
  GRACE_ADDON_SECONDS,
  SUPPORT_WINDOW_HOURS,
  trackPagePath,
  type Category,
  type CustomerOrder,
  type MenuItem,
  type SupportIssue,
  type SupportStatus,
  type SupportTicket,
} from '@/api/types';
import { availabilityOf, isOrderable } from './availability';
import { parseIst } from './time';

/* ── 3-minute grace add-on ───────────────────────────────────────────────── */

/** Seconds left to add items to a just-placed order; 0 once the window closed or the kitchen moved on. */
export function graceSecondsLeft(
  order: Pick<CustomerOrder, 'status' | 'createdAtIst' | 'addonWindowEndsAtIst'>,
  now: Date,
): number {
  if (order.status !== 'NEW' && order.status !== 'PREPARING') return 0;
  const explicit = parseIst(order.addonWindowEndsAtIst);
  const created = parseIst(order.createdAtIst);
  const end = explicit ?? (created ? new Date(created.getTime() + GRACE_ADDON_SECONDS * 1000) : null);
  if (!end) return 0;
  const left = Math.floor((end.getTime() - now.getTime()) / 1000);
  return Math.min(GRACE_ADDON_SECONDS, Math.max(0, left));
}

export const showGraceAddon = (order: Parameters<typeof graceSecondsLeft>[0], now: Date): boolean =>
  graceSecondsLeft(order, now) > 0;

/* ── Pickup arrival signal ───────────────────────────────────────────────── */

export function showArrivalSignal(order: Pick<CustomerOrder, 'fulfillmentType' | 'status'>): boolean {
  return order.fulfillmentType === 'SELF_PICKUP' && (order.status === 'NEW' || order.status === 'PREPARING' || order.status === 'READY');
}

/* ── Share live tracking ─────────────────────────────────────────────────── */

/** `<server>/track/<token>` — null when the server issued no share token. */
export function shareTrackUrl(baseUrl: string, token: string | null | undefined): string | null {
  const t = (token ?? '').trim();
  if (!t || !/^[A-Za-z0-9_-]{8,128}$/.test(t)) return null;
  return `${baseUrl.replace(/\/+$/, '')}${trackPagePath(t)}`;
}

export function shareTrackMessage(order: Pick<CustomerOrder, 'tokenNumber'>, url: string): string {
  return `Track my Sandos order ${order.tokenNumber} live: ${url}`;
}

/* ── Trust & recovery badges ─────────────────────────────────────────────── */

export const showSealBadge = (order: Pick<CustomerOrder, 'sealVerified' | 'status'>): boolean =>
  order.sealVerified === true && order.status !== 'CANCELLED';

export const showDoorstepPhoto = (order: Pick<CustomerOrder, 'status' | 'doorstepPhotoUrl' | 'fulfillmentType'>): boolean =>
  order.status === 'COMPLETED' && order.fulfillmentType === 'DELIVERY' && !!order.doorstepPhotoUrl?.trim();

export const showDelayApology = (order: Pick<CustomerOrder, 'delayApologySentAt'>): boolean => !!order.delayApologySentAt;

/** Quick chat stays open on any active order (not completed / cancelled). */
export const chatOpen = (order: Pick<CustomerOrder, 'status'>): boolean =>
  order.status !== 'COMPLETED' && order.status !== 'CANCELLED';

export const CHAT_PRESETS = ['Please leave with security', 'Coming down in 2 mins', 'Extra napkins please'] as const;

/** Trims, collapses whitespace, caps at the server limit. Empty → null. */
export function cleanChat(text: string, max = 120): string | null {
  const t = text.replace(/\s+/g, ' ').trim().slice(0, max);
  return t.length ? t : null;
}

/* ── Self-service support (2-hour window) ────────────────────────────────── */

/** Support opens on a completed order for 2 hours after completion (falls back to its last update). */
export function supportOpen(order: Pick<CustomerOrder, 'status' | 'completedAtIst' | 'updatedAtIst'>, now: Date): boolean {
  if (order.status !== 'COMPLETED') return false;
  const done = parseIst(order.completedAtIst) ?? parseIst(order.updatedAtIst);
  if (!done) return false;
  const age = now.getTime() - done.getTime();
  return age >= 0 && age <= SUPPORT_WINDOW_HOURS * 3_600_000;
}

export const SUPPORT_ISSUES: { issue: SupportIssue; label: string }[] = [
  { issue: 'MISSING', label: 'Missing' },
  { issue: 'SPILLED', label: 'Spilled' },
  { issue: 'WRONG_ITEM', label: 'Wrong Item' },
  { issue: 'COLD', label: 'Cold' },
];

const STATUS_LINE: Record<SupportStatus, string> = {
  OPEN: 'Received — the kitchen is reviewing it',
  IN_REVIEW: 'The kitchen is looking into it',
  RESOLVED: 'Resolved',
  REJECTED: 'Closed after review',
};

/** The server's resolution text when present ("₹149 credited to your Sandos Wallet"), else a status line. */
export function ticketLine(t: Pick<SupportTicket, 'status' | 'resolution' | 'creditAmount'>): string {
  const r = t.resolution?.trim();
  if (r) return r;
  if (t.status === 'RESOLVED' && typeof t.creditAmount === 'number' && t.creditAmount > 0) {
    return `₹${Math.round(t.creditAmount)} credited to your Sandos Wallet`;
  }
  return STATUS_LINE[t.status];
}

/* ── Private dish feedback ───────────────────────────────────────────────── */

export const DISH_FEEDBACK_TAGS = ['Too Spicy', 'Soggy', 'Loved It', 'Great Portion'] as const;

/* ── Grace add-on picks ──────────────────────────────────────────────────── */

/**
 * Quick add-ons for the "Forgot something?" sheet: dishes that need no option
 * choice and are orderable right now, cheapest first (drinks & sides float up).
 */
export function addonCandidates(
  items: MenuItem[],
  categoriesById: Map<number, Category>,
  istHour: number,
  limit = 8,
): MenuItem[] {
  return items
    .filter((i) => !i.memberTier && !i.modifierGroups.some((g) => g.isRequired || g.minSelect > 0))
    .filter((i) => isOrderable(availabilityOf(i, categoriesById.get(i.categoryId), istHour)))
    .sort((a, b) => a.price - b.price || a.name.localeCompare(b.name))
    .slice(0, limit);
}

/** Picked quantities → add-on lines (no options, no KOT tag). */
export function addonLines(picks: Record<number, number>): { menuItemId: number; quantity: number; optionIds: number[]; tag: string }[] {
  return Object.entries(picks)
    .map(([id, q]) => ({ menuItemId: Number(id), quantity: Math.max(0, Math.floor(q)), optionIds: [], tag: '' }))
    .filter((l) => l.quantity > 0);
}

/** "2:41" for the grace pill. */
export const graceLabel = (seconds: number): string => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
