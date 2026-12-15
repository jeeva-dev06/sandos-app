/**
 * Online (Razorpay UPI) checkout as a pure state machine, ported from Android v3.3.1 (`PaymentFlow.kt`).
 * The cart is cleared only in `paid`: every other ending keeps it, so the customer can retry or switch to cash.
 */
import type { CustomerOrder, PaymentMethod } from '@/api/types';
import type { PaymentStatusReply, PaymentsConfig, RazorpayOrder } from '@/api/v33';
import type { StringKey } from '@/i18n';
import { BrandConfig } from '@/config/brand';

export const ONLINE_METHODS = new Set(['ONLINE_UPI', 'ONLINE_CARD']);
export const isOnlineMethod = (m: string | null | undefined): boolean => ONLINE_METHODS.has((m ?? '').toUpperCase());

/** Methods paid at the door or counter: what 1-tap reorder may use, as it never opens a payment sheet. */
export const offlinePaymentMethods = <T extends string>(methods: T[]): T[] => methods.filter((m) => !isOnlineMethod(m));

/** The subtle "Test mode" badge: only when online payment is on and the server uses a Razorpay test key. */
export const showTestModeBadge = (config: PaymentsConfig | null | undefined): boolean =>
  config?.razorpay_enabled === true && (config.mode ?? '').toLowerCase() === 'test';

/** Online payment can be offered only when the server has Razorpay set up; unknown (loading) counts as on. */
export const onlinePaymentAvailable = (config: PaymentsConfig | null | undefined): boolean =>
  config ? config.razorpay_enabled : true;

/** An order needs the sheet unless the wallet (or anything else) already settled it. */
export const needsGateway = (order: Pick<CustomerOrder, 'paymentMethod' | 'paymentStatus' | 'amountPayable'>): boolean =>
  isOnlineMethod(order.paymentMethod) && order.paymentStatus !== 'PAID' && (order.amountPayable ?? 1) > 0;

/* ── Checkout options ─────────────────────────────────────────────────────── */

export const RAZORPAY_THEME_COLOR = '#FF5722';

export const razorpayDescription = (order: Pick<CustomerOrder, 'id' | 'tokenNumber'>): string =>
  order.tokenNumber?.trim() ? `Order ${order.tokenNumber}` : `Order #${order.id}`;

/**
 * The options handed to Razorpay Checkout: amount, currency and key come from the server's create-order reply
 * (never the app's own sums), UPI is listed first and the sheet uses Ember.
 */
export function razorpayCheckoutOptions(rzp: RazorpayOrder, order: Pick<CustomerOrder, 'id' | 'tokenNumber'>, merchantName: string = BrandConfig.brandName) {
  const prefill: Record<string, string> = { method: 'upi' };
  if (rzp.prefill?.name?.trim()) prefill.name = rzp.prefill.name;
  if (rzp.prefill?.contact?.trim()) prefill.contact = rzp.prefill.contact;
  return {
    key: rzp.key_id,
    amount: rzp.amount_paise,
    currency: rzp.currency || 'INR',
    order_id: rzp.razorpay_order_id,
    name: merchantName,
    description: razorpayDescription(order),
    prefill,
    theme: { color: RAZORPAY_THEME_COLOR },
    notes: { sandos_order_id: String(order.id) },
    retry: { enabled: true, max_count: 2 },
    send_sms_hash: true,
    config: {
      display: {
        blocks: { upi: { name: 'UPI', instruments: [{ method: 'upi' }] } },
        sequence: ['block.upi'],
        preferences: { show_default_blocks: true },
      },
    },
  };
}

/* ── Gateway results ──────────────────────────────────────────────────────── */

export type GatewayResult =
  | { kind: 'success'; paymentId: string; razorpayOrderId: string | null; signature: string | null }
  | { kind: 'cancelled' }
  | { kind: 'failed'; code: number; description: string | null };

/** Razorpay's "cancelled by the customer" code: 0 in the Android SDK, 2 in the iOS SDK. */
export const RAZORPAY_CANCEL_CODE = { android: 0, ios: 2 } as const;

