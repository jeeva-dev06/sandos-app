import { create } from 'zustand';

/**
 * This device's seat in a group cart. In memory only: the member secret is a
 * bearer-style credential for editing one person's picks, so it never touches
 * AsyncStorage and is gone when the app restarts or the session ends.
 */
export interface GroupSeat {
  code: string;
  memberId: number;
  memberSecret: string;
  name: string;
}

interface GroupState {
  seat: GroupSeat | null;
  join: (seat: GroupSeat) => void;
  leave: () => void;
}

export const useGroupSeat = create<GroupState>()((set) => ({
  seat: null,
  join: (seat) => set({ seat }),
  leave: () => set({ seat: null }),
}));
