import type { CravingStreak, LoyaltyTier, MenuItem, TierProgress } from '@/api/types';

const RANK: Record<LoyaltyTier, number> = { BRONZE: 0, SILVER: 1, GOLD: 2 };
export const TIER_LABEL: Record<LoyaltyTier, string> = { BRONZE: 'Bronze', SILVER: 'Silver', GOLD: 'Gold' };

export const tierAtLeast = (have: LoyaltyTier | null | undefined, need: LoyaltyTier): boolean =>
  RANK[have ?? 'BRONZE'] >= RANK[need];

/** Secret-menu dishes are those gated to a member tier. */
export const isSecretDish = (item: Pick<MenuItem, 'memberTier'>): boolean => !!item.memberTier;

export function canOrderSecret(item: Pick<MenuItem, 'memberTier'>, tier: LoyaltyTier | null | undefined): boolean {
  return !item.memberTier || tierAtLeast(tier, item.memberTier);
}

/**
 * Orders still needed to reach `need`. Uses the server's progress when it
 * describes that step, else null (we never guess a number).
 */
export function ordersToUnlock(need: LoyaltyTier, progress: TierProgress | null | undefined): number | null {
  if (!progress) return null;
  if (tierAtLeast(progress.current, need)) return 0;
  if (progress.next === need) return Math.max(0, progress.ordersToNext);
  return null;
}

/** "SILVER" → 0.0–1.0 share of the way from the current tier to the next (1 at Gold). */
export function tierFraction(progress: TierProgress | null | undefined): number {
  if (!progress || !progress.next) return 1;
  const total = progress.completedOrders + progress.ordersToNext;
  return total > 0 ? Math.min(1, Math.max(0, progress.completedOrders / total)) : 0;
}

export interface StreakView {
  filled: boolean[];
  /** "2/3 orders in 14 days → Free 75 pts" */
  label: string;
  done: boolean;
}

export function streakView(s: CravingStreak | null | undefined): StreakView | null {
  if (!s || !(s.target > 0)) return null;
  const count = Math.min(s.count, s.target);
  return {
    filled: Array.from({ length: s.target }, (_, i) => i < count),
    label: `${count}/${s.target} orders in ${s.windowDays} days → Free ${s.rewardPoints} pts`,
    done: count >= s.target,
  };
}
