import { useQuery, type QueryClient } from '@tanstack/react-query';
import { checkServiceability } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { ServiceabilityResult } from '@/api/types';
import { haptics } from '@/lib/haptics';
import { usePrefs } from '@/store/prefs';
import { toast } from '@/store/toast';
import { tNow } from '@/i18n';

type Where = { pincode?: string | null; lat?: number | null; lng?: number | null };

const PINCODE = /^[1-9]\d{5}$/;
const hasPoint = (w: Where) => typeof w.lat === 'number' && typeof w.lng === 'number';
export const canCheck = (w: Where | null | undefined): w is Where => !!w && (PINCODE.test(w.pincode ?? '') || hasPoint(w));

export const SERVICEABILITY_STALE_MS = 5 * 60_000;

function options(storeCode: string, where: Where) {
  return {
    queryKey: queryKeys.serviceability(storeCode, where.pincode ?? '', where.lat ?? null, where.lng ?? null),
    queryFn: () =>
      checkServiceability({
        storeCode,
        pincode: PINCODE.test(where.pincode ?? '') ? where.pincode : null,
        lat: where.lat ?? null,
        lng: where.lng ?? null,
      }),
    staleTime: SERVICEABILITY_STALE_MS,
  };
}

/**
 * Live delivery-zone check for an address. `data`: the result, or null when
 * this server cannot tell (v3.0) — in which case the app never blocks.
 */
export function useServiceability(storeCode: string | null | undefined, where: Where | null | undefined, enabled = true) {
  return useQuery({
    ...options(storeCode ?? '', where ?? { pincode: '' }),
    enabled: enabled && !!storeCode && canCheck(where),
    retry: false,
  });
}

/** One-shot check (cached 5 min). Returns null when unknown — network trouble never blocks an order. */
export async function ensureServiceable(
  qc: QueryClient,
  storeCode: string,
  where: Where,
): Promise<ServiceabilityResult | null> {
  try {
    return await qc.fetchQuery(options(storeCode, where));
  } catch {
    return null;
  }
}

export function isUnserviceable(result: ServiceabilityResult | null | undefined): result is ServiceabilityResult {
  return !!result && result.serviceable === false;
}

/** The never-a-dead-end fallback: same kitchen, Self-Pickup. */
export function useSwitchToPickup() {
  const setFulfillment = usePrefs((s) => s.setFulfillment);
  return () => {
    setFulfillment('SELF_PICKUP');
    haptics.success();
    toast(tNow('zone.switchedPickup'), 'success');
  };
}

