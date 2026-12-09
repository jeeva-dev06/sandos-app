import { create } from 'zustand';

export interface Banner {
  id: number;
  title: string;
  body: string;
  /** Where a tap goes (e.g. the live tracker), or null for an informational banner. */
  href: `/tracker/${number}` | null;
}

interface BannerState {
  current: Banner | null;
  seq: number;
  show: (b: Omit<Banner, 'id'>) => void;
  hide: () => void;
}

export const useBanner = create<BannerState>((set, get) => ({
  current: null,
  seq: 0,
  show: (b) => {
    const id = get().seq + 1;
    set({ seq: id, current: { ...b, id } });
  },
  hide: () => set({ current: null }),
}));
