import { STREAK_WINDOW_DAYS, type CustomerProfile, type LoyaltyTier, type MenuItem } from '@/api/types';
import { tEn, type Tr } from '@/i18n/translate';

const RANK: Record<LoyaltyTier, number> = { BRONZE: 0, SILVER: 1, GOLD: 2 };
export const TIER_LABEL: Record<LoyaltyTier, string> = { BRONZE: 'Bronze', SILVER: 'Silver', GOLD: 'Gold' };

/** The tier's name in the customer's language. */
export const tierLabel = (tier: LoyaltyTier, tr: Tr = tEn): string => tr(`tier.${tier}`);

export const tierAtLeast = (have: LoyaltyTier | null | undefined, need: LoyaltyTier): boolean =>
  RANK[have ?? 'BRONZE'] >= RANK[need];

/** Secret-menu dishes are those gated above BRONZE (`minLoyaltyTier`). */
export const isSecretDish = (item: Pick<MenuItem, 'minLoyaltyTier'>): boolean =>
  !!item.minLoyaltyTier && item.minLoyaltyTier !== 'BRONZE';

/** The server refuses (403) an order below the dish's tier; the app mirrors it to avoid the round trip. */
export function canOrderSecret(item: Pick<MenuItem, 'minLoyaltyTier'>, tier: LoyaltyTier | null | undefined): boolean {
  return !isSecretDish(item) || tierAtLeast(tier, item.minLoyaltyTier ?? 'BRONZE');
}

/** The tier ladder from GET /me (`loyaltyTier`, `completedOrders`, `nextTier`, `ordersToNextTier`). */
export interface TierProgress {
  current: LoyaltyTier;
  next: LoyaltyTier | null;
  ordersToNext: number;
  completedOrders: number;
}

export function tierProgressFromMe(me: CustomerProfile | null | undefined): TierProgress | null {
  if (!me || !me.loyaltyTier) return null;
  return {
    current: me.loyaltyTier,
    next: me.nextTier ?? null,
    ordersToNext: Math.max(0, me.ordersToNextTier ?? 0),
    completedOrders: Math.max(0, me.completedOrders ?? 0),
  };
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

/** 0.0–1.0 share of the way from the current tier to the next (1 at Gold). */
export function tierFraction(progress: TierProgress | null | undefined): number {
  if (!progress || !progress.next) return 1;
  const total = progress.completedOrders + progress.ordersToNext;
  return total > 0 ? Math.min(1, Math.max(0, progress.completedOrders / total)) : 0;
}

/** The craving streak from GET /me (`streakCount`, `streakGoal`, `streakBonusPoints`, `streakEndsAtIst`). */
export interface CravingStreak {
  count: number;
  goal: number;
  bonusPoints: number;
  endsAtIst: string | null;
}

export function streakFromMe(me: CustomerProfile | null | undefined): CravingStreak | null {
  if (!me || typeof me.streakGoal !== 'number' || !(me.streakGoal > 0)) return null;
  return {
    count: Math.max(0, me.streakCount ?? 0),
    goal: me.streakGoal,
    bonusPoints: me.streakBonusPoints ?? 0,
    endsAtIst: me.streakEndsAtIst ?? null,
  };
}

export interface StreakView {
  filled: boolean[];
  /** "2/3 orders in 14 days → Free 75 pts" */
  label: string;
  done: boolean;
}

export function streakView(s: CravingStreak | null | undefined, tr: Tr = tEn): StreakView | null {
  if (!s || !(s.goal > 0)) return null;
  const count = Math.min(s.count, s.goal);
  return {
    filled: Array.from({ length: s.goal }, (_, i) => i < count),
    label: tr('rw.streakLabel', { count, goal: s.goal, days: STREAK_WINDOW_DAYS, n: s.bonusPoints }),
    done: count >= s.goal,
  };
}
