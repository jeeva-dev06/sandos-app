import type { CustomerOrder, FulfillmentType, OrderStatus } from '@/api/types';

export interface TrackerStep {
  status: OrderStatus;
  label: string;
  hint: string;
}

const DELIVERY_STEPS: TrackerStep[] = [
  { status: 'NEW', label: 'Placed', hint: 'Sent straight to the Sandos kitchen' },
  { status: 'PREPARING', label: 'Preparing', hint: 'Your food is on the line' },
  { status: 'READY', label: 'Ready', hint: 'Packed hot and sealed' },
  { status: 'OUT_FOR_DELIVERY', label: 'Out for Delivery', hint: 'Your rider is on the way' },
  { status: 'COMPLETED', label: 'Delivered', hint: 'Enjoy your meal' },
];

const PICKUP_STEPS: TrackerStep[] = [
  { status: 'NEW', label: 'Placed', hint: 'Sent straight to the Sandos kitchen' },
  { status: 'PREPARING', label: 'Preparing', hint: 'Your food is on the line' },
  { status: 'READY', label: 'Ready for Pickup', hint: 'Show your token at the counter' },
  { status: 'COMPLETED', label: 'Picked Up', hint: 'Enjoy your meal' },
];

export function trackerSteps(fulfillment: FulfillmentType): TrackerStep[] {
  return fulfillment === 'DELIVERY' ? DELIVERY_STEPS : PICKUP_STEPS;
}

/** Index of the current step; -1 for cancelled orders. */
export function currentStepIndex(order: Pick<CustomerOrder, 'status' | 'fulfillmentType'>): number {
  if (order.status === 'CANCELLED') return -1;
  const steps = trackerSteps(order.fulfillmentType);
  const idx = steps.findIndex((s) => s.status === order.status);
  if (idx >= 0) return idx;
  // OUT_FOR_DELIVERY on a pickup order should never happen; treat as READY.
  return steps.findIndex((s) => s.status === 'READY');
}

/** Customers may self-cancel only before the kitchen starts preparing. */
export const canSelfCancel = (order: Pick<CustomerOrder, 'status'>): boolean => order.status === 'NEW';

export const isActiveOrder = (order: Pick<CustomerOrder, 'status'>): boolean =>
  order.status !== 'COMPLETED' && order.status !== 'CANCELLED';

export const canRate = (order: Pick<CustomerOrder, 'status' | 'hasReview'>): boolean =>
  order.status === 'COMPLETED' && !order.hasReview;

export function statusHeadline(
  order: Pick<CustomerOrder, 'status' | 'fulfillmentType'> & Partial<Pick<CustomerOrder, 'kitchenQueue'>>,
): string {
  if (order.status === 'CANCELLED') return 'Order cancelled';
  // v4.6.1: a scheduled / bulk order the kitchen holds for later is "Scheduled", never "Placed" → "Preparing" early.
  if (order.status === 'NEW' && String(order.kitchenQueue ?? '').toUpperCase() === 'UPCOMING') return 'Scheduled';
  const idx = currentStepIndex(order);
  const step = trackerSteps(order.fulfillmentType)[idx];
  return step ? step.label : 'Placed';
}

/** Applies a live status event to a cached order (never moves backwards except to CANCELLED). */
export function applyStatus(order: CustomerOrder, status: OrderStatus, updatedAtIst?: string): CustomerOrder {
  if (order.status === status) return order;
  if (order.status === 'CANCELLED' || order.status === 'COMPLETED') return order;
  const rank: Record<OrderStatus, number> = {
    NEW: 0,
    PREPARING: 1,
    READY: 2,
    OUT_FOR_DELIVERY: 3,
    COMPLETED: 4,
    CANCELLED: 99,
  };
  if (status !== 'CANCELLED' && rank[status] < rank[order.status]) return order;
  return { ...order, status, updatedAtIst: updatedAtIst ?? order.updatedAtIst };
}
