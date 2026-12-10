import type { WalletTransaction, WalletTxType } from '@/api/types';
import { formatINR } from '@/lib/format';

/** Every `WALLET_TX_TYPES` value (models/commerce.py). */
export const WALLET_LABEL: Record<WalletTxType, string> = {
  SUPPORT_REFUND: 'Support refund',
  ORDER_PAYMENT: 'Paid for order',
  CANCEL_REFUND: 'Refund — order cancelled',
  ADMIN_CREDIT: 'Credited by Sandos',
  APOLOGY_CREDIT: 'Apology credit — late order',
  SUBSCRIPTION_PURCHASE: 'Plan purchase',
};

/** "+₹149" / "−₹80" — always signed. */
export function signedRupees(delta: number): string {
  if (delta > 0) return `+${formatINR(delta)}`;
  if (delta < 0) return `−${formatINR(Math.abs(delta))}`;
  return formatINR(0);
}

export const rupeeTone = (delta: number): 'veg' | 'muted' => (delta > 0 ? 'veg' : 'muted');

export function sortWallet(list: WalletTransaction[]): WalletTransaction[] {
  return [...list].sort((a, b) => (a.createdAtIst < b.createdAtIst ? 1 : a.createdAtIst > b.createdAtIst ? -1 : b.id - a.id));
}
