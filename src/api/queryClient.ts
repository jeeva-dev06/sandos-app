import { QueryClient } from '@tanstack/react-query';
import { ApiError } from './client';

export const queryKeys = {
  stores: ['stores'] as const,
  catalog: (storeCode: string) => ['catalog', storeCode] as const,
  quote: (payload: string) => ['quote', payload] as const,
  me: ['me'] as const,
  orders: ['orders'] as const,
  order: (id: number) => ['order', id] as const,
  favorites: ['favorites'] as const,
  addresses: ['addresses'] as const,
  notifications: ['notifications'] as const,
  rewards: ['rewards'] as const,
  upsells: (payload: string) => ['upsells', payload] as const,
  /* v4.0 */
  flashDrops: (storeCode: string) => ['flashDrops', storeCode] as const,
  savedCreations: ['savedCreations'] as const,
  wallet: ['wallet'] as const,
  plans: ['plans'] as const,
  mySubscriptions: ['mySubscriptions'] as const,
  messages: (orderId: number) => ['messages', orderId] as const,
  /** GET /support — every ticket of the customer. */
  support: ['support'] as const,
  groupCart: (code: string) => ['groupCart', code] as const,
  serviceability: (storeCode: string, pincode: string, lat: number | null = null, lng: number | null = null) =>
    ['serviceability', storeCode, pincode, lat === null ? null : lat.toFixed(4), lng === null ? null : lng.toFixed(4)] as const,
};

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        gcTime: 10 * 60_000,
        retry: (count, error) => {
          if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false;
          return count < 2;
        },
        refetchOnWindowFocus: false,
      },
      mutations: { retry: false },
    },
  });
}

export const queryClient = createQueryClient();
