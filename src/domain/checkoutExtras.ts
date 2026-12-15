import {
  DELIVERY_PRESETS,
  GSTIN_REGEX,
  MAX_DELIVERY_PRESETS,
  PHONE_REGEX,
  QUOTE_API_VERSION,
  TABLE_NUMBER_REGEX,
  type DeliveryPreset,
  type FulfillmentType,
  type OrderV4Extras,
  type QuoteResponse,
  type QuoteV4Extras,
} from '@/api/types';
import { tEn, type StringKey, type Tr } from '@/i18n/translate';
import { normaliseGstin } from './passport';

/** `dipSelections`: at most 5 names, each ≤ 40 chars (schemas/app.py). */
export const MAX_DIPS = 5;
export const DIP_NAME_MAX = 40;
/** The dips the kitchen keeps; sent by name. */
export const DIP_OPTIONS = ['Garlic mayo', 'Peri-peri', 'Smoky BBQ', 'Mint chutney', 'Cheese dip'] as const;
export const GIFT_NOTE_MAX = 240;
export const RECIPIENT_NAME_MAX = 120;
export const COMPANY_NAME_MAX = 160;

/** Everything the precision-checkout cards control. Eco defaults: no cutlery, nothing extra. */
export interface ExtrasState {
  cutlery: boolean;
  sauceOnSide: boolean;
  /** Dip names, in the order picked. */
  dips: string[];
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
  sauceOnSide: false,
  dips: [],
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

/** Adds or removes a dip; never more than MAX_DIPS, never a duplicate. */
export function toggleDip(dips: readonly string[], name: string): string[] {
  const clean = name.trim().slice(0, DIP_NAME_MAX);
  if (!clean) return [...dips];
  if (dips.includes(clean)) return dips.filter((d) => d !== clean);
  return dips.length >= MAX_DIPS ? [...dips] : [...dips, clean];
}

const tenDigits = (phone: string) => phone.replace(/\D/g, '').slice(-10);

export type ExtrasProblem = { field: 'recipient' | 'gst' | 'table'; message: string };

/** Client checks before /orders (the server re-validates everything). */
export function extrasProblems(x: ExtrasState, fulfillment: FulfillmentType, tableNumber: string | null, tr: Tr = tEn): ExtrasProblem[] {
  const out: ExtrasProblem[] = [];
  if (x.forSomeoneElse && (x.recipientName.trim().length < 2 || !PHONE_REGEX.test(tenDigits(x.recipientPhone)))) {
    out.push({ field: 'recipient', message: tr('extras.recipient') });
  }
  if (x.gstInvoice && (x.companyName.trim().length < 2 || !GSTIN_REGEX.test(normaliseGstin(x.gstin)))) {
    out.push({ field: 'gst', message: tr('extras.gst') });
  }
  if (fulfillment === 'DINE_IN' && !TABLE_NUMBER_REGEX.test(tableNumber ?? '')) {
    out.push({ field: 'table', message: tr('extras.table') });
  }
  return out;
}

export interface QuoteExtrasInput {
  fulfillment: FulfillmentType;
  tableNumber: string | null;
  /** From the cart, only while the drop's dish is in it. */
  flashDropId?: number | null;
  /** Wallet and meal-pack credits need a signed-in customer (the server answers 401 otherwise). */
  signedIn: boolean;
}

/**
 * The v4.0 `AppQuoteIn` opt-in keys for /quote and /orders. `apiVersion: 4`
 * is always sent so the server returns the extended quote; v3.x ignores it.
 */
export function buildQuoteExtras(x: ExtrasState, input: QuoteExtrasInput): QuoteV4Extras {
  const out: QuoteV4Extras = { apiVersion: QUOTE_API_VERSION };
  if (input.fulfillment === 'DINE_IN' && input.tableNumber) out.tableNumber = input.tableNumber.trim().toUpperCase();
  if (input.flashDropId != null) out.flashDropId = input.flashDropId;
  if (input.signedIn && x.useWallet) out.useWalletBalance = true;
  if (input.signedIn && x.useMealPack) out.useMealPackCredit = true;
  return out;
}

/**
 * The v4.0 `AppOrderIn` checkout extras. Only keys that differ from the
 * server defaults are sent, so an untouched checkout sends none of them.
 */
export function buildOrderExtras(x: ExtrasState): OrderV4Extras {
  const out: OrderV4Extras = {};
  if (x.cutlery) out.includeCutlery = true;
  if (x.sauceOnSide) out.sauceOnSide = true;
  const dips = x.dips.map((d) => d.trim().slice(0, DIP_NAME_MAX)).filter(Boolean).slice(0, MAX_DIPS);
  if (dips.length) out.dipSelections = dips;
  if (x.forSomeoneElse && x.recipientName.trim()) {
    out.recipientName = x.recipientName.trim().slice(0, RECIPIENT_NAME_MAX);
    out.recipientPhone = tenDigits(x.recipientPhone);
  }
  if (x.gift) {
    out.isGift = true;
    const note = x.giftNote.trim().slice(0, GIFT_NOTE_MAX);
    if (note) out.giftNote = note;
    if (x.hidePrices) out.hidePricesOnReceipt = true;
  }
  if (x.gstInvoice && x.companyName.trim()) {
    out.billingCompanyName = x.companyName.trim().slice(0, COMPANY_NAME_MAX);
    out.billingGstin = normaliseGstin(x.gstin);
  }
  return out;
}

/** Dine-in never pays delivery or packaging; shows ₹0 even before the quote lands. */
export function dineInFees<T extends Pick<QuoteResponse, 'deliveryFee' | 'packagingFee'>>(q: T, fulfillment: FulfillmentType): T {
  return fulfillment === 'DINE_IN' ? { ...q, deliveryFee: 0, packagingFee: 0 } : q;
}

/** What the customer still pays after the wallet: v4.0 `amountPayable`, else grand total − walletAmountUsed. */
export function amountPayable(q: Pick<QuoteResponse, 'grandTotal' | 'walletAmountUsed' | 'amountPayable'>): number {
  if (typeof q.amountPayable === 'number') return Math.max(0, q.amountPayable);
  return Math.max(0, Math.round((q.grandTotal - (q.walletAmountUsed ?? 0)) * 100) / 100);
}

/** Pass / pack benefit line for the bill, verified by the quote. */
export function benefitLine(q: Pick<QuoteResponse, 'deliveryFeeWaivedByPass' | 'mealPackDiscount'>, tr: Tr = tEn): string | null {
  if ((q.mealPackDiscount ?? 0) > 0) return tr('extras.mealPackApplied');
  if (q.deliveryFeeWaivedByPass) return tr('extras.passApplied');
  return null;
}

/**
 * v4.0 rider presets (`DELIVERY_PRESETS` codes). They live on the address
 * (`deliveryPresets`), so the rider app shows them on every order to it.
 */
export const PRESET_LABEL: Record<DeliveryPreset, string> = {
  LEAVE_AT_SECURITY: 'Leave at Security',
  LEAVE_AT_DOOR: 'Leave at Door',
  NO_BELL: 'Don’t Ring Bell',
  CALL_ON_ARRIVAL: 'Call on Arrival',
  HAND_TO_ME: 'Hand it to Me',
  PET_AT_HOME: 'Pet at Home',
};

/** A rider preset's label in the active language (the code itself is what the server stores). */
export const presetLabel = (p: DeliveryPreset, tr: Tr = tEn): string => tr(`preset.${p}` as StringKey);

/** A dip's label in the active language; the English name is what /orders receives. */
export const dipLabel = (name: string, tr: Tr = tEn): string => {
  const key = `dip.${name}` as StringKey;
  const out = tr(key);
  return out === key ? name : out;
};

/** Toggles a preset code; keeps the server's order and its limit of MAX_DELIVERY_PRESETS. */
export function togglePreset(current: readonly DeliveryPreset[] | null | undefined, preset: DeliveryPreset): DeliveryPreset[] {
  const have = new Set(current ?? []);
  if (have.has(preset)) have.delete(preset);
  else if (have.size < MAX_DELIVERY_PRESETS) have.add(preset);
  return DELIVERY_PRESETS.filter((p) => have.has(p));
}

/** `deliveryInstructions` limit on AppOrderIn. */
export const INSTRUCTIONS_MAX = 160;
