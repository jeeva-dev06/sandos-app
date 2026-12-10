import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import { DIETARY_TAGS, type CustomerProfile, type DietaryTag, type SpiceLevel, type UpdateMeBody } from '@/api/types';
import { normaliseGstin } from '@/domain/passport';
import { StorageKeys } from '@/lib/storageKeys';

/**
 * The customer's Dietary & GST Passport. Kept on the device so it works with
 * any server, and mirrored to `PATCH /me` (v4.0 stores it; v3.x ignores the
 * unknown keys). Cleared at sign-out — a shared phone must not keep someone
 * else's diet or company details.
 */
export interface Passport {
  dietaryTags: DietaryTag[];
  defaultSpiceLevel: SpiceLevel | null;
  companyName: string;
  gstin: string;
  flashDropsOptIn: boolean;
}

export const EMPTY_PASSPORT: Passport = {
  dietaryTags: [],
  defaultSpiceLevel: null,
  companyName: '',
  gstin: '',
  flashDropsOptIn: true,
};

const validTags = (tags: unknown): DietaryTag[] =>
  Array.isArray(tags) ? DIETARY_TAGS.filter((t) => tags.includes(t)) : [];

/** Server profile → passport (only fields the server actually sent). */
export function passportFromProfile(c: CustomerProfile | null | undefined): Partial<Passport> {
  if (!c) return {};
  const out: Partial<Passport> = {};
  if (Array.isArray(c.dietaryTags)) out.dietaryTags = validTags(c.dietaryTags);
  if (c.defaultSpiceLevel !== undefined) out.defaultSpiceLevel = c.defaultSpiceLevel ?? null;
  if (typeof c.companyName === 'string') out.companyName = c.companyName;
  if (typeof c.gstin === 'string') out.gstin = c.gstin;
  if (typeof c.flashDropsOptIn === 'boolean') out.flashDropsOptIn = c.flashDropsOptIn;
  return out;
}

export function passportPatch(p: Passport): UpdateMeBody {
  return {
    dietaryTags: p.dietaryTags,
    defaultSpiceLevel: p.defaultSpiceLevel,
    companyName: p.companyName.trim(),
    gstin: normaliseGstin(p.gstin),
    flashDropsOptIn: p.flashDropsOptIn,
  };
}

interface PassportState extends Passport {
  set: (patch: Partial<Passport>) => void;
  toggleTag: (tag: DietaryTag) => void;
  hydrateFrom: (c: CustomerProfile | null | undefined) => void;
  reset: () => void;
}

export const usePassport = create<PassportState>()(
  persist(
    (set) => ({
      ...EMPTY_PASSPORT,
      set: (patch) => set(patch),
      toggleTag: (tag) =>
        set((s) => ({ dietaryTags: s.dietaryTags.includes(tag) ? s.dietaryTags.filter((t) => t !== tag) : [...s.dietaryTags, tag] })),
      // A v4.0 server is the source of truth once it has the fields.
      hydrateFrom: (c) => set(passportFromProfile(c)),
      reset: () => set(EMPTY_PASSPORT),
    }),
    {
      name: StorageKeys.passport,
      storage: createJSONStorage(() => AsyncStorage),
      version: 1,
      partialize: ({ dietaryTags, defaultSpiceLevel, companyName, gstin, flashDropsOptIn }) => ({
        dietaryTags,
        defaultSpiceLevel,
        companyName,
        gstin,
        flashDropsOptIn,
      }),
    },
  ),
);
