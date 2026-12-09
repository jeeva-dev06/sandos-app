import { useState } from 'react';
import { RefreshControl, ScrollView, Share, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Clipboard from 'expo-clipboard';
import { router } from 'expo-router';
import { Copy, Gift, History, Share2, Sparkles, Users } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import type { LoyaltyTransaction, RewardsSummary } from '@/api/types';
import {
  KIND_LABEL,
  pointValueLine,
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

export async function copyReferralCode(code: string): Promise<void> {
  try {
    await Clipboard.setStringAsync(code);
    haptics.success();
    toast(`${code} copied`, 'success');
  } catch {
    toast('Couldn’t copy on this device', 'error');
  }
}

export async function shareReferralCode(code: string, bonus: number): Promise<void> {
  try {
    await Share.share({ message: referralShareMessage(code, bonus) });
  } catch {
    toast('Sharing isn’t available right now', 'error');
  }
}

function HeroCard({ points, referrals, pointValueInr }: { points: number; referrals: number | null; pointValueInr: number }) {
  const c = useColors();
  return (
    <View testID="rewards-hero" style={[styles.hero, { backgroundColor: c.ink }]}>
      <View style={styles.inline}>
        <Gift size={18} color={c.amber} />
        <Txt variant="micro" color={c.amber}>
          SANDOS REWARDS
        </Txt>
      </View>
      <Txt variant="display" color={c.inverseInk} tabular style={{ fontSize: 40, lineHeight: 46 }} testID="rewards-balance">
        {points}
        <Txt variant="body" color={c.inverseInk}>
          {'  points'}
        </Txt>
      </Txt>
      <View style={[styles.inline, { justifyContent: 'space-between' }]}>
        <Txt variant="caption" color={c.inverseInk} style={{ opacity: 0.8 }} tabular>
          {pointValueLine(pointValueInr)} · redeem at checkout
        </Txt>
        {referrals !== null ? (
          <View style={styles.inline} testID="referral-count">
            <Users size={14} color={c.amber} />
            <Txt variant="caption" color={c.amber} tabular>
              {referrals} referred
            </Txt>
          </View>
        ) : null}
      </View>
    </View>
  );
}

function ReferCard({ rewards }: { rewards: RewardsSummary }) {
  const c = useColors();
  return (
    <Card style={{ gap: space.sm }} testID="refer-card">
      <View style={styles.inline}>
        <Sparkles size={18} color={c.accent} />
        <Txt variant="subheading">Refer & Earn</Txt>
      </View>
      <Txt variant="body" tone="muted">
        Friends get {rewards.referralBonusPoints} bonus points on their first delivered order — and so do you.
      </Txt>
      <View style={[styles.code, { borderColor: c.accent, backgroundColor: c.accentTint }]}>
        <Txt variant="heading" tone="accent" tabular testID="referral-code" style={{ letterSpacing: 1.5 }}>
          {rewards.referralCode}
        </Txt>
      </View>
      <View style={{ flexDirection: 'row', gap: space.xs }}>
        <Button
          testID="copy-referral"
          label="Copy"
          variant="secondary"
          size="md"
          style={{ flex: 1 }}
          icon={<Copy size={16} color={c.accent} />}
          onPress={() => void copyReferralCode(rewards.referralCode)}
        />
        <Button
          testID="share-referral"
          label="Share"
          size="md"
          style={{ flex: 1 }}
          icon={<Share2 size={16} color={c.onAccent} />}
          onPress={() => void shareReferralCode(rewards.referralCode, rewards.referralBonusPoints)}
        />
      </View>
    </Card>
  );
}

export function ApplyReferralBox({ ownCode }: { ownCode?: string | null }) {
  const apply = useApplyReferral();
  const [input, setInput] = useState('');
  const [error, setError] = useState<string | null>(null);

  const submit = () => {
    const check = validateReferralCode(input, ownCode);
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
        toast(res.message || 'Referral applied — bonus lands after your first delivered order', 'success');
      },
      onError: (e) => {
        haptics.error();
        setError(e instanceof ApiError ? e.detail : 'Couldn’t apply this code right now');
      },
    });
  };

  return (
    <Card style={{ gap: space.sm }} testID="apply-referral">
      <Txt variant="subheading">Have a friend’s code?</Txt>
      <TextField
        testID="referral-input"
        placeholder="SANDOS-AB12CD"
        value={input}
        onChangeText={(t) => {
          setInput(t.toUpperCase());
          if (error) setError(null);
        }}
        autoCapitalize="characters"
        autoCorrect={false}
        maxLength={14}
        error={error ?? undefined}
      />
      <Button testID="apply-referral-submit" label="Apply code" variant="secondary" size="md" loading={apply.isPending} onPress={submit} />
      {error ? null : (
        <Txt variant="caption" tone="subtle">
          New customers only · one code per account
        </Txt>
      )}
    </Card>
  );
}

