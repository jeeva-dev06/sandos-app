import { GROUP_CODE_REGEX, type GroupCart, type GroupLine, type GroupMember, type GroupSplitShare } from '@/api/types';

/** "k7q 2xm" → "K7Q2XM"; anything else → null. */
export function normaliseGroupCode(input: string): string | null {
  const code = input.replace(/[\s-]+/g, '').toUpperCase();
  return GROUP_CODE_REGEX.test(code) ? code : null;
}

export const memberSubtotal = (lines: Pick<GroupLine, 'lineTotal'>[]): number =>
  Math.round(lines.reduce((n, l) => n + l.lineTotal, 0) * 100) / 100;

export type BudgetCheck = { ok: true; left: number | null } | { ok: false; over: number };

/** Whether a member's picks (after a change) still fit the host's per-person budget. */
export function checkBudget(budget: number | null | undefined, subtotal: number): BudgetCheck {
  if (budget === null || budget === undefined || !(budget > 0)) return { ok: true, left: null };
  const left = Math.round((budget - subtotal) * 100) / 100;
  return left >= 0 ? { ok: true, left } : { ok: false, over: -left };
}

/** 0–1 fill of the budget bar (1 = at or over cap). */
export const budgetFraction = (budget: number | null | undefined, subtotal: number): number =>
  budget && budget > 0 ? Math.min(1, Math.max(0, subtotal / budget)) : 0;

export const isHostMember = (cart: Pick<GroupCart, 'members'>, memberId: number | null | undefined): boolean =>
  cart.members.some((m) => m.id === memberId && m.isHost);

/** Host may check out once the group is open and at least one member has picked something. */
export function canCheckoutGroup(cart: Pick<GroupCart, 'status' | 'members'>, memberId: number | null | undefined): boolean {
  return cart.status === 'OPEN' && isHostMember(cart, memberId) && cart.members.some((m) => m.items.length > 0);
}

/** Members with picks, host first, then by name. */
export function membersWithPicks(cart: Pick<GroupCart, 'members'>): GroupMember[] {
  return cart.members
    .filter((m) => m.items.length > 0)
    .sort((a, b) => (a.isHost === b.isHost ? a.name.localeCompare(b.name) : a.isHost ? -1 : 1));
}

/** KOT label for a member's line, e.g. "For Priya" (fits the 40-char app tag limit). */
export const groupTag = (name: string): string => `For ${name.trim().split(/\s+/)[0] ?? 'Guest'}`.slice(0, 40);

export function groupInviteMessage(code: string, hostName: string, budget: number | null | undefined): string {
  const cap = budget && budget > 0 ? ` Budget ₹${Math.round(budget)} each.` : '';
  return `${hostName.trim() || 'A friend'} started a Sandos group order. Join with code ${code} in the Sandos app.${cap}`;
}

/** "Priya ₹249 · Arun ₹180" plus a UPI-friendly total, for WhatsApp / UPI split share. */
export function splitShareMessage(token: string, split: GroupSplitShare[]): string {
  const lines = split.map((s) => `• ${s.name}: ₹${Math.round(s.amount)}`);
  const total = Math.round(split.reduce((n, s) => n + s.amount, 0));
  return [`Sandos group order ${token} — split`, ...lines, `Total ₹${total}`].join('\n');
}

/** Rounds shares to whole rupees and fixes drift on the largest share so the parts sum to the total. */
export function roundedSplit(split: GroupSplitShare[], total: number): GroupSplitShare[] {
  if (!split.length) return split;
  const rounded = split.map((s) => ({ ...s, amount: Math.round(s.amount) }));
  const drift = Math.round(total) - rounded.reduce((n, s) => n + s.amount, 0);
  if (drift) {
    const i = rounded.reduce((best, s, idx, arr) => (s.amount > (arr[best]?.amount ?? -1) ? idx : best), 0);
    const row = rounded[i];
    if (row) rounded[i] = { ...row, amount: row.amount + drift };
  }
  return rounded;
}
