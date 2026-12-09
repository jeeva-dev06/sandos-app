import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import type { FulfillmentType } from '@/api/types';
import { StorageKeys } from '@/lib/storageKeys';

export type ThemePreference = 'light' | 'dark';

interface PrefsState {
  theme: ThemePreference;
  fulfillment: FulfillmentType;
  storeCode: string | null;
  addressId: number | null;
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
      setTheme: (theme) => set({ theme }),
      setFulfillment: (fulfillment) => set({ fulfillment }),
      setStoreCode: (storeCode) => set({ storeCode }),
      setAddressId: (addressId) => set({ addressId }),
    }),
    {
      name: StorageKeys.prefs,
      storage: createJSONStorage(() => AsyncStorage),
      version: 1,
      partialize: ({ theme, fulfillment, storeCode, addressId }) => ({ theme, fulfillment, storeCode, addressId }),
    },
  ),
);
