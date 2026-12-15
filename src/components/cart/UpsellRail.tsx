import { ScrollView, StyleSheet, View } from 'react-native';
import { Plus } from 'lucide-react-native';
import type { MenuItem, UpsellItem } from '@/api/types';
import { availabilityOf, isOrderable } from '@/domain/availability';
import { unlocksFreeDelivery, upsellLabel, visibleUpsells } from '@/domain/upsells';
import { useMenu } from '@/hooks/useCatalog';
import { draftFor, useCartActions } from '@/hooks/useCartActions';
import { useIstHour } from '@/hooks/useIstHour';
import { useUpsells } from '@/hooks/useUpsells';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { DishImage, Tag, Tap, Txt, VegMark } from '@/components/ui';
import { useT } from '@/i18n';

export const UPSELL_CARD_WIDTH = 148;

/** A suggestion can go straight into the cart only if no option must be chosen first. */
export function oneTapAddable(item: MenuItem | undefined): item is MenuItem {
  return !!item && !item.modifierGroups.some((g) => g.isRequired || g.minSelect > 0);
}

function UpsellCard({ u, onAdd }: { u: UpsellItem; onAdd: () => void }) {
  const c = useColors();
  const t = useT();
  const freeDelivery = unlocksFreeDelivery(u);
  return (
    <View testID={`upsell-${u.id}`} style={[styles.card, { backgroundColor: c.card, borderColor: c.hairline }]}>
      <DishImage uri={u.imageUrl} size={UPSELL_CARD_WIDTH - space.sm * 2} radius={radius.md} />
      <Tag label={upsellLabel(u, t).toUpperCase()} tone={freeDelivery ? 'veg' : 'accent'} />
      <View style={{ flexDirection: 'row', gap: 6, alignItems: 'flex-start' }}>
        <VegMark isVeg={u.isVeg} size={12} />
        <Txt variant="bodyStrong" numberOfLines={2} style={{ flex: 1, fontSize: 13, lineHeight: 18 }}>
          {u.name}
        </Txt>
      </View>
      <View style={styles.foot}>
        <Txt variant="bodyStrong" tabular>
          {formatINR(u.effectivePrice)}
        </Txt>
        <Tap
          testID={`upsell-add-${u.id}`}
          haptic={false}
          hitSlop={8}
          onPress={onAdd}
          accessibilityRole="button"
          accessibilityLabel={t('upsell.addA11y', { name: u.name })}
          style={[styles.add, { borderColor: c.accent, backgroundColor: c.accentTint }]}
        >
          <Plus size={14} color={c.accent} strokeWidth={2.4} />
          <Txt variant="label" tone="accent" style={{ fontSize: 12 }}>
            {t('common.add')}
          </Txt>
        </Tap>
      </View>
    </View>
  );
}

/** "Complete Your Meal" — server-ranked add-ons; hidden when the server offers none. */
export function UpsellRail() {
  const { data } = useUpsells();
  const menu = useMenu();
  const istHour = useIstHour();
  const lines = useCart((s) => s.lines);
  const { add } = useCartActions();
  const t = useT();

  const inCart = new Set(lines.filter((l) => !l.isCombo && l.menuItemId != null).map((l) => l.menuItemId as number));
  const orderable = (id: number) => {
    const item = menu.itemsById.get(id);
    return oneTapAddable(item) && isOrderable(availabilityOf(item, menu.categoriesById.get(item.categoryId), istHour));
  };
  const list = visibleUpsells(data ?? [], inCart, orderable);
  if (!list.length) return null;

  return (
    <View testID="upsell-rail" style={{ gap: space.xs }}>
      <View style={styles.head}>
        <Txt variant="subheading">{t('upsell.title')}</Txt>
        <Txt variant="caption" tone="muted">
          {t('upsell.sub')}
        </Txt>
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.rail}>
        {list.map((u) => (
          <UpsellCard
            key={u.id}
            u={u}
            onAdd={() => {
              const item = menu.itemsById.get(u.id);
              if (!item) return;
              haptics.tap();
              add(draftFor(item)); // the cart change re-keys /quote, so totals refresh at once
            }}
          />
        ))}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  head: { flexDirection: 'row', alignItems: 'baseline', justifyContent: 'space-between' },
  rail: { gap: space.sm, paddingRight: space.md },
  card: { width: UPSELL_CARD_WIDTH, borderRadius: radius.lg, borderWidth: 1, padding: space.sm, gap: space.xs },
  foot: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 'auto' },
  add: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 2,
    paddingHorizontal: space.xs,
    minHeight: 32,
    borderRadius: radius.sm,
    borderWidth: 1,
  },
});
