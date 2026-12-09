import { useQuery, type QueryClient } from '@tanstack/react-query';
import { checkServiceability } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { Address, ServiceabilityResult } from '@/api/types';
import { haptics } from '@/lib/haptics';
import { usePrefs } from '@/store/prefs';
import { toast } from '@/store/toast';

type Where = Pick<Address, 'pincode' | 'lat' | 'lng'>;

export const SERVICEABILITY_STALE_MS = 5 * 60_000;

function options(storeCode: string, where: Where) {
  return {
    queryKey: queryKeys.serviceability(storeCode, where.pincode),
    queryFn: () =>
      checkServiceability({ storeCode, pincode: where.pincode, lat: where.lat ?? null, lng: where.lng ?? null }),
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
    enabled: enabled && !!storeCode && !!where?.pincode,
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
    toast('Switched to Express Self-Pickup', 'success');
  };
}

