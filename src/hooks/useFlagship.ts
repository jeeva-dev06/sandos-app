/** v4.0 data hooks. Each answers `data === null` on a server without the route. */
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  activatePlan,
  deleteCreation,
  fetchChat,
  fetchDishPhotos,
  fetchPlans,
  fetchSavedCreations,
  fetchSupportTickets,
  fetchWallet,
  openSupportTicket,
  saveCreation,
  sendChat,
} from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { LoyaltyTier, SavedCreationInput, SavedCreationsResponse, SupportTicketBody, SupportTicketsResponse } from '@/api/types';
import { useSession } from '@/store/session';
import { appendChat } from './useLiveOrders';
import { useIsAuthed } from './useAccount';
import { useRewards } from './useRewards';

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

export function useDishPhotos(menuItemId: number | null | undefined, enabled = true) {
  return useQuery({
    queryKey: queryKeys.dishPhotos(menuItemId ?? 0),
    queryFn: () => fetchDishPhotos(menuItemId as number),
    enabled: enabled && !!menuItemId,
    staleTime: 5 * 60_000,
    retry: false,
  });
}

export function useWallet() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.wallet, queryFn: fetchWallet, enabled: authed, staleTime: 30_000 });
}

/** Wallet balance from the ledger, else the profile; null when this server has no wallet. */
export function useWalletBalance(): number | null {
  const { data } = useWallet();
  const profile = useSession((s) => s.customer?.walletBalance);
  if (data) return data.balance;
  return typeof profile === 'number' ? profile : null;
}

export function usePlans() {
  return useQuery({ queryKey: queryKeys.plans, queryFn: fetchPlans, staleTime: 60_000 });
}

export function useActivatePlan() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (code: string) => activatePlan(code),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: queryKeys.plans });
      void qc.invalidateQueries({ queryKey: queryKeys.wallet });
      void useSession.getState().refreshProfile();
    },
  });
}

/** Active Sandos Pass / Lunch Pack, if any. */
export function useActivePlans() {
  const { data } = usePlans();
  const active = data?.active.filter((s) => s.status === 'ACTIVE') ?? [];
  return {
    pass: active.find((s) => s.kind === 'DELIVERY_PASS') ?? null,
    pack: active.find((s) => s.kind === 'MEAL_PACK' && (s.mealsRemaining ?? 0) > 0) ?? null,
  };
}

/** The customer's tier: rewards (v4.0), else the profile, else Bronze. */
export function useLoyaltyTier(): LoyaltyTier {
  const { data } = useRewards();
  const profileTier = useSession((s) => s.customer?.loyaltyTier);
  return data?.tier ?? profileTier ?? 'BRONZE';
}

export function useChat(orderId: number, enabled: boolean) {
  return useQuery({ queryKey: queryKeys.chat(orderId), queryFn: () => fetchChat(orderId), enabled, staleTime: 15_000 });
}

export function useSendChat(orderId: number) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (text: string) => sendChat(orderId, text),
    onSuccess: (message) => appendChat(qc, orderId, message),
  });
}

export function useSupportTickets(orderId: number, enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.support(orderId),
    queryFn: () => fetchSupportTickets(orderId),
    enabled,
    staleTime: 15_000,
    // Real-time-ish status while a ticket is open.
    refetchInterval: (q) => ((q.state.data?.tickets ?? []).some((t) => t.status === 'OPEN' || t.status === 'IN_REVIEW') ? 20_000 : false),
  });
}

export function useOpenTicket(orderId: number) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: SupportTicketBody) => openSupportTicket(orderId, body),
    onSuccess: (ticket) => {
      qc.setQueryData<SupportTicketsResponse | null>(queryKeys.support(orderId), (prev) => ({
        tickets: [ticket, ...(prev?.tickets ?? []).filter((t) => t.id !== ticket.id)],
      }));
      void qc.invalidateQueries({ queryKey: queryKeys.wallet });
    },
  });
}
