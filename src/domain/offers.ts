import type { Offer, OfferEligibility } from '@/api/types';
import { formatINR } from '@/lib/format';
import { formatHour, isWithinHours, parseHHMM } from './time';
import { tEn, type Tr } from '@/i18n/translate';

/** Only promos valid on the app (ALL + APP channels) are ever shown. */
export function visibleOffers(offers: Offer[]): Offer[] {
  return offers.filter((o) => o.isActive && (o.channel === 'ALL' || o.channel === 'APP'));
}

export const isAppExclusive = (offer: Pick<Offer, 'channel'>): boolean => offer.channel === 'APP';

export function offerBadge(offer: Pick<Offer, 'channel'>): 'APP EXCLUSIVE' | null {
  return isAppExclusive(offer) ? 'APP EXCLUSIVE' : null;
}

/** "40% OFF up to ₹100" / "FLAT ₹75 OFF" */
export function offerHeadline(offer: Offer, tr: Tr = tEn): string {
  if (offer.discountType === 'PERCENT') {
    return offer.maxDiscount
      ? tr('offer.percentCap', { n: offer.discountValue, amount: formatINR(offer.maxDiscount) })
      : tr('offer.percent', { n: offer.discountValue });
  }
  return tr('offer.flat', { amount: formatINR(offer.discountValue) });
}

export function offerCondition(offer: Offer, tr: Tr = tEn): string {
  const parts: string[] = [];
  if (offer.minOrderAmount > 0) parts.push(tr('offer.above', { amount: formatINR(offer.minOrderAmount) }));
  const hh = happyHourLabel(offer, tr);
  if (hh) parts.push(hh);
  return parts.join(' · ');
}

/** Happy-hour bounds are IST hours (0–23); tolerate a legacy "HH:MM" string. */
export function hourOf(value: number | string | null | undefined): number | null {
  if (typeof value === 'number') return Number.isFinite(value) && value >= 0 && value <= 24 ? value : null;
  return parseHHMM(value);
}

export function happyHourLabel(offer: Offer, tr: Tr = tEn): string | null {
  const start = hourOf(offer.happyHourStart);
  const end = hourOf(offer.happyHourEnd);
  if (start === null || end === null) return null;
  return tr('offer.happyHour', { from: formatHour(start), to: formatHour(end) });
}

export function isHappyHourLive(offer: Offer, istHour: number): boolean {
  const start = hourOf(offer.happyHourStart);
  const end = hourOf(offer.happyHourEnd);
  return isWithinHours(start, end, istHour);
}

export interface WalletEntry {
  offer: Offer;
  eligibility: OfferEligibility | undefined;
  eligible: boolean;
  lockedReason: string | null;
  badge: 'APP EXCLUSIVE' | null;
}

/**
 * Coupon wallet rows: eligible offers first (largest saving first), then
 * locked offers with the server's exact reason.
 */
export function buildWallet(offers: Offer[], eligibility: OfferEligibility[] | undefined, tr: Tr = tEn): WalletEntry[] {
  const byCode = new Map((eligibility ?? []).map((e) => [e.code.toUpperCase(), e]));
  const rows = visibleOffers(offers).map<WalletEntry>((offer) => {
    const e = byCode.get(offer.code.toUpperCase());
    const eligible = e ? e.eligible : false;
    return {
      offer,
      eligibility: e,
      eligible,
      lockedReason: eligible ? null : e?.reason ?? (e ? tr('offer.notApplicable') : tr('offer.addItems')),
      badge: offerBadge(offer),
    };
  });
  return rows.sort((a, b) => {
    if (a.eligible !== b.eligible) return a.eligible ? -1 : 1;
    return (b.eligibility?.estimatedDiscount ?? 0) - (a.eligibility?.estimatedDiscount ?? 0);
  });
}
