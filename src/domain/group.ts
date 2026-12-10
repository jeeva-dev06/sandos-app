import {
  GROUP_CODE_REGEX,
  GROUP_MAX_QTY,
  type GroupItemBody,
  type GroupCart,
  type GroupCartLine,
  type GroupCartTotals,
  type GroupParticipant,
  type GroupSplitShare,
} from '@/api/types';
import { formatINR } from '@/lib/format';
import { normaliseTag, type CartLine } from './cart';

/**
 * "snd 7k2qxm" / "7K2QXM" / "SND-7K2QXM" → "SND-7K2QXM"; anything else → null.
 * Codes are "SND-" + 6 characters of the referral alphabet (no 0/O/1/I/L).
 */
export function normaliseGroupCode(input: string): string | null {
  const raw = input.replace(/[\s_-]+/g, '').toUpperCase();
  const body = raw.startsWith('SND') && raw.length === 9 ? raw.slice(3) : raw;
  const code = `SND-${body}`;
  return GROUP_CODE_REGEX.test(code) ? code : null;
}

/** The server's "same person" rule: whitespace collapsed, case-insensitive. */
export const samePerson = (a: string, b: string): boolean =>
  a.split(/\s+/).filter(Boolean).join(' ').toLowerCase() === b.split(/\s+/).filter(Boolean).join(' ').toLowerCase();

export const participantFor = (cart: Pick<GroupCart, 'participants'>, name: string): GroupParticipant | null =>
  cart.participants.find((p) => samePerson(p.participantName, name)) ?? null;

export type BudgetCheck = { ok: true; left: number | null } | { ok: false; over: number };

/**
 * Whether adding `addTotal` keeps a participant inside the per-person cap.
 * The server enforces the same rule on every add (400 with the rupees left).
 */
export function checkBudget(cap: number | null | undefined, itemsTotal: number, addTotal = 0): BudgetCheck {
  if (cap === null || cap === undefined || !(cap > 0)) return { ok: true, left: null };
  const left = Math.round((cap - itemsTotal - addTotal) * 100) / 100;
  return left >= 0 ? { ok: true, left } : { ok: false, over: -left };
}

/** 0–1 fill of the budget bar (1 = at or over cap). */
export const budgetFraction = (cap: number | null | undefined, itemsTotal: number): number =>
  cap && cap > 0 ? Math.min(1, Math.max(0, itemsTotal / cap)) : 0;

export const hasPicks = (cart: Pick<GroupCart, 'participants'>): boolean =>
  cart.participants.some((p) => p.items.length > 0);

/** Only the signed-in host (`isHost`) checks out, once the cart is OPEN and has at least one line. */
export const canCheckoutGroup = (cart: Pick<GroupCart, 'status' | 'isHost' | 'participants'>): boolean =>
  cart.status === 'OPEN' && cart.isHost && hasPicks(cart);

/** Totals when the server could price the cart; null when empty or a dish sold out meanwhile. */
export const groupTotals = (cart: Pick<GroupCart, 'totals'>): GroupCartTotals | null =>
  cart.totals && !('error' in cart.totals) ? cart.totals : null;

export const groupTotalsError = (cart: Pick<GroupCart, 'totals'>): string | null =>
  cart.totals && 'error' in cart.totals ? String(cart.totals.error) : null;

/**
 * Lines this device may remove: every line for the host; otherwise the lines
 * whose edit key it holds (POST …/items returned it).
 */
export function removableLineIds(cart: Pick<GroupCart, 'isHost' | 'participants'>, editKeys: Record<number, string>): Set<number> {
  const ids = new Set<number>();
  for (const p of cart.participants) for (const l of p.items) if (cart.isHost || editKeys[l.id]) ids.add(l.id);
  return ids;
}

export const lineLabel = (l: Pick<GroupCartLine, 'name' | 'quantity'>): string => `${l.quantity} × ${l.name ?? 'Dish'}`;

export function groupInviteMessage(code: string, hostName: string, cap: number | null | undefined): string {
  const budget = cap && cap > 0 ? ` Budget ${formatINR(cap)} each.` : '';
  return `${hostName.trim() || 'A friend'} started a Sandos group order. Join with code ${code} in the Sandos app.${budget}`;
}

/**
 * "• Priya: ₹249.60" lines from the server's `splitSummary`, whose shares add
 * up to the grand total to the paisa — so the app shows them as they are.
 */
export function splitShareMessage(token: string, split: GroupSplitShare[]): string {
  const lines = split.map((s) => `• ${s.participantName}: ${formatINR(s.totalOwed)}`);
  const total = Math.round(split.reduce((n, s) => n + s.totalOwed, 0) * 100) / 100;
  return [`Sandos group order ${token} — split`, ...lines, `Total ${formatINR(total)}`].join('\n');
}

/** `GroupItemIn.note` limit. */
export const GROUP_NOTE_MAX = 120;

/**
 * Cart lines → `GroupItemIn` bodies, one POST each. A group line is one dish
 * (numeric id, 1–20, option ids, a note); combos have no group form, so they
 * are reported as skipped and stay in the cart.
 */
export function groupItemsFromCart(
  lines: Pick<CartLine, 'isCombo' | 'menuItemId' | 'quantity' | 'modifiers' | 'itemTag'>[],
  participantName: string,
): { bodies: GroupItemBody[]; skipped: number } {
  const name = participantName.trim().slice(0, 60);
  const bodies: GroupItemBody[] = [];
  let skipped = 0;
  for (const l of lines) {
    const menuItemId = l.menuItemId;
    if (l.isCombo || !menuItemId || !(menuItemId > 0)) {
      skipped += 1;
      continue;
    }
    const note = (normaliseTag(l.itemTag) ?? '').slice(0, GROUP_NOTE_MAX);
    bodies.push({
      participantName: name,
      menuItemId,
      quantity: Math.min(GROUP_MAX_QTY, Math.max(1, Math.floor(l.quantity))),
      optionIds: [...new Set(l.modifiers.map((m) => m.optionId))],
      ...(note ? { note } : {}),
    });
  }
  return { bodies, skipped };
}