/** The SDK's error callback (`{ code, description }`, description often Razorpay's error JSON) as a result. */
export function gatewayErrorResult(code: number, description: string | null | undefined, platform: string): GatewayResult {
  let text: string | null = null;
  const raw = (description ?? '').trim();
  if (raw.startsWith('{')) {
    try {
      const parsed = JSON.parse(raw) as { error?: { description?: string; reason?: string } };
      text = parsed.error?.description ?? null;
      if (parsed.error?.reason === 'payment_cancelled') return { kind: 'cancelled' };
    } catch {
      text = null;
    }
  } else if (raw) {
    text = raw;
  }
  const cancelCode = platform === 'ios' ? RAZORPAY_CANCEL_CODE.ios : RAZORPAY_CANCEL_CODE.android;
  if (code === cancelCode || /cancel/i.test(text ?? '')) return { kind: 'cancelled' };
  return { kind: 'failed', code, description: text ? text.slice(0, 160) : null };
}

/* ── Steps ────────────────────────────────────────────────────────────────── */

export type PayInterrupt = 'CANCELLED' | 'FAILED' | 'UNVERIFIED' | 'NOT_STARTED' | 'SIGN_IN';

export const INTERRUPT_KEY: Record<PayInterrupt, StringKey> = {
  CANCELLED: 'razorpay.cancelled',
  FAILED: 'razorpay.failed',
  UNVERIFIED: 'razorpay.unverified',
  NOT_STARTED: 'razorpay.notStarted',
  SIGN_IN: 'razorpay.signInNeeded',
};

export type PayStep =
  | { kind: 'idle' }
  | { kind: 'placing' }
  | { kind: 'creating'; order: CustomerOrder }
  | { kind: 'awaiting'; order: CustomerOrder; rzp: RazorpayOrder; opened: boolean }
  | { kind: 'verifying'; order: CustomerOrder; rzp: RazorpayOrder }
  | { kind: 'paid'; order: CustomerOrder; method: string }
  | { kind: 'interrupted'; order: CustomerOrder | null; reason: PayInterrupt; detail: string | null };

export const IDLE: PayStep = { kind: 'idle' };

export const isBusy = (s: PayStep): boolean =>
  s.kind === 'placing' || s.kind === 'creating' || s.kind === 'awaiting' || s.kind === 'verifying';

export function pendingOrder(s: PayStep): CustomerOrder | null {
  return s.kind === 'creating' || s.kind === 'awaiting' || s.kind === 'verifying' || s.kind === 'interrupted' ? s.order : null;
}

/**
 * What a failed payment call means for the customer. A 401 is never shown as a raw "Not authenticated":
 * it asks for an OTP sign-in instead, after which checkout continues with the cart as it was.
 */
export const interruptFor = (httpStatus: number | null | undefined, otherwise: PayInterrupt): PayInterrupt =>
  httpStatus === 401 ? 'SIGN_IN' : otherwise;

/** UPI needs a signed-in customer: the server ties the Razorpay order to the customer's own token. */
export const canStartOnlinePayment = (signedIn: boolean, hasAccessToken: boolean): boolean => signedIn && hasAccessToken;

/** The sheet's answer applied to the step that opened it; anything else is a stale callback and is ignored. */
export function onGatewayResult(step: PayStep, result: GatewayResult): PayStep {
  if (step.kind !== 'awaiting') return step;
  switch (result.kind) {
    case 'success': {
      const mismatch = result.razorpayOrderId != null && result.razorpayOrderId !== step.rzp.razorpay_order_id;
      if (!result.signature?.trim() || mismatch) return { kind: 'interrupted', order: step.order, reason: 'UNVERIFIED', detail: null };
      return { kind: 'verifying', order: step.order, rzp: step.rzp };
    }
    case 'cancelled':
      return { kind: 'interrupted', order: step.order, reason: 'CANCELLED', detail: null };
    case 'failed':
      return { kind: 'interrupted', order: step.order, reason: 'FAILED', detail: result.description };
  }
}

/** The server's verdict: paid moves on to the tracker, anything else keeps the cart for a retry. */
export function onServerStatus(order: CustomerOrder, status: PaymentStatusReply): PayStep {
  if (!status.is_paid) return { kind: 'interrupted', order, reason: 'UNVERIFIED', detail: null };
  const method = isOnlineMethod(status.payment_method) ? status.payment_method : order.paymentMethod || 'ONLINE_UPI';
  return {
    kind: 'paid',
    order: { ...order, paymentStatus: 'PAID', paymentMethod: method as PaymentMethod },
    method,
  };
}

/** The first cash method for a fulfilment, used by "Pay by cash instead". */
export const cashMethodFor = (fulfillment: string): PaymentMethod => (fulfillment === 'DELIVERY' ? 'COD' : 'PAY_AT_PICKUP');
