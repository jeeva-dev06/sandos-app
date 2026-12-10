import { create } from 'zustand';
import { DEFAULT_EXTRAS, type ExtrasState } from '@/domain/checkoutExtras';

/**
 * Precision-checkout choices (cutlery, dips, wallet, gift, GST…). Shared by the
 * checkout cards and the live /quote request. Kept in memory only: recipient
 * phones and company GSTINs never touch AsyncStorage.
 */
interface ExtrasStore extends ExtrasState {
  patch: (p: Partial<ExtrasState>) => void;
  reset: () => void;
}

export const useCheckoutExtras = create<ExtrasStore>()((set) => ({
  ...DEFAULT_EXTRAS,
  patch: (p) => set(p),
  reset: () => set(DEFAULT_EXTRAS),
}));

/** The plain state (no actions), for shallow selectors and request building. */
export function extrasSnapshot(s: ExtrasState): ExtrasState {
  const out = {} as Record<keyof ExtrasState, unknown>;
  for (const k of Object.keys(DEFAULT_EXTRAS) as (keyof ExtrasState)[]) out[k] = s[k];
  return out as unknown as ExtrasState;
}
