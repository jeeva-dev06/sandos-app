import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import { DIETARY_TAGS, MAX_DIETARY_PREFS, type CustomerProfile, type DietaryTag, type SpiceLevel, type UpdateMeBody } from '@/api/types';
import { normaliseGstin } from '@/domain/passport';
import { StorageKeys } from '@/lib/storageKeys';

/**
 * The customer's Dietary & GST Passport. Kept on the device so it works with
 * any server, and mirrored to `PATCH /me` as `dietaryPrefs`, `defaultSpiceLevel`,
 * `companyName`, `gstin`, `flashDropsOptIn` (v4.0 stores them; v3.x ignores the
 * unknown keys). Cleared at sign-out — a shared phone must not keep someone
 * else's diet or company details.
 */
export interface Passport {
  dietaryPrefs: DietaryTag[];
  defaultSpiceLevel: SpiceLevel | null;
  companyName: string;
  gstin: string;
  flashDropsOptIn: boolean;
}

export const EMPTY_PASSPORT: Passport = {
  dietaryPrefs: [],
  defaultSpiceLevel: null,
  companyName: '',
  gstin: '',
  flashDropsOptIn: true,
};

/** Known tags only (the server answers 422 for any other), at most MAX_DIETARY_PREFS. */
const validTags = (tags: unknown): DietaryTag[] =>
  Array.isArray(tags)
    ? DIETARY_TAGS.filter((t) => tags.some((x) => typeof x === 'string' && x.trim().toUpperCase() === t)).slice(0, MAX_DIETARY_PREFS)
    : [];

/** Server profile → passport (only fields the server actually sent). */
export function passportFromProfile(c: CustomerProfile | null | undefined): Partial<Passport> {
  if (!c) return {};
  const out: Partial<Passport> = {};
  if (Array.isArray(c.dietaryPrefs)) out.dietaryPrefs = validTags(c.dietaryPrefs);
  if (c.defaultSpiceLevel !== undefined) out.defaultSpiceLevel = c.defaultSpiceLevel ?? null;
  if (typeof c.companyName === 'string') out.companyName = c.companyName;
  if (typeof c.gstin === 'string') out.gstin = c.gstin;
  if (typeof c.flashDropsOptIn === 'boolean') out.flashDropsOptIn = c.flashDropsOptIn;
  return out;
}

export function passportPatch(p: Passport): UpdateMeBody {
  return {
    dietaryPrefs: validTags(p.dietaryPrefs),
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
        set((s) => ({
          dietaryPrefs: s.dietaryPrefs.includes(tag)
            ? s.dietaryPrefs.filter((t) => t !== tag)
            : [...s.dietaryPrefs, tag].slice(0, MAX_DIETARY_PREFS),
        })),
      // A v4.0 server is the source of truth once it has the fields.
      hydrateFrom: (c) => set(passportFromProfile(c)),
      reset: () => set(EMPTY_PASSPORT),
    }),
    {
      name: StorageKeys.passport,
      storage: createJSONStorage(() => AsyncStorage),
      version: 2,
      // v1 stored the prefs as `dietaryTags`.
      migrate: (persisted, version) => {
        const { dietaryTags, ...rest } = (persisted ?? {}) as Partial<Passport> & { dietaryTags?: unknown };
        return (version < 2 ? { ...rest, dietaryPrefs: validTags(dietaryTags) } : rest) as Passport;
      },
      partialize: ({ dietaryPrefs, defaultSpiceLevel, companyName, gstin, flashDropsOptIn }) => ({
        dietaryPrefs,
        defaultSpiceLevel,
        companyName,
        gstin,
        flashDropsOptIn,
      }),
    },
  ),
);
