import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { fetchNotifications, markAllNotificationsRead } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { NotificationsResponse } from '@/api/types';
import { useIsAuthed } from './useAccount';

/** Inbox for the signed-in customer. `data === null` means this server has no inbox (v3.0). */
export function useNotifications() {
  const authed = useIsAuthed();
  return useQuery({
    queryKey: queryKeys.notifications,
    queryFn: () => fetchNotifications(50, 0),
    enabled: authed,
    staleTime: 30_000,
    refetchInterval: 90_000,
  });
}

export function useUnreadCount(): number {
  const { data } = useNotifications();
  if (!data) return 0;
  return Math.max(0, data.unreadCount ?? data.notifications.filter((n) => !n.isRead).length);
}

export function useMarkAllRead() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: markAllNotificationsRead,
    onMutate: async () => {
      await qc.cancelQueries({ queryKey: queryKeys.notifications });
      const prev = qc.getQueryData<NotificationsResponse | null>(queryKeys.notifications);
      if (prev) {
        qc.setQueryData<NotificationsResponse>(queryKeys.notifications, {
          notifications: prev.notifications.map((n) => ({ ...n, isRead: true })),
          unreadCount: 0,
        });
      }
      return { prev };
    },
    onError: (_e, _v, ctx) => {
      if (ctx?.prev) qc.setQueryData(queryKeys.notifications, ctx.prev);
    },
    onSettled: () => void qc.invalidateQueries({ queryKey: queryKeys.notifications }),
  });
}
