import { useEffect, useRef, useState } from 'react';
import { useQueryClient, type QueryClient } from '@tanstack/react-query';
import { queryKeys } from '@/api/queryClient';
import { refreshAccessToken } from '@/api/client';
import { OrderSocket, type SocketFactory } from '@/api/socket';
import type { CustomerOrder, OrderMessage, OrderMessagesResponse, WsServerEvent } from '@/api/types';
import { getAccessToken } from '@/auth/tokenStorage';
import { useServerConfig } from '@/config/serverUrl';
import { applyStatus } from '@/domain/tracker';
import { haptics } from '@/lib/haptics';
import { useLiveStatus, useRiderFixes } from '@/store/live';
import { riderFixOf, withRiderFix } from '@/domain/liveTracker';
import { useSession } from '@/store/session';
import { updateLiveProgress } from '@/lib/liveProgress';
import { upsertOrderCache } from './useAccount';

/** Adds a quick-chat message to its order's thread (deduped by id, oldest first; presets kept). */
export function appendMessage(qc: QueryClient, orderId: number, message: OrderMessage): void {
  qc.setQueryData<OrderMessagesResponse | null>(queryKeys.messages(orderId), (prev) => {
    const list = prev?.messages ?? [];
    const presets = prev?.presets ?? [];
    if (list.some((m) => m.id === message.id)) return prev ?? { messages: list, presets };
    const messages = [...list, message].sort((a, b) =>
      a.createdAtIst < b.createdAtIst ? -1 : a.createdAtIst > b.createdAtIst ? 1 : a.id - b.id,
    );
    return { messages, presets };
  });
}

/** Applies one live KDS event to the React Query caches. */
export function applyLiveEvent(qc: QueryClient, ev: WsServerEvent): void {
  if (ev.event === 'READY') return;
  if (ev.event === 'RIDER_LOCATION') {
    const fix = riderFixOf(ev);
    if (!fix) return;
    useRiderFixes.getState().set(ev.orderId, { lat: fix.lat, lng: fix.lng, at: ev.at, etaMins: ev.etaMins ?? null });
    // Move the rider in the cached order straight away (the v4.4 frame also carries the whole order).
    const cur = ev.order ?? qc.getQueryData<CustomerOrder>(queryKeys.order(ev.orderId));
    if (cur) upsertOrderCache(qc, withRiderFix(cur, fix, ev.etaMins));
    return;
  }
  if (ev.event === 'ORDER_MESSAGE') {
    appendMessage(qc, ev.orderId, ev.message);
    return;
  }
  if (ev.event === 'PICKUP_ARRIVAL_SIGNAL') {
    // Echo of this customer's own signal (the KDS got the same frame).
    const cur = qc.getQueryData<CustomerOrder>(queryKeys.order(ev.orderId));
    if (cur) upsertOrderCache(qc, { ...cur, pickupArrivalSignal: ev.signal, pickupArrivalAtIst: cur.pickupArrivalAtIst ?? null });
    return;
  }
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
  else if (ev.event === 'NEW_ORDER' || ev.event === 'ORDER_UPDATED' || ev.event === 'ORDER_ADDON') {
    // These always carry `order` from a v4.0 server; without it, refetch.
    void qc.invalidateQueries({ queryKey: queryKeys.order(ev.orderId) });
    return;
  }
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
        if (ev.event === 'STATUS_UPDATED' || ev.event === 'ORDER_CANCELLED' || ev.event === 'NEW_ORDER') {
          // Lock-screen progress follows the cached order (no-op without notification support).
          const o = qc.getQueryData<CustomerOrder>(queryKeys.order(ev.orderId)) ?? ev.order;
          if (o) void updateLiveProgress(o).catch(() => undefined);
        }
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
