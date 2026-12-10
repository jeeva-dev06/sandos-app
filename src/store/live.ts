import { create } from 'zustand';
import type { WsRiderLocation } from '@/api/types';

/** Whether the `/ws/app` live-tracking socket is currently connected. */
export const useLiveStatus = create<{ connected: boolean; set: (c: boolean) => void }>((set) => ({
  connected: false,
  set: (connected) => set({ connected }),
}));

export type RiderFix = Pick<WsRiderLocation, 'lat' | 'lng' | 'distanceKm' | 'etaMins' | 'updatedAtIst'>;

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
