import type { Offer, OfferEligibility } from '@/api/types';
import { formatINR } from '@/lib/format';
import { formatHour, isWithinHours, parseHHMM } from './time';

/** Only promos valid on the app (ALL + APP channels) are ever shown. */
export function visibleOffers(offers: Offer[]): Offer[] {
  return offers.filter((o) => o.isActive && (o.channel === 'ALL' || o.channel === 'APP'));
}

export const isAppExclusive = (offer: Pick<Offer, 'channel'>): boolean => offer.channel === 'APP';

export function offerBadge(offer: Pick<Offer, 'channel'>): 'APP EXCLUSIVE' | null {
  return isAppExclusive(offer) ? 'APP EXCLUSIVE' : null;
}

/** "40% OFF up to ₹100" / "FLAT ₹75 OFF" */
export function offerHeadline(offer: Offer): string {
  if (offer.discountType === 'PERCENT') {
    const cap = offer.maxDiscount ? ` up to ${formatINR(offer.maxDiscount)}` : '';
    return `${offer.discountValue}% OFF${cap}`;
  }
  return `FLAT ${formatINR(offer.discountValue)} OFF`;
}

export function offerCondition(offer: Offer): string {
  const parts: string[] = [];
  if (offer.minOrderAmount > 0) parts.push(`Above ${formatINR(offer.minOrderAmount)}`);
  const hh = happyHourLabel(offer);
  if (hh) parts.push(hh);
  return parts.join(' · ');
}

export function happyHourLabel(offer: Offer): string | null {
  const start = parseHHMM(offer.happyHourStart);
  const end = parseHHMM(offer.happyHourEnd);
  if (start === null || end === null) return null;
  return `Happy hour ${formatHour(start)}–${formatHour(end)}`;
}

export function isHappyHourLive(offer: Offer, istHour: number): boolean {
  const start = parseHHMM(offer.happyHourStart);
  const end = parseHHMM(offer.happyHourEnd);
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
export function buildWallet(offers: Offer[], eligibility: OfferEligibility[] | undefined): WalletEntry[] {
  const byCode = new Map((eligibility ?? []).map((e) => [e.code.toUpperCase(), e]));
  const rows = visibleOffers(offers).map<WalletEntry>((offer) => {
    const e = byCode.get(offer.code.toUpperCase());
    const eligible = e ? e.eligible : false;
    return {
      offer,
      eligibility: e,
      eligible,
      lockedReason: eligible ? null : e?.reason ?? (e ? 'Not applicable to this cart' : 'Add items to check eligibility'),
      badge: offerBadge(offer),
    };
  });
  return rows.sort((a, b) => {
    if (a.eligible !== b.eligible) return a.eligible ? -1 : 1;
    return (b.eligibility?.estimatedDiscount ?? 0) - (a.eligibility?.estimatedDiscount ?? 0);
  });
}
