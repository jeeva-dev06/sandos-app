import type { FulfillmentType, KitchenLoad, StoreBranch } from '@/api/types';
import { tEn, type Tr } from '@/i18n/translate';

/** Pickup is faster than delivery: no ride. Used only when the server sends no live pickup ETA. */
export function fallbackPickupMins(store: Pick<StoreBranch, 'estimatedDeliveryMins'>): number {
  return Math.max(10, Math.round(store.estimatedDeliveryMins * 0.5));
}

/** Live ETA for the chosen mode (v3.1), else the branch's static estimate. */
export function liveEtaMins(
  store: Pick<StoreBranch, 'estimatedDeliveryMins' | 'livePickupEtaMins' | 'liveDeliveryEtaMins'>,
  fulfillment: FulfillmentType,
): number {
  const live = fulfillment === 'DELIVERY' ? store.liveDeliveryEtaMins : store.livePickupEtaMins;
  if (typeof live === 'number' && Number.isFinite(live) && live > 0) return Math.round(live);
  return fulfillment === 'DELIVERY' ? store.estimatedDeliveryMins : fallbackPickupMins(store);
}

export type PulseTone = 'veg' | 'amber' | 'accent';

export interface KitchenPulse {
  load: KitchenLoad;
  title: string;
  etaMins: number;
  /** "Kitchen Fast · ~18 mins" */
  label: string;
  tone: PulseTone;
  activeOrders: number | null;
}

const PULSE: Record<KitchenLoad, { title: string; tone: PulseTone }> = {
  LOW: { title: 'Kitchen Fast', tone: 'veg' },
  MODERATE: { title: 'Steady Rush', tone: 'amber' },
  BUSY: { title: 'Peak Kitchen', tone: 'accent' },
};

/**
 * Honest live kitchen status from the KDS load — or null on a server that
 * does not report it (we never invent a countdown).
 */
export function kitchenPulse(store: StoreBranch | null | undefined, fulfillment: FulfillmentType, tr: Tr = tEn): KitchenPulse | null {
  const load = store?.liveKitchenLoad;
  if (!store || !load || !(load in PULSE)) return null;
  const { tone } = PULSE[load];
  const title = tr(`pulse.${load}`);
  const etaMins = liveEtaMins(store, fulfillment);
  return {
    load,
    title,
    etaMins,
    label: tr('pulse.label', { title, n: etaMins }),
    tone,
    activeOrders: typeof store.activeKitchenOrders === 'number' ? store.activeKitchenOrders : null,
  };
}
