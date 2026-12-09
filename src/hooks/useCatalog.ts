import { useEffect, useMemo } from 'react';
import { useQuery } from '@tanstack/react-query';
import { fetchCatalog, fetchStores } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { CatalogResponse, Category, MenuItem, StoreBranch } from '@/api/types';
import { usePrefs } from '@/store/prefs';
import { getCachedCatalog, saveCatalog } from './catalogCache';

/** ETag-aware fetch: a 304 serves the cached copy without re-downloading. */
export async function loadCatalog(storeCode: string): Promise<CatalogResponse> {
  const cached = getCachedCatalog(storeCode);
  const res = await fetchCatalog(storeCode, cached?.etag);
  if (res.notModified) {
    if (cached) return cached.data;
    const fresh = await fetchCatalog(storeCode, null);
    if (fresh.notModified) throw new Error('Catalog unavailable');
    await saveCatalog(storeCode, fresh.data, fresh.etag);
    return fresh.data;
  }
  await saveCatalog(storeCode, res.data, res.etag);
  return res.data;
}

/** Live kitchen pulse refresh while the app is open (v3.1 servers report load per branch). */
export const STORES_REFRESH_MS = 60_000;

export function useStores() {
  return useQuery({
    queryKey: queryKeys.stores,
    queryFn: async () => (await fetchStores()).stores ?? [],
    staleTime: 30_000,
    refetchInterval: STORES_REFRESH_MS,
  });
}

/**
 * The active branch with its freshest live fields: `/stores` is polled for the
 * kitchen pulse; the (ETag-cached) catalog copy is the cold-start fallback.
 */
export function useActiveStore(): StoreBranch | null {
  const code = useActiveStoreCode();
  const { data: stores } = useStores();
  const catalogStore = useCatalog().data?.store ?? null;
  const live = stores?.find((s) => s.code === code) ?? null;
  if (live && catalogStore && live.code === catalogStore.code) return { ...catalogStore, ...live };
  return live ?? catalogStore;
}

/** The branch the customer is ordering from (persisted choice, else the first accepting branch). */
export function useActiveStoreCode(): string | null {
  const saved = usePrefs((s) => s.storeCode);
  const { data: stores } = useStores();
  if (saved && (!stores || stores.some((s) => s.code === saved))) return saved;
  const first = stores?.find((s) => s.isAcceptingOnlineOrders) ?? stores?.[0];
  return first?.code ?? saved ?? null;
}

/** Persists the auto-selected branch so the next cold start can hydrate its cached menu. */
export function usePersistActiveStore(): void {
  const saved = usePrefs((s) => s.storeCode);
  const setStoreCode = usePrefs((s) => s.setStoreCode);
  const active = useActiveStoreCode();
  useEffect(() => {
    if (active && active !== saved) setStoreCode(active);
  }, [active, saved, setStoreCode]);
}

export function useCatalog() {
  const storeCode = useActiveStoreCode();
  const cached = getCachedCatalog(storeCode);
  return useQuery({
    queryKey: queryKeys.catalog(storeCode ?? 'none'),
    queryFn: () => loadCatalog(storeCode as string),
    enabled: !!storeCode,
    initialData: cached?.data,
    // Always silently revalidate a cold-start copy.
    initialDataUpdatedAt: 0,
    staleTime: 60_000,
  });
}

export interface MenuIndex {
  store: StoreBranch | null;
  categories: Category[];
  items: MenuItem[];
  itemsById: Map<number, MenuItem>;
  categoriesById: Map<number, Category>;
  sections: { category: Category; items: MenuItem[] }[];
}

export function indexCatalog(data: CatalogResponse | undefined): MenuIndex {
  const categories = [...(data?.categories ?? [])].sort((a, b) => a.displayOrder - b.displayOrder);
  const items = data?.items ?? [];
  const itemsById = new Map(items.map((i) => [i.id, i]));
  const categoriesById = new Map(categories.map((c) => [c.id, c]));
  const sections = categories
    .map((category) => ({ category, items: items.filter((i) => i.categoryId === category.id) }))
    .filter((s) => s.items.length > 0);
  return { store: data?.store ?? null, categories, items, itemsById, categoriesById, sections };
}

export function useMenu(): MenuIndex & { isLoading: boolean; isError: boolean; refetch: () => void; data?: CatalogResponse } {
  const q = useCatalog();
  const index = useMemo(() => indexCatalog(q.data), [q.data]);
  return { ...index, data: q.data, isLoading: q.isLoading || (!q.data && q.isFetching), isError: q.isError && !q.data, refetch: () => void q.refetch() };
}
