import { create } from 'zustand';

/**
 * This device's seat in a v4.0 group cart: the code, the name picks are added
 * under, and the edit key the server returned for each line this device added
 * (`POST …/items` → `{itemId, editKey}`, sent back as `X-Edit-Key` to remove
 * it). In memory only: edit keys are bearer-style credentials, so they never
 * touch AsyncStorage and are gone when the app restarts or the session ends.
 */
export interface GroupSeat {
  code: string;
  name: string;
  /** itemId → editKey */
  editKeys: Record<number, string>;
}

interface GroupState {
  seat: GroupSeat | null;
  join: (code: string, name: string) => void;
  rememberKey: (itemId: number, editKey: string) => void;
  forgetKey: (itemId: number) => void;
  leave: () => void;
}

export const useGroupSeat = create<GroupState>()((set) => ({
  seat: null,
  join: (code, name) =>
    set((s) => ({ seat: { code, name, editKeys: s.seat?.code === code ? s.seat.editKeys : {} } })),
  rememberKey: (itemId, editKey) =>
    set((s) => (s.seat ? { seat: { ...s.seat, editKeys: { ...s.seat.editKeys, [itemId]: editKey } } } : s)),
  forgetKey: (itemId) =>
    set((s) => {
      if (!s.seat) return s;
      const { [itemId]: _gone, ...rest } = s.seat.editKeys;
      return { seat: { ...s.seat, editKeys: rest } };
    }),
  leave: () => set({ seat: null }),
}));
