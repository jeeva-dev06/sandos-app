import { create } from 'zustand';
import { fetchMe, logoutRequest } from '@/api/endpoints';
import type { CustomerProfile, VerifyOtpResponse } from '@/api/types';
import { sessionEnded } from '@/auth/events';
import { clearTokens, getRefreshToken, hasSession, setTokens } from '@/auth/tokenStorage';
import { ApiError } from '@/api/client';

export type SessionStatus = 'loading' | 'guest' | 'authenticated';

interface SessionState {
  status: SessionStatus;
  customer: CustomerProfile | null;
  bootstrap: () => Promise<void>;
  signIn: (res: VerifyOtpResponse) => Promise<void>;
  signOut: () => Promise<void>;
  setCustomer: (c: CustomerProfile) => void;
  refreshProfile: () => Promise<void>;
}

export const useSession = create<SessionState>((set, get) => ({
  status: 'loading',
  customer: null,

  bootstrap: async () => {
    const has = await hasSession();
    set({ status: has ? 'authenticated' : 'guest' });
    if (has) void get().refreshProfile();
  },

  signIn: async (res) => {
    await setTokens(res.accessToken, res.refreshToken);
    set({ status: 'authenticated', customer: res.customer });
  },

  /** Revokes server-side (best effort) and ALWAYS wipes secure storage. */
  signOut: async () => {
    const refreshToken = (await getRefreshToken()) ?? undefined;
    try {
      await logoutRequest(refreshToken);
    } catch {
      /* offline or already revoked — local wipe still happens */
    }
    await clearTokens();
    set({ status: 'guest', customer: null });
    sessionEnded.emit('logout');
  },

  setCustomer: (customer) => set({ customer }),

  refreshProfile: async () => {
    try {
      const customer = await fetchMe();
      set({ customer, status: 'authenticated' });
    } catch (e) {
      if (e instanceof ApiError && e.isUnauthorized) set({ status: 'guest', customer: null });
    }
  },
}));

// Any credential wipe (refresh failure, server change) drops the UI to guest.
sessionEnded.on((reason) => {
  if (reason !== 'logout') useSession.setState({ status: 'guest', customer: null });
});
