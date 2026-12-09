import type { CustomerOrder } from '@/api/types';

export type PaymentOutcome = 'paid' | 'pending' | 'failed';

/**
 * Online payment gateway seam. Orders paid by UPI/Card are created UNPAID; a
 * gateway adapter (Razorpay, Cashfree, PhonePe PG, …) registered here
 * completes the charge and the server confirms it via the ORDER_PAID event.
 */
export interface PaymentGateway {
  pay(order: CustomerOrder): Promise<PaymentOutcome>;
}

let gateway: PaymentGateway | null = null;

export function registerPaymentGateway(g: PaymentGateway | null): void {
  gateway = g;
}

export async function startOnlinePayment(order: CustomerOrder): Promise<PaymentOutcome> {
  if (!gateway) return 'pending';
  try {
    return await gateway.pay(order);
  } catch {
    return 'failed';
  }
}
