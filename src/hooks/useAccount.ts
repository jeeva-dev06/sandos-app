import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  addFavorites,
  cancelOrder,
  createAddress,
  deleteAddress,
  fetchAddresses,
  fetchFavorites,
  fetchOrder,
  fetchOrders,
  patchMe,
  removeFavorites,
  reviewOrder,
  updateAddress,
} from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type {
  Address,
  AddressInput,
  AddressPatch,
  CustomerOrder,
  FavoritesResponse,
  OrdersResponse,
  ReviewBody,
  UpdateMeBody,
} from '@/api/types';
import { useSession } from '@/store/session';
import { RIDER_POLL_MS } from '@/domain/liveTracker';

export const useIsAuthed = () => useSession((s) => s.status === 'authenticated');

/* Orders */
export function useOrders() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.orders, queryFn: () => fetchOrders(20, 0), enabled: authed });
}

/**
 * How often the tracker re-reads one order. v3.4.0: every ~3 s while the rider is on the way (the socket's
 * fallback for live GPS); otherwise only while the live socket is down and the order is in flight.
 */
export function orderPollInterval(order: Pick<CustomerOrder, 'status'> | undefined, live: boolean): number | false {
  if (order?.status === 'OUT_FOR_DELIVERY') return RIDER_POLL_MS;
  return !live && order && order.status !== 'COMPLETED' && order.status !== 'CANCELLED' ? 20_000 : false;
}

export function useOrder(orderId: number, live = true) {
  const authed = useIsAuthed();
  const qc = useQueryClient();
  return useQuery({
    refetchInterval: (query) => orderPollInterval(query.state.data as CustomerOrder | undefined, live),
    queryKey: queryKeys.order(orderId),
    queryFn: async () => (await fetchOrder(orderId)).order,
    enabled: authed && Number.isFinite(orderId),
    initialData: () => (qc.getQueryData<OrdersResponse>(queryKeys.orders)?.orders ?? []).find((o: any) => o.id === orderId),
    initialDataUpdatedAt: 0,
  });
}

/** Writes a fresh order into both the detail and list caches. */
export function upsertOrderCache(qc: ReturnType<typeof useQueryClient>, order: CustomerOrder): void {
  qc.setQueryData(queryKeys.order(order.id), order);
    qc.setQueryData<OrdersResponse>(queryKeys.orders, (prev) => {
    if (!prev) return prev;
    const exists = (prev.orders ?? []).some((o: any) => o.id === order.id);
    return {
      ...prev,
      orders: exists ? (prev.orders ?? []).map((o: any) => (o.id === order.id ? order : o)) : [order, ...(prev.orders ?? [])],
    };
  });
}

export function useCancelOrder(orderId: number) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (reason?: string) => cancelOrder(orderId, reason ? { reason } : {}),
    onSuccess: ({ order }) => upsertOrderCache(qc, order),
  });
}

export function useReviewOrder(orderId: number) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: ReviewBody) => reviewOrder(orderId, body),
    onSuccess: (res) => {
      const cur = qc.getQueryData<CustomerOrder>(queryKeys.order(orderId));
      if (cur) upsertOrderCache(qc, { ...cur, hasReview: true, review: res?.review ?? cur.review ?? null });
      else void qc.invalidateQueries({ queryKey: queryKeys.orders });
    },
  });
}

/* Favorites */
export function useFavorites() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.favorites, queryFn: fetchFavorites, enabled: authed });
}

export function useToggleFavorite() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ menuItemId, on }: { menuItemId: number; on: boolean }) =>
      on ? addFavorites([menuItemId]) : removeFavorites([menuItemId]),
    onMutate: async ({ menuItemId, on }) => {
      await qc.cancelQueries({ queryKey: queryKeys.favorites });
      const prev = qc.getQueryData<FavoritesResponse>(queryKeys.favorites);
      const ids = new Set(prev?.menuItemIds ?? []);
      if (on) ids.add(menuItemId);
      else ids.delete(menuItemId);
      qc.setQueryData<FavoritesResponse>(queryKeys.favorites, { menuItemIds: [...ids] });
      return { prev };
    },
    onError: (_e, _v, ctx) => {
      if (ctx?.prev) qc.setQueryData(queryKeys.favorites, ctx.prev);
    },
    onSuccess: (res) => {
      if (res?.menuItemIds) qc.setQueryData(queryKeys.favorites, res);
    },
  });
}

/* Addresses */
export function useAddresses() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.addresses, queryFn: fetchAddresses, enabled: authed });
}

export function useSaveAddress() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id?: number; input: AddressInput | AddressPatch }) =>
      id ? updateAddress(id, input) : createAddress(input as AddressInput),
    onSuccess: (saved) => {
      qc.setQueryData<Address[]>(queryKeys.addresses, (prev = []) => {
        const others = prev
          .filter((a: any) => a.id !== saved.id)
          .map((a: any) => (saved.isDefault ? { ...a, isDefault: false } : a));
        return [saved, ...others].sort((a: any, b: any) => Number(b.isDefault) - Number(a.isDefault));
      });
    },
  });
}

export function useDeleteAddress() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => deleteAddress(id),
    onSuccess: (_r, id) => {
      qc.setQueryData<Address[]>(queryKeys.addresses, (prev = []) => prev.filter((a: any) => a.id !== id));
      void qc.invalidateQueries({ queryKey: queryKeys.addresses });
    },
  });
}

/* Profile */
export function useUpdateMe() {
  const setCustomer = useSession((s) => s.setCustomer);
  return useMutation({ mutationFn: (body: UpdateMeBody) => patchMe(body), onSuccess: setCustomer });
}
