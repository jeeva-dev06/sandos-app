import { ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { BadgeCheck, Bike, Ticket } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import type { Plan, Subscription } from '@/api/types';
import { formatIstStamp } from '@/domain/time';
import { useIsAuthed } from '@/hooks/useAccount';
import { useActivateSubscription, useMySubscriptions, usePlans, useWalletBalance } from '@/hooks/useFlagship';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, EmptyState, ListSkeleton, ScreenHeader, Txt } from '@/components/ui';
import { useT } from '@/i18n';
import { tEn, type Tr } from '@/i18n/translate';

export function planMeta(p: Plan, tr: Tr = tEn): string {
  const parts = [`${formatINR(p.price)}`, tr('pass.days', { n: p.durationDays })];
  if (p.planType === 'MEAL_PACK' && p.mealCredits) parts.push(tr('pass.meals', { n: p.mealCredits }));
  if (p.planType === 'MEAL_PACK' && p.maxMealValue) parts.push(tr('pass.upTo', { amount: formatINR(p.maxMealValue) }));
  return parts.join(' · ');
}

export function activeLine(s: Subscription, tr: Tr = tEn): string {
  const until = tr('pass.validTill', { date: formatIstStamp(s.expiresAtIst) });
  return s.plan.planType === 'MEAL_PACK' ? tr('pass.mealsLeft', { n: s.remainingMeals ?? 0, until }) : tr('pass.freeEvery', { until });
}

/** What each plan type gives (the server's plan carries no description). */
export const PLAN_BLURB: Record<Plan['planType'], string> = {
  FREE_DELIVERY_PASS: 'Free delivery on every direct order while the pass is active.',
  MEAL_PACK: 'Prepaid meals: each order uses one credit off your meal.',
};

/** Sandos Pass (monthly free delivery) and 5-Meal Office Lunch Packs. */
export function PassScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const q = usePlans();
  const mine = useMySubscriptions();
  const activate = useActivateSubscription();
  const wallet = useWalletBalance();
  const active = (mine.data?.active ?? []).filter((s) => s.status === 'ACTIVE');
  const plans = (q.data?.plans ?? []).filter((p) => p.isActive);

  const buy = (p: Plan) => {
    if (!authed) {
      router.push({ pathname: '/auth', params: { reason: 'pass' } });
      return;
    }
    activate.mutate(p.code, {
      onSuccess: () => {
        haptics.success();
        toast(t('pass.activeToast', { name: p.name }), 'success');
      },
      onError: (e) => {
        haptics.error();
        // 409: wallet short / pass already active; 402: pilot payments off.
        toast(e instanceof ApiError ? e.detail : t('pass.activateFailed'), 'error');
      },
    });
  };

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="pass-screen">
      <ScreenHeader title={t('pass.title')} subtitle={t('pass.sub')} />
      {q.isLoading ? (
        <ListSkeleton rows={2} height={140} />
      ) : !q.data ? (
        <EmptyState icon={<Ticket size={28} color={c.accent} />} title={t('pass.soon')} body={t('pass.soonBody')} />
      ) : (
        <ScrollView contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: insets.bottom + space.xxl }}>
          {active.map((s) => (
            <View key={s.id} testID={`active-plan-${s.id}`} style={[styles.active, { backgroundColor: c.vegTint, borderColor: c.veg }]}>
              <BadgeCheck size={18} color={c.veg} />
              <View style={{ flex: 1 }}>
                <Txt variant="bodyStrong" color={c.veg}>
                  {s.plan.planType === 'MEAL_PACK' ? t('pass.nameActive', { name: s.plan.name }) : t('pass.passActive')}
                </Txt>
                <Txt variant="caption" tone="muted" tabular>
                  {activeLine(s)}
                </Txt>
              </View>
            </View>
          ))}
          {plans.map((p) => {
            const owned = active.some((s) => s.plan.code === p.code);
            const Icon = p.planType === 'MEAL_PACK' ? Ticket : Bike;
            return (
              <Card key={p.code} testID={`plan-${p.code}`} style={{ gap: space.sm }}>
                <View style={styles.row}>
                  <View style={[styles.icon, { backgroundColor: c.accentTint }]}>
                    <Icon size={20} color={c.accent} />
                  </View>
                  <View style={{ flex: 1 }}>
                    <Txt variant="subheading">{p.name}</Txt>
                    <Txt variant="caption" tone="muted" tabular>
                      {planMeta(p, t)}
                    </Txt>
                  </View>
                </View>
                <Txt variant="body" tone="muted">
                  {t(`pass.blurb.${p.planType}`)}
                </Txt>
                {!owned && wallet !== null && wallet < p.price ? (
                  <Txt variant="caption" tone="muted" testID={`wallet-short-${p.code}`}>
                    {t('pass.fromWallet', { amount: formatINR(wallet) })}
                  </Txt>
                ) : null}
                <Button
                  testID={`activate-${p.code}`}
                  label={owned ? t('pass.owned') : t('pass.activate', { amount: formatINR(p.price) })}
                  disabled={owned}
                  loading={activate.isPending && activate.variables === p.code}
                  onPress={() => buy(p)}
                />
              </Card>
            );
          })}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm },
  icon: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
  active: { flexDirection: 'row', alignItems: 'center', gap: space.sm, padding: space.md, borderRadius: radius.lg, borderWidth: 1 },
});
