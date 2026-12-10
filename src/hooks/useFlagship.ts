/** v4.0 data hooks (sandos-backend 11429a2). Each answers `data === null` on a server without the route. */
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  activateSubscription,
  deleteCreation,
  fetchFlashDrops,
  fetchMySubscriptions,
  fetchMySupportTickets,
  fetchOrderMessages,
  fetchPlans,
  fetchSavedCreations,
  fetchWallet,
  openSupportTicket,
  saveCreation,
  sendOrderMessage,
} from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type {
  LoyaltyTier,
  SavedCreationInput,
  SavedCreationsResponse,
  Subscription,
  SupportTicket,
  SupportTicketBody,
  SupportTicketsResponse,
} from '@/api/types';
import { useSession } from '@/store/session';
import { appendMessage } from './useLiveOrders';
import { useIsAuthed } from './useAccount';

export function useFlashDrops(storeCode: string | null | undefined) {
  return useQuery({
    queryKey: queryKeys.flashDrops(storeCode ?? ''),
    queryFn: () => fetchFlashDrops(storeCode as string),
    enabled: !!storeCode,
    staleTime: 30_000,
  });
}

export function useSavedCreations() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.savedCreations, queryFn: fetchSavedCreations, enabled: authed, staleTime: 60_000 });
}

export function useSaveCreation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: SavedCreationInput) => saveCreation(input),
    onSuccess: (created) => {
      if (!created) return;
      qc.setQueryData<SavedCreationsResponse | null>(queryKeys.savedCreations, (prev) => ({
        creations: [created, ...(prev?.creations ?? []).filter((c) => c.id !== created.id)],
      }));
    },
  });
}

export function useDeleteCreation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => deleteCreation(id),
    onMutate: (id) => {
      qc.setQueryData<SavedCreationsResponse | null>(queryKeys.savedCreations, (prev) =>
        prev ? { creations: prev.creations.filter((c) => c.id !== id) } : prev,
      );
    },
    onSettled: () => void qc.invalidateQueries({ queryKey: queryKeys.savedCreations }),
  });
}

export function useWallet() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.wallet, queryFn: fetchWallet, enabled: authed, staleTime: 30_000 });
}

/** Wallet balance from GET /wallet, else GET /me; null when this server has no wallet. */
export function useWalletBalance(): number | null {
  const { data } = useWallet();
  const profile = useSession((s) => s.customer?.walletBalance);
  if (data) return data.walletBalance;
  return typeof profile === 'number' ? profile : null;
}

export function usePlans() {
  return useQuery({ queryKey: queryKeys.plans, queryFn: fetchPlans, staleTime: 5 * 60_000 });
}

export function useMySubscriptions() {
  const authed = useIsAuthed();
  return useQuery({
    queryKey: queryKeys.mySubscriptions,
    queryFn: fetchMySubscriptions,
    enabled: authed,
    staleTime: 60_000,
  });
}

export function useActivateSubscription() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (planCode: string) => activateSubscription(planCode, 'WALLET'),
    onSuccess: ({ walletBalance }) => {
      void qc.invalidateQueries({ queryKey: queryKeys.mySubscriptions });
      void qc.invalidateQueries({ queryKey: queryKeys.wallet });
      const customer = useSession.getState().customer;
      if (customer) useSession.getState().setCustomer({ ...customer, walletBalance });
      void useSession.getState().refreshProfile();
    },
  });
}

/** Active Sandos Pass / meal pack with credits left, from GET /subscriptions/me (else GET /me). */
export function useActivePlans(): { pass: Subscription | null; pack: Subscription | null } {
  const { data } = useMySubscriptions();
  const fromProfile = useSession((s) => s.customer?.activeSubscriptions);
  const active = (data?.active ?? fromProfile ?? []).filter((s) => s.status === 'ACTIVE');
  return {
    pass: active.find((s) => s.plan.planType === 'FREE_DELIVERY_PASS') ?? null,
    pack: active.find((s) => s.plan.planType === 'MEAL_PACK' && (s.remainingMeals ?? 0) > 0) ?? null,
  };
}

/** The customer's tier from GET /me (`loyaltyTier`), else Bronze. */
export function useLoyaltyTier(): LoyaltyTier {
  return useSession((s) => s.customer?.loyaltyTier) ?? 'BRONZE';
}

export function useOrderMessages(orderId: number, enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.messages(orderId),
    queryFn: () => fetchOrderMessages(orderId),
    enabled,
    staleTime: 15_000,
  });
}

export function useSendOrderMessage(orderId: number) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: string) => sendOrderMessage(orderId, body),
    onSuccess: (message) => appendMessage(qc, orderId, message),
  });
}

/** Every ticket of the customer (GET /support); polls while any is still OPEN. */
export function useMySupportTickets(enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.support,
    queryFn: fetchMySupportTickets,
    enabled,
    staleTime: 15_000,
    refetchInterval: (q) => ((q.state.data?.tickets ?? []).some((t) => t.status === 'OPEN') ? 20_000 : false),
  });
}

export const ticketsForOrder = (data: SupportTicketsResponse | null | undefined, orderId: number): SupportTicket[] =>
  (data?.tickets ?? []).filter((t) => t.orderId === orderId);

export function useOpenTicket(orderId: number) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: SupportTicketBody) => openSupportTicket(orderId, body),
    onSuccess: (ticket) => {
      qc.setQueryData<SupportTicketsResponse | null>(queryKeys.support, (prev) => ({
        tickets: [ticket, ...(prev?.tickets ?? []).filter((t) => t.id !== ticket.id)],
      }));
    },
  });
}
