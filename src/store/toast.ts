import { create } from 'zustand';

export type ToastTone = 'neutral' | 'success' | 'error';

interface ToastState {
  id: number;
  message: string | null;
  tone: ToastTone;
  show: (message: string, tone?: ToastTone) => void;
  hide: () => void;
}

export const useToast = create<ToastState>((set, get) => ({
  id: 0,
  message: null,
  tone: 'neutral',
  show: (message, tone = 'neutral') => set({ message, tone, id: get().id + 1 }),
  hide: () => set({ message: null }),
}));

export const toast = (message: string, tone?: ToastTone) => useToast.getState().show(message, tone);
