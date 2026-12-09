import { useEffect, useRef, useState } from 'react';
import { useQueryClient, type QueryClient } from '@tanstack/react-query';
import { queryKeys } from '@/api/queryClient';
import { refreshAccessToken } from '@/api/client';
import { OrderSocket, type SocketFactory } from '@/api/socket';
import type { CustomerOrder, WsServerEvent } from '@/api/types';
import { getAccessToken } from '@/auth/tokenStorage';
import { useServerConfig } from '@/config/serverUrl';
import { applyStatus } from '@/domain/tracker';
import { haptics } from '@/lib/haptics';
import { useLiveStatus } from '@/store/live';
import { useSession } from '@/store/session';
import { upsertOrderCache } from './useAccount';

/** Applies one live KDS event to the React Query caches. */
export function applyLiveEvent(qc: QueryClient, ev: WsServerEvent): void {
  if (ev.event === 'READY') return;
  if (ev.event === 'CATALOG_UPDATED' || ev.event === 'OFFERS_UPDATED') {
    // The frame names no branch: the socket only receives its own branch's changes.
    void qc.invalidateQueries({ queryKey: ['catalog'] });
    void qc.invalidateQueries({ queryKey: queryKeys.stores });
    return;
  }
  // Order events also land in the inbox (v3.1).
  void qc.invalidateQueries({ queryKey: queryKeys.notifications });
  if (ev.order) {
    upsertOrderCache(qc, ev.order);
    return;
  }
  const cur = qc.getQueryData<CustomerOrder>(queryKeys.order(ev.orderId));
  if (!cur) {
    void qc.invalidateQueries({ queryKey: queryKeys.orders });
    return;
  }
  let next = cur;
  if (ev.event === 'STATUS_UPDATED') next = applyStatus(cur, ev.status, ev.updatedAtIst);
  else if (ev.event === 'ORDER_CANCELLED') next = applyStatus(cur, 'CANCELLED');
  else if (ev.event === 'ORDER_PAID') next = { ...cur, paymentStatus: ev.paymentStatus };
  else if (ev.event === 'NEW_ORDER') return;
  if (next !== cur) upsertOrderCache(qc, next);
}

/** Keeps one authenticated `/ws/app` socket alive while signed in. */
export function useLiveOrders(factory?: SocketFactory): { connected: boolean } {
  const qc = useQueryClient();
  const authed = useSession((s) => s.status === 'authenticated');
  const baseUrl = useServerConfig((s) => s.baseUrl);
  const [connected, setConnected] = useState(false);
  const socketRef = useRef<OrderSocket | null>(null);

  useEffect(() => {
    if (!authed) return;
    const socket = new OrderSocket({
      baseUrl,
      getToken: getAccessToken,
      onAuthRejected: refreshAccessToken,
      factory,
      onStatusChange: (on) => {
        setConnected(on);
        useLiveStatus.getState().set(on);
      },
      onEvent: (ev) => {
        if (ev.event === 'STATUS_UPDATED' || ev.event === 'ORDER_CANCELLED') haptics.success();
        applyLiveEvent(qc, ev);
      },
      onReconnect: () => {
        // HTTP catch-up for anything missed while disconnected.
        void qc.invalidateQueries({ queryKey: queryKeys.orders });
        void qc.invalidateQueries({ queryKey: ['order'] });
      },
    });
    socketRef.current = socket;
    socket.start();
    return () => {
      socket.stop();
      socketRef.current = null;
    };
  }, [authed, baseUrl, qc, factory]);

  return { connected };
}
