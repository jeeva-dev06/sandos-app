import type { CustomerOrder } from '@/api/types';
import { BrandConfig } from '@/config/brand';

export const DEFAULT_RIDER_NAME = BrandConfig.riderName;

/** The rider card + handoff PIN exist only while a DELIVERY order is on its way. */
export function showDeliveryHandoff(order: Pick<CustomerOrder, 'status' | 'fulfillmentType'>): boolean {
  return order.fulfillmentType === 'DELIVERY' && order.status === 'OUT_FOR_DELIVERY';
}

export function riderName(order: Pick<CustomerOrder, 'deliveryPartnerName'>): string {
  const name = (order.deliveryPartnerName ?? '').trim();
  return name || DEFAULT_RIDER_NAME;
}

/** A dialable `tel:` URL for an Indian mobile, or null when the number is missing / malformed. */
export function riderTelUrl(phone: string | null | undefined): string | null {
  const digits = (phone ?? '').replace(/[^\d]/g, '');
  const local = digits.length === 12 && digits.startsWith('91') ? digits.slice(2) : digits;
  return /^[6-9]\d{9}$/.test(local) ? `tel:+91${local}` : null;
}

/** "4821" → ["4","8","2","1"]; anything that is not exactly 4 digits → null. */
export function pinDigits(pin: string | null | undefined): string[] | null {
  const p = (pin ?? '').trim();
  return /^\d{4}$/.test(p) ? p.split('') : null;
}

/** Shown under the customer's rating once the branch replies. */
export function merchantReply(order: Pick<CustomerOrder, 'status' | 'review'>): string | null {
  if (order.status !== 'COMPLETED') return null;
  const reply = (order.review?.merchantReply ?? '').trim();
  return reply || null;
}
