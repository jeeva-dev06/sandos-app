import type { CustomerOrder, FulfillmentType, OrderStatus } from '@/api/types';
import { tEn, type StringKey, type Tr } from '@/i18n/translate';

export interface TrackerStep {
  status: OrderStatus;
  label: string;
  hint: string;
}

type StepDef = { status: OrderStatus; label: StringKey; hint: StringKey };

const DELIVERY_STEPS: StepDef[] = [
  { status: 'NEW', label: 'step.placed', hint: 'step.hint.sent' },
  { status: 'PREPARING', label: 'step.preparing', hint: 'step.hint.onLine' },
  { status: 'READY', label: 'step.ready', hint: 'step.hint.packed' },
  { status: 'OUT_FOR_DELIVERY', label: 'step.outForDelivery', hint: 'step.hint.riderOnWay' },
  { status: 'COMPLETED', label: 'step.delivered', hint: 'step.hint.enjoy' },
];

const PICKUP_STEPS: StepDef[] = [
  { status: 'NEW', label: 'step.placed', hint: 'step.hint.sent' },
  { status: 'PREPARING', label: 'step.preparing', hint: 'step.hint.onLine' },
  { status: 'READY', label: 'step.readyPickup', hint: 'step.hint.showToken' },
  { status: 'COMPLETED', label: 'step.pickedUp', hint: 'step.hint.enjoy' },
];

export function trackerSteps(fulfillment: FulfillmentType, tr: Tr = tEn): TrackerStep[] {
  return (fulfillment === 'DELIVERY' ? DELIVERY_STEPS : PICKUP_STEPS).map((s) => ({ status: s.status, label: tr(s.label), hint: tr(s.hint) }));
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
  tr: Tr = tEn,
): string {
  if (order.status === 'CANCELLED') return tr('trk.cancelled');
  // v4.6.1: a scheduled / bulk order the kitchen holds for later is "Scheduled", never "Placed" → "Preparing" early.
  if (order.status === 'NEW' && String(order.kitchenQueue ?? '').toUpperCase() === 'UPCOMING') return tr('step.scheduled');
  const idx = currentStepIndex(order);
  const step = trackerSteps(order.fulfillmentType, tr)[idx];
  return step ? step.label : tr('step.placed');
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
