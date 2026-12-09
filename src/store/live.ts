import { create } from 'zustand';

/** Whether the `/ws/app` live-tracking socket is currently connected. */
export const useLiveStatus = create<{ connected: boolean; set: (c: boolean) => void }>((set) => ({
  connected: false,
  set: (connected) => set({ connected }),
}));
