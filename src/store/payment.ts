/**
 * Online checkout controller (Razorpay UPI), ported from Android v3.3.1's CartViewModel payment flow:
 *
 *  - the order is placed as ONLINE_UPI, then a Razorpay attempt is created for it (Bearer token required);
 *  - the cart is cleared only after the server verifies the payment (`onPaid`);
 *  - a retry reuses the same unpaid order; "Pay by cash" cancels that unpaid order before a cash order;
 *  - a wallet that covers the whole bill skips the sheet; a lost verify reply is recovered via status;
 *  - a guest, or a session the server ended (401), is asked to sign in with OTP — never a raw
 *    "Not authenticated" — and checkout resumes UPI with the cart intact once they are back.
 */
import { create } from 'zustand';
import { ApiError } from '@/api/client';
import { cancelOrder, placeOrder } from '@/api/endpoints';
import type { CustomerOrder, PlaceOrderBody } from '@/api/types';
import {
  fetchPaymentsConfig,
  razorpayCreateOrder,
  razorpayStatus,
  razorpayVerify,
  type PaymentStatusReply,
  type PaymentsConfig,
} from '@/api/v33';
import { getAccessToken } from '@/auth/tokenStorage';
import {
  IDLE,
  canStartOnlinePayment,
  interruptFor,
  isBusy,
  needsGateway,
  onGatewayResult,
  onServerStatus,
  onlinePaymentAvailable,
  type GatewayResult,
  type PayInterrupt,
  type PayStep,
} from '@/domain/payment';

type OnPaid = (order: CustomerOrder) => void;

interface PaymentState {
  step: PayStep;
  config: PaymentsConfig | null;
  /** A guest chose UPI and went to sign in: Checkout carries on with UPI when they are back. */
  resumeAfterSignIn: boolean;
  /** The unpaid online order this checkout placed, and the clientOrderId it was placed with. */
  pending: { order: CustomerOrder; clientOrderId: string } | null;
  loadConfig: () => Promise<void>;
  /** Place (or reuse) the ONLINE_UPI order and open a Razorpay attempt for it. */
  start: (body: PlaceOrderBody, signedIn: boolean, onPaid: OnPaid) => Promise<void>;
  gatewayOpened: () => void;
  handleGatewayResult: (result: GatewayResult) => Promise<void>;
  retry: () => Promise<void>;
  /** Lets go of the unpaid online order (kept if it turns out paid). False when it could not be cancelled. */
  abandonPending: () => Promise<boolean>;
  requestSignIn: () => void;
  /** After the OTP sign-in: resume where it stopped. True when the payment was resumed. */
  resume: (body: PlaceOrderBody, signedIn: boolean, onPaid: OnPaid) => Promise<boolean>;
  dismiss: () => void;
  reset: () => void;
}

let afterPaid: OnPaid | null = null;

const statusOf = (e: unknown): number | null => (e instanceof ApiError ? e.status : null);
const detailOf = (e: unknown): string | null => (e instanceof ApiError ? e.detail : null);

async function statusOrNull(orderId: number): Promise<PaymentStatusReply | null> {
  try {
    return await razorpayStatus(orderId);
  } catch {
    return null;
  }
}

