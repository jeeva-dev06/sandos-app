import {
  GRACE_ADDON_MAX,
  GRACE_ADDON_SECONDS,
  MESSAGE_MAX_LEN,
  SUPPORT_WINDOW_HOURS,
  WHOLE_ORDER,
  trackPagePath,
  type Category,
  type CustomerOrder,
  type MenuItem,
  type SupportIssue,
  type SupportStatus,
  type SupportTicket,
  type WalletTransaction,
} from '@/api/types';
import { availabilityOf, isOrderable } from './availability';
import { parseIst } from './time';
import { tEn, type StringKey, type Tr } from '@/i18n/translate';

/* ── 3-minute grace add-on ───────────────────────────────────────────────── */

/**
 * Seconds left to add items to a just-placed order; 0 once the window closed,
 * the kitchen moved on, or the server says no (`canAddItems` false: paid,
 * or GRACE_ADDON_MAX add-ons already made).
 */
export function graceSecondsLeft(
  order: Pick<CustomerOrder, 'status' | 'createdAtIst' | 'addonWindowEndsAtIst' | 'canAddItems' | 'addonCount'>,
  now: Date,
): number {
  if (order.status !== 'NEW' && order.status !== 'PREPARING') return 0;
  if (order.canAddItems === false || (order.addonCount ?? 0) >= GRACE_ADDON_MAX) return 0;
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

/** The server takes signals for SELF_PICKUP / TAKEAWAY orders still NEW, PREPARING or READY (409 otherwise). */
export function showArrivalSignal(order: Pick<CustomerOrder, 'fulfillmentType' | 'status'>): boolean {
  const pickup = order.fulfillmentType === 'SELF_PICKUP' || (order.fulfillmentType as string) === 'TAKEAWAY';
  return pickup && (order.status === 'NEW' || order.status === 'PREPARING' || order.status === 'READY');
}

/* ── Share live tracking ─────────────────────────────────────────────────── */

/**
 * `<server>/track/<token>` from the order's `shareTrackToken` (≥ 24 url-safe
 * chars) — null when the server issued none. Built from the token rather than
 * trusting `shareTrackUrl`, so the link can only ever point at the app's own server.
 */
export function shareTrackUrl(baseUrl: string, token: string | null | undefined): string | null {
  const t = (token ?? '').trim();
  if (!t || !/^[A-Za-z0-9_-]{24,128}$/.test(t)) return null;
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

/**
 * The delay monitor's apology for this order: the APOLOGY_CREDIT wallet row
 * with its orderId (the customer order itself carries no apology field).
 * Null when there was none — or the branch apologises without a credit.
 */
export function delayApologyFor(orderId: number, txs: readonly WalletTransaction[] | null | undefined): WalletTransaction | null {
  return (txs ?? []).find((t) => t.type === 'APOLOGY_CREDIT' && t.orderId === orderId && t.amountDelta > 0) ?? null;
}

/** Quick chat stays open on any active order (the server refuses new messages once COMPLETED). */
export const chatOpen = (order: Pick<CustomerOrder, 'status'>): boolean =>
  order.status !== 'COMPLETED' && order.status !== 'CANCELLED';

/** Fallback one-tap phrases; GET …/messages sends the server's own `presets`. */
export const CHAT_PRESETS = ['Please add extra napkins', 'Running 5 minutes late', 'Ring the bell, please'] as const;

/** Trims, collapses whitespace (as the server does), caps at 240. Empty → null. */
export function cleanChat(text: string, max = MESSAGE_MAX_LEN): string | null {
  const t = text.replace(/\s+/g, ' ').trim().slice(0, max);
  return t.length ? t : null;
}

/* ── Self-service support (2-hour window) ────────────────────────────────── */

/**
 * Support opens on a completed order for 2 hours after completion. The
 * customer order carries no completion time, so its last update stands in;
 * the server checks the real `completed_at` (409 after the window).
 */
export function supportOpen(order: Pick<CustomerOrder, 'status' | 'updatedAtIst'>, now: Date): boolean {
  if (order.status !== 'COMPLETED') return false;
  const done = parseIst(order.updatedAtIst);
  if (!done) return false;
  const age = now.getTime() - done.getTime();
  return age >= 0 && age <= SUPPORT_WINDOW_HOURS * 3_600_000;
}

export const SUPPORT_ISSUES: { issue: SupportIssue; label: string }[] = [
  { issue: 'MISSING', label: 'Missing' },
  { issue: 'SPILLED', label: 'Spilled' },
  { issue: 'WRONG_ITEM', label: 'Wrong Item' },
  { issue: 'COLD', label: 'Cold' },
  { issue: 'OTHER', label: 'Other' },
];

/** The dishes a ticket may name: each line of the order, then "Whole order" (server-matched, case-insensitive). */
export function supportTargets(order: Pick<CustomerOrder, 'items'>): string[] {
  const names = order.items.map((l) => l.name.trim()).filter(Boolean);
  return [...new Set(names), WHOLE_ORDER];
}

const STATUS_LINE: Record<SupportStatus, StringKey> = {
  OPEN: 'ticket.OPEN',
  RESOLVED_WALLET: 'ticket.RESOLVED_WALLET',
  RESOLVED_NOTE: 'ticket.RESOLVED_NOTE',
  REJECTED: 'ticket.REJECTED',
};

/** "₹90.00 credited to your Sandos Wallet" for a wallet refund; else the kitchen's note, else a status line. */
export function ticketLine(t: Pick<SupportTicket, 'status' | 'resolutionNote' | 'refundAmount'>, tr: Tr = tEn): string {
  if (t.status === 'RESOLVED_WALLET' && typeof t.refundAmount === 'number' && t.refundAmount > 0) {
    return tr('ticket.credited', { amount: `₹${t.refundAmount.toFixed(2)}` });
  }
  const note = t.resolutionNote?.trim();
  if (note && t.status !== 'OPEN') return note;
  return tr(STATUS_LINE[t.status]);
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
    .filter((i) => (i.minLoyaltyTier ?? 'BRONZE') === 'BRONZE' && !i.modifierGroups.some((g) => g.isRequired || g.minSelect > 0))
    .filter((i) => isOrderable(availabilityOf(i, categoriesById.get(i.categoryId), istHour)))
    .sort((a, b) => a.price - b.price || a.name.localeCompare(b.name))
    .slice(0, limit);
}

/** Picked quantities → `AddonIn.items` (no options, no KOT tag). */
export function addonLines(picks: Record<number, number>): { menuItemId: number; quantity: number; optionIds: number[]; tag: string }[] {
  return Object.entries(picks)
    .map(([id, q]) => ({ menuItemId: Number(id), quantity: Math.max(0, Math.floor(q)), optionIds: [], tag: '' }))
    .filter((l) => l.quantity > 0);
}

/** "2:41" for the grace pill. */
export const graceLabel = (seconds: number): string => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
