import { useState } from 'react';
import { RefreshControl, ScrollView, Share, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Clipboard from 'expo-clipboard';
import { router } from 'expo-router';
import { Copy, Crown, Flame, Gift, History, Share2, Sparkles, Users } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { LOYALTY_TIERS, type LoyaltyTransaction, type RewardsSummary } from '@/api/types';
import { streakFromMe, tierLabel, streakView, tierAtLeast, tierFraction, tierProgressFromMe, type CravingStreak, type TierProgress } from '@/domain/tiers';
import {
  canApplyReferral,
  pointsTone,
  referralShareMessage,
  signedPoints,
  sortLedger,
  validateReferralCode,
} from '@/domain/rewards';
import { formatIstStamp } from '@/domain/time';
import { useIsAuthed } from '@/hooks/useAccount';
import { useApplyReferral, useRewards } from '@/hooks/useRewards';
import { haptics } from '@/lib/haptics';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { SignInPrompt } from '@/components/SignInPrompt';
import { Button, Card, Divider, EmptyState, ListSkeleton, ScreenHeader, TextField, Txt } from '@/components/ui';
import { useT } from '@/i18n';
import { tNow } from '@/i18n';

export async function copyReferralCode(code: string): Promise<void> {
  try {
    await Clipboard.setStringAsync(code);
    haptics.success();
    toast(tNow('rw.copied', { code }), 'success');
  } catch {
    toast(tNow('rw.copyFailed'), 'error');
  }
}

export async function shareReferralCode(code: string, bonus: number): Promise<void> {
  try {
    await Share.share({ message: referralShareMessage(code, bonus) });
  } catch {
    toast(tNow('rw.shareFailed'), 'error');
  }
}

const TIER_COLOR = { BRONZE: '#B07A4A', SILVER: '#8E9AA6', GOLD: '#D4A017' } as const;

/** Bronze → Silver → Gold ladder with progress to the next tier (GET /me, server-computed). */
function TierCard({ progress }: { progress: TierProgress }) {
  const c = useColors();
  const t = useT();
  const tier = progress.current;
  const next = progress.next;
  const fill = tierFraction(progress);
  return (
    <Card testID="tier-card" style={{ gap: space.sm }}>
      <View style={styles.inline}>
        <Crown size={18} color={TIER_COLOR[tier]} />
        <Txt variant="subheading" testID="tier-name">
          {t('rw.member', { tier: tierLabel(tier, t) })}
        </Txt>
      </View>
      <View style={styles.ladder}>
        {LOYALTY_TIERS.map((rung) => {
          const reached = tierAtLeast(tier, rung);
          return (
            <View key={rung} style={styles.rung} testID={`tier-rung-${rung}`}>
              <View style={[styles.rungDot, { backgroundColor: reached ? TIER_COLOR[rung] : c.cardSunken, borderColor: TIER_COLOR[rung] }]} />
              <Txt variant="caption" tone={reached ? 'ink' : 'subtle'}>
                {tierLabel(rung, t)}
              </Txt>
            </View>
          );
        })}
      </View>
      {next ? (
        <>
          <View style={[styles.track, { backgroundColor: c.cardSunken }]}>
            <View style={{ width: `${fill * 100}%`, height: '100%', borderRadius: radius.pill, backgroundColor: TIER_COLOR[next] }} />
          </View>
          <Txt variant="caption" tone="muted" tabular testID="tier-next">
            {progress.ordersToNext === 1 ? t('rw.toNextOne', { tier: tierLabel(next, t) }) : t('rw.toNext', { n: progress.ordersToNext, tier: tierLabel(next, t) })}
          </Txt>
        </>
      ) : (
        <Txt variant="caption" tone="muted">
          {t('rw.top')}
        </Txt>
      )}
    </Card>
  );
}

/** Craving Streak: N circles, filled per qualifying order in the window. */
function StreakCard({ streak }: { streak: CravingStreak }) {
  const c = useColors();
  const t = useT();
  const v = streakView(streak, t);
  if (!v) return null;
  return (
    <Card testID="streak-card" style={{ gap: space.sm }}>
      <View style={styles.inline}>
        <Flame size={18} color={c.accent} />
        <Txt variant="subheading">{t('rw.streak')}</Txt>
      </View>
      <View style={styles.inline}>
        {v.filled.map((on, i) => (
          <View
            key={i}
            testID={`streak-dot-${i}`}
            accessibilityLabel={on ? t('rw.counted') : t('rw.toGo')}
            style={[styles.streakDot, { backgroundColor: on ? c.accent : c.cardSunken, borderColor: c.accent }]}
          />
        ))}
      </View>
      <Txt variant="caption" tone={v.done ? 'veg' : 'muted'} tabular testID="streak-label">
        {v.done ? t('rw.streakDone', { n: streak.bonusPoints }) : v.label}
      </Txt>
    </Card>
  );
}

function HeroCard({ points, referrals }: { points: number; referrals: number | null }) {
  const c = useColors();
  const t = useT();
  return (
    <View testID="rewards-hero" style={[styles.hero, { backgroundColor: c.ink }]}>
      <View style={styles.inline}>
        <Gift size={18} color={c.amber} />
        <Txt variant="micro" color={c.amber}>
          {t('profile.rewardsCaps')}
        </Txt>
      </View>
      <Txt variant="display" color={c.inverseInk} tabular style={{ fontSize: 40, lineHeight: 46 }} testID="rewards-balance">
        {points}
        <Txt variant="body" color={c.inverseInk}>
          {t('profile.points')}
        </Txt>
      </Txt>
      <View style={[styles.inline, { justifyContent: 'space-between' }]}>
        <Txt variant="caption" color={c.inverseInk} style={{ opacity: 0.8 }} tabular>
          {t('rw.pointValue')}
        </Txt>
        {referrals !== null ? (
          <View style={styles.inline} testID="referral-count">
            <Users size={14} color={c.amber} />
            <Txt variant="caption" color={c.amber} tabular>
              {t('rw.referred', { n: referrals })}
            </Txt>
          </View>
        ) : null}
      </View>
    </View>
  );
}

function ReferCard({ rewards }: { rewards: RewardsSummary }) {
  const c = useColors();
  const t = useT();
  return (
    <Card style={{ gap: space.sm }} testID="refer-card">
      <View style={styles.inline}>
        <Sparkles size={18} color={c.accent} />
        <Txt variant="subheading">{t('rw.referTitle')}</Txt>
      </View>
      <Txt variant="body" tone="muted">
        {t('rw.referBody', { friend: rewards.refereeBonusPoints, you: rewards.referralBonusPoints })}
      </Txt>
      <View style={[styles.code, { borderColor: c.accent, backgroundColor: c.accentTint }]}>
        <Txt variant="heading" tone="accent" tabular testID="referral-code" style={{ letterSpacing: 1.5 }}>
          {rewards.referralCode}
        </Txt>
      </View>
      <View style={{ flexDirection: 'row', gap: space.xs }}>
        <Button
          testID="copy-referral"
          label={t('rw.copy')}
          variant="secondary"
          size="md"
          style={{ flex: 1 }}
          icon={<Copy size={16} color={c.accent} />}
          onPress={() => void copyReferralCode(rewards.referralCode)}
        />
        <Button
          testID="share-referral"
          label={t('rw.share')}
          size="md"
          style={{ flex: 1 }}
          icon={<Share2 size={16} color={c.onAccent} />}
          onPress={() => void shareReferralCode(rewards.referralCode, rewards.refereeBonusPoints)}
        />
      </View>
    </Card>
  );
}

export function ApplyReferralBox({ ownCode }: { ownCode?: string | null }) {
  const t = useT();
  const apply = useApplyReferral();
  const [input, setInput] = useState('');
  const [error, setError] = useState<string | null>(null);

  const submit = () => {
    const check = validateReferralCode(input, ownCode, t);
    if (!check.ok) {
      haptics.error();
      setError(check.error);
      return;
    }
    setError(null);
    apply.mutate(check.code, {
      onSuccess: (res) => {
        haptics.success();
        setInput('');
        toast(res.message || t('rw.applied'), 'success');
      },
      onError: (e) => {
        haptics.error();
        setError(e instanceof ApiError ? e.detail : t('rw.applyFailed'));
      },
    });
  };

  return (
    <Card style={{ gap: space.sm }} testID="apply-referral">
      <Txt variant="subheading">{t('rw.haveCode')}</Txt>
      <TextField
        testID="referral-input"
        placeholder="SANDOS-AB12CD"
        value={input}
        onChangeText={(v) => {
          setInput(v.toUpperCase());
          if (error) setError(null);
        }}
        autoCapitalize="characters"
        autoCorrect={false}
        maxLength={14}
        error={error ?? undefined}
      />
      <Button testID="apply-referral-submit" label={t('rw.applyCode')} variant="secondary" size="md" loading={apply.isPending} onPress={submit} />
      {error ? null : (
        <Txt variant="caption" tone="subtle">
          {t('rw.newOnly')}
        </Txt>
      )}
    </Card>
  );
}

export function LedgerRow({ t }: { t: LoyaltyTransaction }) {
  const tr = useT();
  return (
    <View style={styles.ledgerRow} testID={`txn-${t.id}`}>
      <View style={{ flex: 1, gap: 2 }}>
        <Txt variant="bodyStrong" numberOfLines={2}>
          {t.note?.trim() || tr(`kind.${t.type}`)}
        </Txt>
        <Txt variant="caption" tone="subtle" tabular>
          {formatIstStamp(t.createdAtIst)}
          {t.note?.trim() ? ` · ${tr(`kind.${t.type}`)}` : ''}
        </Txt>
      </View>
      <View style={{ alignItems: 'flex-end', gap: 2 }}>
        <Txt variant="bodyStrong" tone={pointsTone(t.pointsDelta)} tabular testID={`txn-points-${t.id}`}>
          {signedPoints(t.pointsDelta)}
        </Txt>
        <Txt variant="caption" tone="subtle" tabular>
          {tr('rw.bal', { n: t.balanceAfter })}
        </Txt>
      </View>
    </View>
  );
}

export function RewardsScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const q = useRewards();
  const rewards = q.data ?? null;
  // v4.0: tier ladder and craving streak live on GET /me, not /rewards.
  const tierProgress = tierProgressFromMe(customer);
  const streak = streakFromMe(customer);
  const ledger = rewards ? sortLedger(rewards.transactions) : [];

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="rewards-screen">
      <ScreenHeader title={t('profile.rewards')} subtitle={t('rw.sub')} />
      {!authed ? (
        <SignInPrompt
          icon={<Gift size={28} color={c.accent} />}
          title={t('rw.sub')}
          body={t('rw.signInBody')}
          reason="rewards"
        />
      ) : q.isLoading ? (
        <ListSkeleton rows={4} height={96} />
      ) : (
        <ScrollView
          contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: insets.bottom + space.xxl }}
          refreshControl={<RefreshControl refreshing={q.isRefetching} onRefresh={() => void q.refetch()} tintColor={c.accent} />}
          keyboardShouldPersistTaps="handled"
        >
          <HeroCard
            points={rewards?.loyaltyPoints ?? customer?.loyaltyPoints ?? 0}
            referrals={rewards ? rewards.totalReferrals : null}
          />
          {tierProgress ? <TierCard progress={tierProgress} /> : null}
          {streak && streakView(streak, t) ? <StreakCard streak={streak} /> : null}
          {rewards ? <ReferCard rewards={rewards} /> : null}
          {rewards && canApplyReferral(rewards) ? <ApplyReferralBox ownCode={rewards.referralCode} /> : null}

          <Card style={{ gap: space.xs }} testID="points-ledger">
            <View style={styles.inline}>
              <History size={18} color={c.ink} />
              <Txt variant="subheading">{t('rw.activity')}</Txt>
            </View>
            {q.isError && !q.data ? (
              <EmptyState
                icon={<History size={28} color={c.accent} />}
                title={t('rw.loadFailed')}
                body={t('common.pullToRetry')}
                actionLabel={t('common.retry')}
                onAction={() => void q.refetch()}
              />
            ) : ledger.length === 0 ? (
              <EmptyState
                icon={<Gift size={28} color={c.accent} />}
                title={t('rw.empty')}
                body={t('rw.emptyBody')}
                actionLabel={t('rw.orderNow')}
                onAction={() => router.navigate('/')}
              />
            ) : (
              ledger.map((t, i) => (
                <View key={t.id}>
                  {i > 0 ? <Divider /> : null}
                  <LedgerRow t={t} />
                </View>
              ))
            )}
          </Card>
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  hero: { borderRadius: radius.xl, padding: space.lg, gap: space.xs },
  ladder: { flexDirection: 'row', justifyContent: 'space-between' },
  rung: { alignItems: 'center', gap: 4, flex: 1 },
  rungDot: { width: 20, height: 20, borderRadius: 10, borderWidth: 2 },
  track: { height: 8, borderRadius: radius.pill, overflow: 'hidden' },
  streakDot: { width: 28, height: 28, borderRadius: 14, borderWidth: 2 },
  inline: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  code: { borderRadius: radius.md, borderWidth: 1, borderStyle: 'dashed', paddingVertical: space.sm, alignItems: 'center' },
  ledgerRow: { flexDirection: 'row', alignItems: 'center', gap: space.sm, paddingVertical: space.sm },
});
