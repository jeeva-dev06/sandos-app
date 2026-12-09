import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { applyReferralCode, fetchRewards } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { RewardsSummary } from '@/api/types';
import { useSession } from '@/store/session';
import { useIsAuthed } from './useAccount';

/** Points, referral code and ledger. `data === null` → this server has no rewards ledger yet (v3.0). */
export function useRewards() {
  const authed = useIsAuthed();
  return useQuery({ queryKey: queryKeys.rewards, queryFn: () => fetchRewards(50), enabled: authed, staleTime: 30_000 });
}

export function useApplyReferral() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (code: string) => applyReferralCode(code),
    onSuccess: (res) => {
      if (res.rewards) qc.setQueryData<RewardsSummary>(queryKeys.rewards, res.rewards);
      else {
        qc.setQueryData<RewardsSummary | null>(queryKeys.rewards, (prev) => (prev ? { ...prev, canApplyReferral: false } : prev));
        void qc.invalidateQueries({ queryKey: queryKeys.rewards });
      }
      void useSession.getState().refreshProfile();
    },
  });
}
