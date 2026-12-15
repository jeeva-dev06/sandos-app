import { StyleSheet, View } from 'react-native';
import { Plus, Zap } from 'lucide-react-native';
import type { FlashDrop, MenuItem } from '@/api/types';
import { quantityOfItem } from '@/domain/cart';
import { flashCountdown, flashPreviewPrice, flashRoom, liveDrops } from '@/domain/flash';
import { useT, useLocalised } from '@/i18n';
import { draftFor, useCartActions } from '@/hooks/useCartActions';
import { useNow } from '@/hooks/useNow';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { DishImage, Tap, Txt } from '@/components/ui';

function DropRow({ drop, item, now }: { drop: FlashDrop; item: MenuItem | undefined; now: Date }) {
  const c = useColors();
  const t = useT();
  const L = useLocalised();
  const { add } = useCartActions();
  const inCart = useCart((s) => quantityOfItem(s.lines, drop.menuItemId));
  const room = flashRoom(drop, inCart);
  const off = drop.discountPercent;
  const setFlashDrop = useCart((s) => s.setFlashDrop);
  const flashPrice = item ? flashPreviewPrice(item.price, drop) : null;
  const canAdd = !!item && item.isAvailable && room > 0 && !item.modifierGroups.some((g) => g.isRequired || g.minSelect > 0);

  const onAdd = () => {
    if (!item || !canAdd) return;
    // Preview price only — /quote and /orders carry flashDropId and the server prices the drop.
    const price = flashPreviewPrice(item.price, drop);
    const r = add({ ...draftFor(item), unitPrice: price });
    if (r.ok) {
      setFlashDrop({ id: drop.id, menuItemId: drop.menuItemId });
      haptics.success();
      toast(t('flash.added', { name: L.name(item), amount: formatINR(price) }), 'success');
    }
  };

  return (
    <View testID={`flash-drop-${drop.id}`} style={[styles.box, { borderColor: c.accent, backgroundColor: c.card }]}>
      <DishImage uri={item?.imageUrl} size={56} radius={radius.md} />
      <View style={{ flex: 1, gap: 2 }}>
        <View style={styles.inline}>
          <Zap size={12} color={c.accent} fill={c.accent} />
          <Txt variant="micro" tone="accent">
            {t('flash.title').toUpperCase()}
          </Txt>
        </View>
        <Txt variant="bodyStrong" numberOfLines={1}>
          {item ? L.name(item) : (drop.itemName ?? drop.title)}
        </Txt>
        <Txt variant="caption" tone="muted" tabular testID={`flash-meta-${drop.id}`}>
          {t('flash.left', { n: drop.remainingQty })} · {t('flash.endsIn', { time: flashCountdown(drop, now) })}
        </Txt>
      </View>
      <View style={{ alignItems: 'flex-end', gap: 4 }}>
        <View style={{ alignItems: 'flex-end' }}>
          {flashPrice !== null ? (
            <Txt variant="bodyStrong" tabular>
              {formatINR(flashPrice)}
            </Txt>
          ) : null}
          {off > 0 && item ? (
            <Txt variant="caption" tone="subtle" strike tabular>
              {formatINR(item.price)}
            </Txt>
          ) : null}
        </View>
        <Tap
          testID={`flash-add-${drop.id}`}
          haptic={false}
          hitSlop={8}
          disabled={!canAdd}
          onPress={onAdd}
          accessibilityRole="button"
          accessibilityLabel={t('flash.addA11y', { title: drop.title })}
          style={[styles.add, { backgroundColor: canAdd ? c.accent : c.cardSunken }]}
        >
          <Plus size={14} color={canAdd ? '#FFFFFF' : c.inkSubtle} strokeWidth={2.6} />
          <Txt variant="label" color={canAdd ? '#FFFFFF' : c.inkSubtle} style={{ fontSize: 12 }}>
            {room > 0 ? t('menu.add') : t('menu.soldOut')}
          </Txt>
        </Tap>
      </View>
    </View>
  );
}

/** Ember-bordered live drops with a ticking countdown; hidden when no drop is live. */
export function FlashDropBanner({ drops, itemsById }: { drops: FlashDrop[] | undefined; itemsById: Map<number, MenuItem> }) {
  const any = (drops?.length ?? 0) > 0;
  const now = useNow(1000, any);
  const live = liveDrops(drops, now);
  if (!live.length) return null;
  return (
    <View testID="flash-drops" style={{ gap: space.xs, paddingHorizontal: space.md }}>
      {live.slice(0, 2).map((d) => (
        <DropRow key={d.id} drop={d} item={itemsById.get(d.menuItemId)} now={now} />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { flexDirection: 'row', alignItems: 'center', gap: space.sm, borderWidth: 1.5, borderRadius: radius.lg, padding: space.sm },
  inline: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  add: { flexDirection: 'row', alignItems: 'center', gap: 2, minHeight: 32, paddingHorizontal: space.xs, borderRadius: radius.sm },
});
