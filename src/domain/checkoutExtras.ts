import { PHONE_REGEX, TABLE_NUMBER_REGEX, type CheckoutExtras, type FulfillmentType, type QuoteResponse } from '@/api/types';
import { isValidGstin, normaliseGstin } from './passport';

export const MAX_EXTRA_DIPS = 6;
export const GIFT_NOTE_MAX = 140;

/** Everything the precision-checkout cards control. Eco defaults: no cutlery, nothing extra. */
export interface ExtrasState {
  cutlery: boolean;
  saucesOnSide: boolean;
  dips: number;
  useWallet: boolean;
  useMealPack: boolean;
  forSomeoneElse: boolean;
  recipientName: string;
  recipientPhone: string;
  gift: boolean;
  hidePrices: boolean;
  giftNote: string;
  gstInvoice: boolean;
  companyName: string;
  gstin: string;
}

export const DEFAULT_EXTRAS: ExtrasState = {
  cutlery: false,
  saucesOnSide: false,
  dips: 0,
  useWallet: false,
  useMealPack: false,
  forSomeoneElse: false,
  recipientName: '',
  recipientPhone: '',
  gift: false,
  hidePrices: true,
  giftNote: '',
  gstInvoice: false,
  companyName: '',
  gstin: '',
};

export const clampDips = (n: number): number => Math.min(MAX_EXTRA_DIPS, Math.max(0, Math.round(n)));

export type ExtrasProblem = { field: 'recipient' | 'gst' | 'table'; message: string };

/** Client checks before /orders (the server re-validates everything). */
export function extrasProblems(x: ExtrasState, fulfillment: FulfillmentType, tableNumber: string | null): ExtrasProblem[] {
  const out: ExtrasProblem[] = [];
  if (x.forSomeoneElse && (x.recipientName.trim().length < 2 || !PHONE_REGEX.test(x.recipientPhone.replace(/\D/g, '').slice(-10)))) {
    out.push({ field: 'recipient', message: 'Add the recipient’s name and 10-digit mobile' });
  }
  if (x.gstInvoice && (x.companyName.trim().length < 2 || !isValidGstin(x.gstin))) {
    out.push({ field: 'gst', message: 'Enter the company name and a valid 15-character GSTIN' });
  }
  if (fulfillment === 'DINE_IN' && !TABLE_NUMBER_REGEX.test(tableNumber ?? '')) {
    out.push({ field: 'table', message: 'Scan your table QR or enter the table number' });
  }
  return out;
}

/**
 * The v4.0 `CheckoutExtras` body for /quote and /orders. Only keys that differ
 * from the server defaults are sent, so a v3.x server sees an unchanged body
 * for an untouched checkout.
 */
export function buildExtras(x: ExtrasState, fulfillment: FulfillmentType, tableNumber: string | null): CheckoutExtras {
  const out: CheckoutExtras = {};
  if (fulfillment === 'DINE_IN' && tableNumber) out.tableNumber = tableNumber.toUpperCase();
  if (x.cutlery) out.cutleryRequested = true;
  if (x.saucesOnSide) out.saucesOnSide = true;
  if (x.dips > 0) out.extraDips = clampDips(x.dips);
  if (x.useWallet) out.useWallet = true;
  if (x.useMealPack) out.useMealPackCredit = true;
  if (x.forSomeoneElse && x.recipientName.trim()) {
    out.recipient = { name: x.recipientName.trim().slice(0, 80), phone: x.recipientPhone.replace(/\D/g, '').slice(-10) };
  }
  if (x.gift) out.gift = { hidePrices: x.hidePrices, note: x.giftNote.trim().slice(0, GIFT_NOTE_MAX) };
  if (x.gstInvoice && x.companyName.trim()) out.gstInvoice = { companyName: x.companyName.trim().slice(0, 120), gstin: normaliseGstin(x.gstin) };
  return out;
}

/** Dine-in never pays delivery or packaging; shows ₹0 even before the quote lands. */
export function dineInFees<T extends Pick<QuoteResponse, 'deliveryFee' | 'packagingFee'>>(q: T, fulfillment: FulfillmentType): T {
  return fulfillment === 'DINE_IN' ? { ...q, deliveryFee: 0, packagingFee: 0 } : q;
}

/** What the customer still pays after the wallet: v4.0 `amountPayable`, else grand total − wallet applied. */
export function amountPayable(q: Pick<QuoteResponse, 'grandTotal' | 'walletApplied' | 'amountPayable'>): number {
  if (typeof q.amountPayable === 'number') return Math.max(0, q.amountPayable);
  return Math.max(0, Math.round((q.grandTotal - (q.walletApplied ?? 0)) * 100) / 100);
}

/** Pass / pack benefit line for the bill, verified by the quote. */
export function benefitLine(q: Pick<QuoteResponse, 'passFreeDelivery' | 'mealPackCreditApplied' | 'mealsRemaining'>): string | null {
  if (q.mealPackCreditApplied) {
    return typeof q.mealsRemaining === 'number' ? `Lunch Pack meal applied · ${q.mealsRemaining} left` : 'Lunch Pack meal applied';
  }
  if (q.passFreeDelivery) return 'Sandos Pass · Free delivery applied';
  return null;
}

/** One-tap rider notes; toggled in and out of the delivery instructions text. */
export const DELIVERY_PRESETS = ['Leave at Security', 'Don’t Ring Bell', 'Call on Arrival', 'Avoid Dogs'] as const;
export const INSTRUCTIONS_MAX = 160;

const splitNotes = (text: string) =>
  text
    .split(/\s*·\s*/)
    .map((s) => s.trim())
    .filter(Boolean);

export const hasPreset = (text: string, preset: string): boolean => splitNotes(text).includes(preset);

/** Adds the preset (joined with " · ") or removes it if present; never exceeds the 160-char server limit. */
export function togglePreset(text: string, preset: string): string {
  const notes = splitNotes(text);
  const next = notes.includes(preset) ? notes.filter((n) => n !== preset) : [...notes, preset];
  const joined = next.join(' · ');
  return joined.length > INSTRUCTIONS_MAX ? text : joined;
}
