import { ScrollView, StyleSheet, View } from 'react-native';
import { Crown, Lock, Plus } from 'lucide-react-native';
import type { LoyaltyTier, MenuItem } from '@/api/types';
import { effectivePrice } from '@/domain/pricing';
import { canOrderSecret, tierLabel, ordersToUnlock, type TierProgress } from '@/domain/tiers';
import { useLocalised, useT } from '@/i18n';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { DishImage, Tap, Txt } from '@/components/ui';

export const SECRET_CARD_WIDTH = 164;

/**
 * Members-only dishes (`minLoyaltyTier` SILVER / GOLD). Qualifying tiers get a full
 * ADD; everyone else sees a tasteful lock with how far they are from it.
 */
export function SecretMenuStrip({
  items,
  tier,
  progress,
  onAdd,
}: {
  items: MenuItem[];
  tier: LoyaltyTier;
  progress: TierProgress | null | undefined;
  onAdd: (item: MenuItem) => void;
}) {
  const c = useColors();
  const t = useT();
  const L = useLocalised();
  if (!items.length) return null;

  return (
    <View testID="secret-menu" style={{ gap: space.sm }}>
      <View style={[styles.head, { paddingHorizontal: space.md }]}>
        <Crown size={18} color={c.amber} />
        <View style={{ flex: 1 }}>
          <Txt variant="heading">{t('home.secretMenu')}</Txt>
          <Txt variant="caption" tone="muted">
            {t('home.secretMenuHint')}
          </Txt>
        </View>
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.rail}>
        {items.map((item) => {
          const need: LoyaltyTier = item.minLoyaltyTier ?? 'BRONZE';
          const unlocked = canOrderSecret(item, tier);
          const left = ordersToUnlock(need, progress);
          const hint =
            left === null || left === 0
              ? `${tierLabel(need, t)} ${t('menu.membersOnly').toLowerCase()}`
              : left === 1
                ? t('menu.unlockAtOne', { tier: tierLabel(need, t) })
                : t('menu.unlockAt', { tier: tierLabel(need, t), n: left });
          return (
            <View
              key={item.id}
              testID={`secret-${item.id}`}
              style={[styles.card, { backgroundColor: c.ink, borderColor: unlocked ? c.amber : c.hairline }]}
            >
              <View>
                <DishImage uri={item.imageUrl} size={SECRET_CARD_WIDTH - space.sm * 2} radius={radius.md} dimmed={!unlocked} />
                {!unlocked ? (
                  <View testID={`secret-lock-${item.id}`} style={[styles.lock, { backgroundColor: c.card }]}>
                    <Lock size={14} color={c.ink} />
                  </View>
                ) : null}
              </View>
              <Txt variant="micro" color={c.amber}>
                {tierLabel(need, t).toUpperCase()}
              </Txt>
              <Txt variant="bodyStrong" color={c.inverseInk} numberOfLines={2} style={{ fontSize: 13, lineHeight: 18 }}>
                {L.name(item)}
              </Txt>
              {unlocked ? (
                <View style={styles.foot}>
                  <Txt variant="bodyStrong" color={c.inverseInk} tabular>
                    {formatINR(effectivePrice(item))}
                  </Txt>
                  <Tap
                    testID={`secret-add-${item.id}`}
                    haptic="firm"
                    hitSlop={8}
                    disabled={!item.isAvailable}
                    onPress={() => onAdd(item)}
                    accessibilityRole="button"
                    accessibilityLabel={t('common.addName', { name: item.name })}
                    style={[styles.add, { backgroundColor: c.amber }]}
                  >
                    <Plus size={14} color={c.ink} strokeWidth={2.6} />
                    <Txt variant="label" color={c.ink} style={{ fontSize: 12 }}>
                      {item.isAvailable ? t('menu.add') : t('menu.soldOut')}
                    </Txt>
                  </Tap>
                </View>
              ) : (
                <Txt variant="caption" color={c.inverseInk} style={{ opacity: 0.75 }} testID={`secret-hint-${item.id}`}>
                  {hint}
                </Txt>
              )}
            </View>
          );
        })}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  head: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  rail: { paddingHorizontal: space.md, gap: space.sm },
  card: { width: SECRET_CARD_WIDTH, borderRadius: radius.lg, borderWidth: 1, padding: space.sm, gap: 6 },
  lock: { position: 'absolute', top: 8, right: 8, width: 28, height: 28, borderRadius: 14, alignItems: 'center', justifyContent: 'center' },
  foot: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 'auto' },
  add: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: 32, paddingHorizontal: space.xs, borderRadius: radius.sm },
});
