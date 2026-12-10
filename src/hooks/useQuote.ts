import { useMemo } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useShallow } from 'zustand/react/shallow';
import { postQuote } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { QuoteRequest } from '@/api/types';
import { toOrderLines } from '@/domain/cart';
import { buildExtras } from '@/domain/checkoutExtras';
import { useCart } from '@/store/cart';
import { extrasSnapshot, useCheckoutExtras } from '@/store/checkoutExtras';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { useActiveStoreCode } from './useCatalog';

/** Builds the exact /quote payload for the current cart & checkout choices. */
export function useQuoteRequest(): QuoteRequest | null {
  const lines = useCart((s) => s.lines);
  const offerCode = useCart((s) => s.offerCode);
  const redeem = useCart((s) => s.redeemPoints);
  const fulfillmentType = usePrefs((s) => s.fulfillment);
  const tableNumber = usePrefs((s) => s.tableNumber);
  const storeCode = useActiveStoreCode();
  const points = useSession((s) => s.customer?.loyaltyPoints ?? 0);
  const authed = useSession((s) => s.status === 'authenticated');
  const extras = useCheckoutExtras(useShallow(extrasSnapshot));

  return useMemo(() => {
    if (!storeCode || lines.length === 0) return null;
    // Wallet and pass/pack credits belong to an account; guests never send them.
    const x = buildExtras(authed ? extras : { ...extras, useWallet: false, useMealPack: false }, fulfillmentType, tableNumber);
    return {
      storeCode,
      fulfillmentType,
      items: toOrderLines(lines),
      offerCode,
      redeemPoints: authed && redeem ? points : 0,
      ...x,
    };
  }, [storeCode, lines, fulfillmentType, tableNumber, offerCode, redeem, points, authed, extras]);
}

/** Server-authoritative pricing; keeps the previous quote on screen while revalidating. */
export function useQuote() {
  const req = useQuoteRequest();
  const payload = req ? JSON.stringify(req) : '';
  return useQuery({
    queryKey: queryKeys.quote(payload),
    queryFn: () => postQuote(req as QuoteRequest),
    enabled: !!req,
    placeholderData: keepPreviousData,
    staleTime: 15_000,
  });
}
