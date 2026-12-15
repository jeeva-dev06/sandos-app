import { memo } from 'react';
import { StyleSheet, View } from 'react-native';
import { Flame, Heart } from 'lucide-react-native';
import type { Category, MenuItem } from '@/api/types';
import { availabilityOf, isOrderable, stockLabel } from '@/domain/availability';
import { itemCap, quantityOfItem, remainingFor } from '@/domain/cart';
import { effectivePrice, hasDiscount } from '@/domain/pricing';
import { useLocalised, useT } from '@/i18n';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { DishImage, Price, RatingPill, Stepper, Tag, Tap, Txt, VegMark } from '@/components/ui';

export interface DishCardProps {
  item: MenuItem;
  category?: Category;
  istHour: number;
  isFavorite?: boolean;
  onToggleFavorite?: (item: MenuItem) => void;
  /** Plain ADD (no modifiers). */
  onQuickAdd: (item: MenuItem) => void;
  /** Opens the customisation sheet. */
  onCustomize: (item: MenuItem) => void;
  onIncrementLine: (key: string, name: string) => void;
  onDecrementLine: (key: string) => void;
}

const SPICE_LABEL = { MILD: 'spice.MILD', MEDIUM: 'spice.MEDIUM', SPICY: 'spice.SPICY' } as const;

function DishCardBase({
  item,
  category,
  istHour,
  isFavorite,
  onToggleFavorite,
  onQuickAdd,
  onCustomize,
  onIncrementLine,
  onDecrementLine,
}: DishCardProps) {
  const c = useColors();
  const t = useT();
  const L = useLocalised();
  const name = L.name(item);
  const description = L.description(item);
  const lines = useCart((s) => s.lines);
  const qty = quantityOfItem(lines, item.id);
  const avail = availabilityOf(item, category, istHour, t);
  const orderable = isOrderable(avail);
  const label = stockLabel(avail, t);
  const customizable = item.modifierGroups.length > 0;
  const plainLines = lines.filter((l) => !l.isCombo && l.menuItemId === item.id);
  const lastLine = plainLines[plainLines.length - 1];
  const canIncrement = qty < itemCap(item) && remainingFor(lines, { isCombo: false, menuItemId: item.id }, () => itemCap(item)) > 0;
  const price = effectivePrice(item);

  return (
    <View testID={`dish-${item.id}`} style={[styles.card, { backgroundColor: c.card, borderColor: c.hairline }]}>
      <View style={styles.media}>
        <DishImage uri={item.imageUrl} size={116} aspect={16 / 10} dimmed={!orderable} />
        {onToggleFavorite ? (
          <Tap
            testID={`fav-${item.id}`}
            accessibilityLabel={t(isFavorite ? 'fav.removeA11y' : 'fav.saveA11y', { name: item.name })}
            accessibilityState={{ selected: !!isFavorite }}
            onPress={() => onToggleFavorite(item)}
            hitSlop={10}
            style={[styles.heart, { backgroundColor: c.card }]}
            haptic="select"
          >
            <Heart size={16} color={isFavorite ? c.accent : c.inkMuted} fill={isFavorite ? c.accent : 'transparent'} />
          </Tap>
        ) : null}
      </View>
      <View style={styles.body}>
        <View style={styles.info}>
        <View style={styles.badges}>
          <VegMark isVeg={item.isVeg} />
          {item.isBestseller ? <Tag label={t('menu.bestseller').toUpperCase()} tone="accent" /> : null}
          {item.spiceLevel && item.spiceLevel !== 'MILD' ? (
            <View style={[styles.spice, { backgroundColor: c.dangerTint }]}>
              <Flame size={11} color={c.danger} />
              <Txt variant="micro" color={c.danger} style={{ letterSpacing: 0.3 }}>
                {t(SPICE_LABEL[item.spiceLevel]).toUpperCase()}
              </Txt>
            </View>
          ) : null}
        </View>
        <Txt variant="subheading" numberOfLines={2} style={{ opacity: orderable ? 1 : 0.55 }}>
          {name}
        </Txt>
        <View style={styles.priceRow}>
          <Price>{formatINR(price)}</Price>
          {hasDiscount(item) ? (
            <>
              <Price tone="subtle" strike style={{ fontFamily: 'PlusJakartaSans_500Medium' }}>
                {formatINR(item.price)}
              </Price>
              <Txt variant="caption" tone="veg" tabular>
                {t('menu.percentOff', { n: item.discountPercent ?? 0 })}
              </Txt>
            </>
          ) : null}
        </View>
        {item.ratingAvg ? <RatingPill rating={item.ratingAvg} count={item.ratingCount} /> : null}
        {description ? (
          <Txt variant="body" tone="muted" numberOfLines={2} style={{ fontSize: 13, lineHeight: 18 }}>
            {description}
          </Txt>
        ) : null}
        {label ? (
          <View testID={`stock-${item.id}`}>
            <Tag label={label.toUpperCase()} tone={avail.kind === 'low' ? 'amber' : 'muted'} />
          </View>
        ) : null}
        </View>
        <View style={styles.stepperSlot}>
          <Stepper
            name={item.name}
            quantity={qty}
            disabled={!orderable}
            disabledLabel={avail.kind === 'later' ? t('menu.later') : t('menu.soldOut')}
            hint={customizable ? t('menu.customisable') : undefined}
            canIncrement={canIncrement}
            onAdd={() => (customizable ? onCustomize(item) : onQuickAdd(item))}
            onIncrement={() => {
              if (customizable || !lastLine) onCustomize(item);
              else onIncrementLine(lastLine.key, item.name);
            }}
            onDecrement={() => {
              if (lastLine) onDecrementLine(lastLine.key);
            }}
          />
        </View>
      </View>
    </View>
  );
}

export const DishCard = memo(DishCardBase);

const styles = StyleSheet.create({
  card: { borderRadius: radius.lg, borderWidth: 1, overflow: 'hidden', marginTop: space.md },
  body: { flexDirection: 'row', gap: space.sm, padding: space.md, alignItems: 'flex-end' },
  info: { flex: 1, gap: 6 },
  badges: { flexDirection: 'row', alignItems: 'center', gap: space.xs, flexWrap: 'wrap' },
  spice: { flexDirection: 'row', alignItems: 'center', gap: 2, paddingHorizontal: 6, paddingVertical: 3, borderRadius: 6 },
  priceRow: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  media: { width: '100%' },
  heart: {
    position: 'absolute',
    top: space.xs,
    right: space.xs,
    width: 32,
    height: 32,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepperSlot: { alignItems: 'center' },
});
