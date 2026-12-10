import type { CustomerOrder, OrderStatus } from '@/api/types';

/** Steps shown in the lock-screen progress notification (delivery adds the ride). */
export function progressSteps(fulfillment: CustomerOrder['fulfillmentType']): OrderStatus[] {
  return fulfillment === 'DELIVERY' ? ['NEW', 'PREPARING', 'READY', 'OUT_FOR_DELIVERY', 'COMPLETED'] : ['NEW', 'PREPARING', 'READY', 'COMPLETED'];
}

const TITLE: Record<OrderStatus, string> = {
  NEW: 'Order placed',
  PREPARING: 'Being prepared',
  READY: 'Ready',
  OUT_FOR_DELIVERY: 'On the way',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
};

export interface ProgressContent {
  /** One notification per order, replaced in place. */
  identifier: string;
  title: string;
  body: string;
  /** 0–1 */
  progress: number;
  /** Completed / cancelled orders remove the notification. */
  dismiss: boolean;
}

export function progressContent(order: Pick<CustomerOrder, 'id' | 'status' | 'fulfillmentType' | 'tokenNumber'>): ProgressContent {
  const steps = progressSteps(order.fulfillmentType);
  const i = Math.max(0, steps.indexOf(order.status));
  const dismiss = order.status === 'COMPLETED' || order.status === 'CANCELLED';
  const bar = steps.map((_, n) => (n <= i ? '●' : '○')).join(' ');
  const title = order.status === 'READY' && order.fulfillmentType === 'DELIVERY' ? 'Packed for the rider' : TITLE[order.status];
  return {
    identifier: `order-progress-${order.id}`,
    title: `${order.tokenNumber} · ${title}`,
    body: bar,
    progress: steps.length > 1 ? i / (steps.length - 1) : 1,
    dismiss,
  };
}
