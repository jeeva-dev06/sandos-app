import AsyncStorage from '@react-native-async-storage/async-storage';
import type { CatalogResponse } from '@/api/types';
import { StorageKeys } from '@/lib/storageKeys';

export interface CachedCatalog {
  etag: string | null;
  data: CatalogResponse;
  savedAt: number;
}

const memory = new Map<string, CachedCatalog>();

/**
 * Reads the last catalog for a store from AsyncStorage into memory. Called
 * during splash so Home renders synchronously on cold start.
 */
export async function hydrateCatalogCache(storeCode: string | null): Promise<CachedCatalog | null> {
  if (!storeCode) return null;
  if (memory.has(storeCode)) return memory.get(storeCode) ?? null;
  try {
    const raw = await AsyncStorage.getItem(StorageKeys.catalogPrefix + storeCode);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as CachedCatalog;
    if (!parsed?.data?.items) return null;
    memory.set(storeCode, parsed);
    return parsed;
  } catch {
    return null;
  }
}

export function getCachedCatalog(storeCode: string | null): CachedCatalog | undefined {
  return storeCode ? memory.get(storeCode) : undefined;
}

export async function saveCatalog(storeCode: string, data: CatalogResponse, etag: string | null): Promise<void> {
  const entry: CachedCatalog = { etag, data, savedAt: Date.now() };
  memory.set(storeCode, entry);
  try {
    await AsyncStorage.setItem(StorageKeys.catalogPrefix + storeCode, JSON.stringify(entry));
  } catch {
    /* storage full — memory copy still serves this session */
  }
}

export function __clearCatalogMemory(): void {
  memory.clear();
}
