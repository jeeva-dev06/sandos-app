import { create } from 'zustand';
import type { WsRiderLocation } from '@/api/types';

/** Whether the `/ws/app` live-tracking socket is currently connected. */
export const useLiveStatus = create<{ connected: boolean; set: (c: boolean) => void }>((set) => ({
  connected: false,
  set: (connected) => set({ connected }),
}));

/** `RIDER_LOCATION {lat, lng, at}` — `at` is the server's UTC ISO time of the fix. */
export type RiderFix = Pick<WsRiderLocation, 'lat' | 'lng' | 'at'> & { etaMins?: number | null };

/** Latest rider position per order, from v4.0 `RIDER_LOCATION` frames (memory only, never persisted). */
export const useRiderFixes = create<{
  byOrder: Record<number, RiderFix>;
  set: (orderId: number, fix: RiderFix) => void;
  clear: () => void;
}>((set) => ({
  byOrder: {},
  set: (orderId, fix) => set((s) => ({ byOrder: { ...s.byOrder, [orderId]: fix } })),
  clear: () => set({ byOrder: {} }),
}));

/**
 * v3.4.0 hidden server panel: "Preview simulated rider motion" animates a demo rider along the route on this
 * phone only, to try the live tracker without the Rider app. Off by default and never persisted, so a real
 * customer always sees live rider GPS only.
 */
export const useRiderPreview = create<{ simulate: boolean; setSimulate: (on: boolean) => void }>((set) => ({
  simulate: false,
  setSimulate: (simulate) => set({ simulate }),
}));
