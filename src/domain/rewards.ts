import { REFERRAL_CODE_REGEX, type LoyaltyTransaction, type LoyaltyTransactionKind } from '@/api/types';

export const KIND_LABEL: Record<LoyaltyTransactionKind, string> = {
  EARN: 'Earned on order',
  REDEEM: 'Redeemed at checkout',
  CANCEL_REVERSAL: 'Reversed — order cancelled',
  REFERRAL_BONUS: 'Referral bonus',
  ADMIN_ADJUST: 'Adjusted by Sandos',
};

/** "+50" / "-20" / "0" — always signed, so the ledger reads at a glance. */
export function signedPoints(points: number): string {
  const n = Math.round(points);
  if (n > 0) return `+${n}`;
  if (n < 0) return `-${Math.abs(n)}`;
  return '0';
}

export function pointsTone(points: number): 'veg' | 'muted' {
  return points > 0 ? 'veg' : 'muted';
}

/** Trims, upper-cases and inserts the dash: "sandos ab12cd" → "SANDOS-AB12CD". */
export function normaliseReferralCode(input: string): string {
  const raw = input.trim().toUpperCase().replace(/[\s_]+/g, '-');
  const m = /^SANDOS-?([A-Z0-9]{6})$/.exec(raw);
  return m ? `SANDOS-${m[1]}` : raw;
}

export type ReferralCheck = { ok: true; code: string } | { ok: false; error: string };

export function validateReferralCode(input: string, ownCode?: string | null): ReferralCheck {
  const code = normaliseReferralCode(input);
  if (!code) return { ok: false, error: 'Enter a referral code' };
  if (!REFERRAL_CODE_REGEX.test(code)) return { ok: false, error: 'Codes look like SANDOS-AB12CD' };
  if (ownCode && code === ownCode.toUpperCase()) return { ok: false, error: 'That’s your own code — share it with a friend instead' };
  return { ok: true, code };
}

export function referralShareMessage(code: string, bonus: number): string {
  return `I order my sandos direct on the Sandos app — ₹0 platform fee. Use my code ${code} and we both get ${bonus} bonus points on your first delivered order.`;
}

export function pointValueLine(pointValueInr: number): string {
  const v = Number.isFinite(pointValueInr) && pointValueInr > 0 ? pointValueInr : 1;
  return v === 1 ? '₹1 = 1 pt' : `1 pt = ₹${v}`;
}

/** Newest first; ties by id so the running balance column stays monotonic. */
export function sortLedger(list: LoyaltyTransaction[]): LoyaltyTransaction[] {
  return [...list].sort((a, b) => (a.createdAtIst < b.createdAtIst ? 1 : a.createdAtIst > b.createdAtIst ? -1 : b.id - a.id));
}