export function LedgerRow({ t }: { t: LoyaltyTransaction }) {
  return (
    <View style={styles.ledgerRow} testID={`txn-${t.id}`}>
      <View style={{ flex: 1, gap: 2 }}>
        <Txt variant="bodyStrong" numberOfLines={2}>
          {t.note?.trim() || KIND_LABEL[t.kind]}
        </Txt>
        <Txt variant="caption" tone="subtle" tabular>
          {formatIstStamp(t.createdAtIst)}
          {t.note?.trim() ? ` · ${KIND_LABEL[t.kind]}` : ''}
        </Txt>
      </View>
      <View style={{ alignItems: 'flex-end', gap: 2 }}>
        <Txt variant="bodyStrong" tone={pointsTone(t.points)} tabular testID={`txn-points-${t.id}`}>
          {signedPoints(t.points)}
        </Txt>
        <Txt variant="caption" tone="subtle" tabular>
          Bal {t.balanceAfter}
        </Txt>
      </View>
    </View>
  );
}

export function RewardsScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const q = useRewards();
  const rewards = q.data ?? null;
  const ledger = rewards ? sortLedger(rewards.transactions) : [];

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="rewards-screen">
      <ScreenHeader title="Sandos Rewards" subtitle="Earn on every direct order" />
      {!authed ? (
        <SignInPrompt
          icon={<Gift size={28} color={c.accent} />}
          title="Earn on every direct order"
          body="Sign in to see your points, invite friends and track every reward."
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
            points={rewards?.pointsBalance ?? customer?.loyaltyPoints ?? 0}
            referrals={rewards ? rewards.referralCount : null}
            pointValueInr={rewards?.pointValueInr ?? 1}
          />
          {rewards ? <ReferCard rewards={rewards} /> : null}
          {rewards?.canApplyReferral ? <ApplyReferralBox ownCode={rewards.referralCode} /> : null}

          <Card style={{ gap: space.xs }} testID="points-ledger">
            <View style={styles.inline}>
              <History size={18} color={c.ink} />
              <Txt variant="subheading">Points activity</Txt>
            </View>
            {q.isError && !q.data ? (
              <EmptyState
                icon={<History size={28} color={c.accent} />}
                title="Couldn’t load your activity"
                body="Pull down to try again."
                actionLabel="Retry"
                onAction={() => void q.refetch()}
              />
            ) : ledger.length === 0 ? (
              <EmptyState
                icon={<Gift size={28} color={c.accent} />}
                title="No points activity yet"
                body="Every direct order earns points automatically."
                actionLabel="Order now"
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
  inline: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  code: { borderRadius: radius.md, borderWidth: 1, borderStyle: 'dashed', paddingVertical: space.sm, alignItems: 'center' },
  ledgerRow: { flexDirection: 'row', alignItems: 'center', gap: space.sm, paddingVertical: space.sm },
});
