import { ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { BadgeCheck, Bike, Ticket } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import type { Plan, Subscription } from '@/api/types';
import { formatIstStamp } from '@/domain/time';
import { useIsAuthed } from '@/hooks/useAccount';
import { useActivatePlan, usePlans } from '@/hooks/useFlagship';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, EmptyState, ListSkeleton, ScreenHeader, Txt } from '@/components/ui';

export function planMeta(p: Plan): string {
  const parts = [`${formatINR(p.price)}`, `${p.validityDays} days`];
  if (p.kind === 'MEAL_PACK' && p.meals) parts.push(`${p.meals} meals`);
  return parts.join(' · ');
}

export function activeLine(s: Subscription): string {
  const until = `valid till ${formatIstStamp(s.expiresAtIst)}`;
  return s.kind === 'MEAL_PACK' ? `${s.mealsRemaining ?? 0} meals left · ${until}` : `Free delivery on every order · ${until}`;
}

/** Sandos Pass (monthly free delivery) and 5-Meal Office Lunch Packs. */
export function PassScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const q = usePlans();
  const activate = useActivatePlan();
  const active = (q.data?.active ?? []).filter((s) => s.status === 'ACTIVE');
  const plans = q.data?.plans ?? [];

  const buy = (p: Plan) => {
    if (!authed) {
      router.push({ pathname: '/auth', params: { reason: 'pass' } });
      return;
    }
    activate.mutate(p.code, {
      onSuccess: () => {
        haptics.success();
        toast(`${p.title} is active`, 'success');
      },
      onError: (e) => {
        haptics.error();
        toast(e instanceof ApiError ? e.detail : 'Could not activate the plan', 'error');
      },
    });
  };

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="pass-screen">
      <ScreenHeader title="Sandos Pass & Packs" subtitle="Save on every direct order" />
      {q.isLoading ? (
        <ListSkeleton rows={2} height={140} />
      ) : !q.data ? (
        <EmptyState icon={<Ticket size={28} color={c.accent} />} title="Plans are coming soon" body="This kitchen hasn’t launched the Sandos Pass yet." />
      ) : (
        <ScrollView contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: insets.bottom + space.xxl }}>
          {active.map((s) => (
            <View key={s.id} testID={`active-plan-${s.id}`} style={[styles.active, { backgroundColor: c.vegTint, borderColor: c.veg }]}>
              <BadgeCheck size={18} color={c.veg} />
              <View style={{ flex: 1 }}>
                <Txt variant="bodyStrong" color={c.veg}>
                  {s.kind === 'MEAL_PACK' ? 'Lunch Pack active' : 'Sandos Pass active'}
                </Txt>
                <Txt variant="caption" tone="muted" tabular>
                  {activeLine(s)}
                </Txt>
              </View>
            </View>
          ))}
          {plans.map((p) => {
            const owned = active.some((s) => s.planCode === p.code);
            const Icon = p.kind === 'MEAL_PACK' ? Ticket : Bike;
            return (
              <Card key={p.code} testID={`plan-${p.code}`} style={{ gap: space.sm }}>
                <View style={styles.row}>
                  <View style={[styles.icon, { backgroundColor: c.accentTint }]}>
                    <Icon size={20} color={c.accent} />
                  </View>
                  <View style={{ flex: 1 }}>
                    <Txt variant="subheading">{p.title}</Txt>
                    <Txt variant="caption" tone="muted" tabular>
                      {planMeta(p)}
                    </Txt>
                  </View>
                </View>
                <Txt variant="body" tone="muted">
                  {p.description}
                </Txt>
                <Button
                  testID={`activate-${p.code}`}
                  label={owned ? 'Active' : `Activate · ${formatINR(p.price)}`}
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
