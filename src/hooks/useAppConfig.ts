import { useQuery } from '@tanstack/react-query';
import { fetchAppConfig } from '@/api/endpoints';
import { Platform } from 'react-native';
import Constants from 'expo-constants';

const queryKeys = {
  config: ['app-config'] as const,
};

export function useAppConfig() {
  const version = Constants.expoConfig?.version || '1.0.0';
  return useQuery({
    queryKey: queryKeys.config,
    queryFn: () => fetchAppConfig(Platform.OS, version),
    staleTime: 5 * 60_000,
    retry: 2, // Non-blocking if completely unreachable.
  });
}