export const usePayment = create<PaymentState>((set, get) => {
  const interrupt = (order: CustomerOrder | null, e: unknown, otherwise: PayInterrupt) => {
    const reason = interruptFor(statusOf(e), otherwise);
    const signIn = reason === 'SIGN_IN';
    set((s) => ({
      step: { kind: 'interrupted', order, reason, detail: signIn ? null : detailOf(e) },
      resumeAfterSignIn: s.resumeAfterSignIn || signIn,
    }));
  };

  const finishPaid = (order: CustomerOrder) => {
    const go = afterPaid;
    afterPaid = null;
    set({ step: { kind: 'paid', order, method: order.paymentMethod }, pending: null, resumeAfterSignIn: false });
    go?.(order);
  };

  const settle = (step: PayStep) => {
    if (step.kind === 'paid') finishPaid(step.order);
    else set({ step });
  };

  const openAttempt = async (order: CustomerOrder) => {
    set({ step: { kind: 'creating', order } });
    try {
      const rzp = await razorpayCreateOrder(order.id);
      set({ step: { kind: 'awaiting', order, rzp, opened: false } });
    } catch (e) {
      // 409 "already paid": a webhook may have settled it first.
      const status = statusOf(e) === 409 ? await statusOrNull(order.id) : null;
      if (status?.is_paid) settle(onServerStatus(order, status));
      else interrupt(order, e, 'NOT_STARTED');
    }
  };

  const verify = async (order: CustomerOrder, rzpOrderId: string, success: Extract<GatewayResult, { kind: 'success' }>) => {
    let status: PaymentStatusReply | null;
    try {
      status = await razorpayVerify({
        order_id: order.id,
        razorpay_order_id: rzpOrderId,
        razorpay_payment_id: success.paymentId,
        razorpay_signature: success.signature ?? '',
      });
    } catch (e) {
      // The reply may have been lost after the server recorded the payment: ask once more.
      status = await statusOrNull(order.id);
      if (!status?.is_paid) {
        interrupt(order, e, 'UNVERIFIED');
        return;
      }
    }
    settle(onServerStatus(order, status));
  };

  return {
    step: IDLE,
    config: null,
    resumeAfterSignIn: false,
    pending: null,

    loadConfig: async () => {
      try {
        set({ config: await fetchPaymentsConfig() });
      } catch {
        /* unknown counts as available; the server still has the final say */
      }
    },

    start: async (body, signedIn, onPaid) => {
      if (isBusy(get().step)) return;
      afterPaid = onPaid;
      if (!onlinePaymentAvailable(get().config)) {
        set({ step: { kind: 'interrupted', order: null, reason: 'NOT_STARTED', detail: null } });
        return;
      }
      if (!canStartOnlinePayment(signedIn, (await getAccessToken()) !== null)) {
        // A guest (or an ended session) would only meet a 401: ask for the OTP sign-in up front.
        set({ step: { kind: 'interrupted', order: null, reason: 'SIGN_IN', detail: null }, resumeAfterSignIn: true });
        return;
      }
      set({ step: { kind: 'placing' }, resumeAfterSignIn: false });
      const held = get().pending;
      let order: CustomerOrder;
      if (held && held.clientOrderId === body.clientOrderId) {
        order = held.order;
      } else {
        try {
          order = (await placeOrder({ ...body, paymentMethod: 'ONLINE_UPI' })).order;
          set({ pending: { order, clientOrderId: body.clientOrderId } });
        } catch (e) {
          interrupt(null, e, 'NOT_STARTED');
          return;
        }
      }
      if (!needsGateway(order)) {
        // The wallet covered it all: nothing for the sheet to take.
        finishPaid(order);
        return;
      }
      await openAttempt(order);
    },

    gatewayOpened: () => {
      const s = get().step;
      if (s.kind === 'awaiting') set({ step: { ...s, opened: true } });
    },

    handleGatewayResult: async (result) => {
      const before = get().step;
      const next = onGatewayResult(before, result);
      if (next === before) return;
      set({ step: next });
      if (next.kind === 'verifying' && result.kind === 'success') {
        await verify(next.order, next.rzp.razorpay_order_id, result);
      }
    },

    retry: async () => {
      const s = get().step;
      if (s.kind !== 'interrupted') return;
      if (!s.order) {
        set({ step: IDLE });
        return;
      }
      const order = s.order;
      set({ step: { kind: 'creating', order } });
      const status = await statusOrNull(order.id);
      if (status?.is_paid) settle(onServerStatus(order, status));
      else await openAttempt(order);
    },

    abandonPending: async () => {
      const held = get().pending;
      if (!held) return true;
      const status = await statusOrNull(held.order.id);
      if (status?.is_paid) {
        settle(onServerStatus(held.order, status));
        return false;
      }
      try {
        await cancelOrder(held.order.id, { reason: 'Switched payment method' });
        set({ pending: null, step: IDLE });
        return true;
      } catch {
        return false;
      }
    },

    requestSignIn: () => set({ resumeAfterSignIn: true }),

    resume: async (body, signedIn, onPaid) => {
      const s = get();
      if (!s.resumeAfterSignIn || isBusy(s.step)) return false;
      // Cleared before any await, so two renders in a row cannot resume twice.
      set({ resumeAfterSignIn: false });
      if (!canStartOnlinePayment(signedIn, (await getAccessToken()) !== null)) {
        // Still no usable session: show the sign-in prompt again; tapping it re-arms the resume.
        set({ step: { kind: 'interrupted', order: s.step.kind === 'interrupted' ? s.step.order : null, reason: 'SIGN_IN', detail: null } });
        return false;
      }
      afterPaid = onPaid;
      if (s.step.kind === 'interrupted' && s.step.order) {
        await get().retry();
      } else {
        set({ step: IDLE });
        await get().start(body, signedIn, onPaid);
      }
      return true;
    },

    dismiss: () => {
      if (get().step.kind === 'interrupted') set({ step: IDLE, resumeAfterSignIn: false });
    },

    reset: () => {
      afterPaid = null;
      set({ step: IDLE, resumeAfterSignIn: false, pending: null });
    },
  };
});
