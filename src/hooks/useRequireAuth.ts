import { useCallback } from 'react';
import { router } from 'expo-router';
import { useSession } from '@/store/session';

/** Runs `action` when signed in; otherwise opens the OTP sheet first. */
export function useRequireAuth() {
  const authed = useSession((s) => s.status === 'authenticated');
  return useCallback(
    (action: () => void, reason?: string) => {
      if (authed) action();
      else router.push({ pathname: '/auth', params: reason ? { reason } : {} });
    },
    [authed],
  );
}
