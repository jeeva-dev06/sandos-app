import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import type { FulfillmentType } from '@/api/types';
import { StorageKeys } from '@/lib/storageKeys';

export type ThemePreference = 'light' | 'dark';
export type Locale = 'en' | 'ta';

interface PrefsState {
  theme: ThemePreference;
  fulfillment: FulfillmentType;
  storeCode: string | null;
  addressId: number | null;
  locale: Locale;
  /** DINE_IN table, from a QR scan or typed in. Kept for the visit only (not persisted). */
  tableNumber: string | null;
  /** Pre-order slot picked from the closed-kitchen banner (IST ISO). Not persisted. */
  preorderAt: string | null;
  setPreorderAt: (at: string | null) => void;
  setLocale: (l: Locale) => void;
  setTableNumber: (t: string | null) => void;
  setTheme: (t: ThemePreference) => void;
  setFulfillment: (f: FulfillmentType) => void;
  setStoreCode: (code: string) => void;
  setAddressId: (id: number | null) => void;
}

export const usePrefs = create<PrefsState>()(
  persist(
    (set) => ({
      theme: 'light',
      fulfillment: 'DELIVERY',
      storeCode: null,
      addressId: null,
      locale: 'en',
      tableNumber: null,
      preorderAt: null,
      setPreorderAt: (preorderAt) => set({ preorderAt }),
      setLocale: (locale) => set({ locale }),
      setTableNumber: (tableNumber) => set({ tableNumber }),
      setTheme: (theme) => set({ theme }),
      // Leaving dine-in forgets the table.
      setFulfillment: (fulfillment) => set(fulfillment === 'DINE_IN' ? { fulfillment } : { fulfillment, tableNumber: null }),
      setStoreCode: (storeCode) => set({ storeCode }),
      setAddressId: (addressId) => set({ addressId }),
    }),
    {
      name: StorageKeys.prefs,
      storage: createJSONStorage(() => AsyncStorage),
      version: 2,
      // v1 → v2 adds `locale`; a persisted DINE_IN without its (unpersisted) table falls back to delivery.
      migrate: (persisted) => ({ locale: 'en', ...(persisted as object) }) as PrefsState,
      partialize: ({ theme, fulfillment, storeCode, addressId, locale }) => ({
        theme,
        fulfillment: fulfillment === 'DINE_IN' ? 'DELIVERY' : fulfillment,
        storeCode,
        addressId,
        locale,
      }),
    },
  ),
);
