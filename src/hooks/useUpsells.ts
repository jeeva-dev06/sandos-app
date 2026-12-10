import { useMemo } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { fetchUpsells } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { UpsellRequest } from '@/api/types';
import { cartItemIds, cartPreviewTotal } from '@/domain/cart';
import { useCart } from '@/store/cart';
import { usePrefs } from '@/store/prefs';
import { useActiveStoreCode } from './useCatalog';
import { useDebouncedValue } from './useDebouncedValue';

export const UPSELL_DEBOUNCE_MS = 400;

/** The /upsells body (`UpsellIn`) for the current cart + mode. Dine-in asks as pickup (no delivery gap). */
export function useUpsellRequest(): UpsellRequest | null {
  const lines = useCart((s) => s.lines);
  const fulfillmentType = usePrefs((s) => s.fulfillment);
  const storeCode = useActiveStoreCode();
  return useMemo(
    () =>
      storeCode && lines.length
        ? {
            storeCode,
            cartItemIds: cartItemIds(lines),
            fulfillmentType: fulfillmentType === 'DELIVERY' ? 'DELIVERY' : 'SELF_PICKUP',
            currentSubtotal: cartPreviewTotal(lines),
          }
        : null,
    [storeCode, fulfillmentType, lines],
  );
}

/** "Complete your meal" suggestions, re-asked (debounced) whenever the cart or mode changes. */
export function useUpsells() {
  const req = useUpsellRequest();
  const payload = useDebouncedValue(req ? JSON.stringify(req) : '', UPSELL_DEBOUNCE_MS);
  return useQuery({
    queryKey: queryKeys.upsells(payload),
    queryFn: async () => (await fetchUpsells(JSON.parse(payload) as UpsellRequest))?.items ?? null,
    enabled: payload.length > 0,
    placeholderData: keepPreviousData,
    staleTime: 60_000,
    retry: false,
  });
}
