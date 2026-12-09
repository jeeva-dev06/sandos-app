import type { ReactElement, ReactNode } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ThemeProvider } from '@/theme/ThemeProvider';

export function testQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: Infinity, staleTime: Infinity }, mutations: { retry: false, gcTime: Infinity } },
  });
}

export async function renderWithProviders(ui: ReactElement, client: QueryClient = testQueryClient()) {
  const Wrapper = ({ children }: { children: ReactNode }) => (
    <SafeAreaProvider initialMetrics={{ frame: { x: 0, y: 0, width: 390, height: 844 }, insets: { top: 0, left: 0, right: 0, bottom: 0 } }}>
      <QueryClientProvider client={client}>
        <ThemeProvider>{children}</ThemeProvider>
      </QueryClientProvider>
    </SafeAreaProvider>
  );
  const utils = await render(ui, { wrapper: Wrapper });
  return { ...utils, client };
}

/** Seeds stores + catalog so screens mount with zero background network. */
export function seedBrowse(client: QueryClient): QueryClient {
  // Imported lazily to keep this helper free of module-order side effects.
  const { catalog, store } = jest.requireActual('./fixtures') as typeof import('./fixtures');
  const { queryKeys } = jest.requireActual('@/api/queryClient') as typeof import('@/api/queryClient');
  client.setQueryData(queryKeys.stores, [store]);
  client.setQueryData(queryKeys.catalog(store.code), catalog);
  return client;
}
