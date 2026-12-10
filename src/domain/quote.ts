import type { CustomerOrder, FulfillmentType, QuoteResponse, StoreBranch } from '@/api/types';
import { formatINR } from '@/lib/format';

export interface BillRow {
  key: string;
  label: string;
  amount: number;
  /** `discount` rows render in green with a minus sign. */
  kind: 'charge' | 'discount' | 'free' | 'tax' | 'total';
  /** Struck-through original value (e.g. waived delivery fee). */
  strikeAmount?: number;
}

type BillSource = Pick<
  QuoteResponse,
  | 'subtotal'
  | 'comboDiscount'
  | 'offerDiscount'
  | 'loyaltyDiscount'
  | 'deliveryFee'
  | 'packagingFee'
  | 'cgst'
  | 'sgst'
  | 'grandTotal'
> &
  Partial<Pick<QuoteResponse, 'mealPackDiscount' | 'walletAmountUsed' | 'amountPayable'>> & {
    appliedOfferCode?: string | null;
  };

/**
 * Transparent bill — every number comes straight from the server quote (or
 * the persisted order); the client never re-computes taxes or totals.
 */
export function buildBillRows(
  src: BillSource,
  fulfillment: FulfillmentType,
  store?: Pick<StoreBranch, 'deliveryFee'> | null,
): BillRow[] {
  const rows: BillRow[] = [{ key: 'subtotal', label: 'Item Total', amount: src.subtotal, kind: 'charge' }];
  if (src.comboDiscount > 0) {
    rows.push({ key: 'combo', label: 'Combo Discount', amount: src.comboDiscount, kind: 'discount' });
  }
  if (src.offerDiscount > 0) {
    rows.push({
      key: 'offer',
      label: src.appliedOfferCode ? `Promo (${src.appliedOfferCode})` : 'Promo Discount',
      amount: src.offerDiscount,
      kind: 'discount',
    });
  }
  if (src.loyaltyDiscount > 0) {
    rows.push({ key: 'loyalty', label: 'Sandos Rewards', amount: src.loyaltyDiscount, kind: 'discount' });
  }
  if ((src.mealPackDiscount ?? 0) > 0) {
    rows.push({ key: 'mealpack', label: 'Meal Pack Credit', amount: src.mealPackDiscount ?? 0, kind: 'discount' });
  }
  if (fulfillment === 'DELIVERY') {
    if (src.deliveryFee > 0) {
      rows.push({ key: 'delivery', label: 'Delivery Fee', amount: src.deliveryFee, kind: 'charge' });
    } else {
      rows.push({
        key: 'delivery',
        label: 'Delivery Fee',
        amount: 0,
        kind: 'free',
        strikeAmount: store?.deliveryFee && store.deliveryFee > 0 ? store.deliveryFee : undefined,
      });
    }
  }
  if (src.packagingFee > 0) {
    rows.push({ key: 'packaging', label: 'Packaging Fee', amount: src.packagingFee, kind: 'charge' });
  }
  rows.push({ key: 'cgst', label: 'CGST 2.5%', amount: src.cgst, kind: 'tax' });
  rows.push({ key: 'sgst', label: 'SGST 2.5%', amount: src.sgst, kind: 'tax' });
  const wallet = src.walletAmountUsed ?? 0;
  if (wallet > 0) {
    // Grand total stays the tax-invoice value; the wallet only changes what is still to pay.
    rows.push({ key: 'grand', label: 'Grand Total', amount: src.grandTotal, kind: 'charge' });
    rows.push({ key: 'wallet', label: 'Paid from Sandos Wallet', amount: wallet, kind: 'discount' });
    const payable = typeof src.amountPayable === 'number' ? src.amountPayable : Math.max(0, Math.round((src.grandTotal - wallet) * 100) / 100);
    rows.push({ key: 'total', label: 'To Pay', amount: Math.max(0, payable), kind: 'total' });
    return rows;
  }
  rows.push({ key: 'total', label: 'Grand Total', amount: src.grandTotal, kind: 'total' });
  return rows;
}

export function billFromOrder(order: CustomerOrder): BillRow[] {
  return buildBillRows(order, order.fulfillmentType);
}

export interface FreeDeliveryProgress {
  unlocked: boolean;
  gap: number;
  /** 0..1 */
  progress: number;
  message: string;
}

export function freeDeliveryProgress(
  quote: Pick<QuoteResponse, 'freeDeliveryGap' | 'subtotal'>,
  store: Pick<StoreBranch, 'freeDeliveryAbove'> | null | undefined,
): FreeDeliveryProgress {
  const gap = Math.max(0, quote.freeDeliveryGap);
  const threshold = store?.freeDeliveryAbove ?? quote.subtotal + gap;
  const unlocked = gap <= 0;
  const progress = unlocked || threshold <= 0 ? 1 : Math.min(1, Math.max(0, (threshold - gap) / threshold));
  return {
    unlocked,
    gap,
    progress,
    message: unlocked ? 'Yay! FREE delivery unlocked' : `Add ${formatINR(gap)} more for FREE delivery`,
  };
}

export function directSavingsMessage(quote: Pick<QuoteResponse, 'directSavingsVsAggregator'>): string | null {
  if (quote.directSavingsVsAggregator <= 0) return null;
  return `You save ${formatINR(quote.directSavingsVsAggregator)} vs. aggregator apps — ₹0 platform fee & direct store prices`;
}

/**
 * Everything the customer saved. The flash-drop cut is already inside the
 * server's subtotal (so it has no bill row) but still counts as a saving.
 */
export function totalSavings(
  quote: Pick<QuoteResponse, 'comboDiscount' | 'offerDiscount' | 'loyaltyDiscount'> &
    Partial<Pick<QuoteResponse, 'flashDropDiscount' | 'mealPackDiscount'>>,
): number {
  const sum =
    quote.comboDiscount + quote.offerDiscount + quote.loyaltyDiscount + (quote.flashDropDiscount ?? 0) + (quote.mealPackDiscount ?? 0);
  return Math.round(sum * 100) / 100;
}
