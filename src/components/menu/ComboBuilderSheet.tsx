import { useEffect, useMemo, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring } from 'react-native-reanimated';
import { Check, Sparkles } from 'lucide-react-native';
import type { Category, MenuItem } from '@/api/types';
import { availabilityOf, isOrderable } from '@/domain/availability';
import { comboProgress, comboSlots, slotLabel, type ComboSelection, type ComboSlot } from '@/domain/combo';
import type { CartLineDraft } from '@/domain/cart';
import { effectivePrice } from '@/domain/pricing';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { motion, radius, space } from '@/theme/tokens';
import { Button, DishImage, Sheet, Tap, Txt, VegMark } from '@/components/ui';
import { useT } from '@/i18n';
import { BrandConfig } from '@/config/brand';

export function buildComboDraft(slots: ComboSlot[], selection: ComboSelection): CartLineDraft | null {
  const progress = comboProgress(slots, selection);
  if (!progress.complete) return null;
  const picked = slots.map((s) => selection[s.key] as MenuItem);
  return {
    name: BrandConfig.comboName,
    isVeg: picked.every((i) => i.isVeg),
    imageUrl: picked[0]?.imageUrl,
    unitPrice: progress.itemsTotal - progress.discount,
    modifiers: [],
    modifierLabels: picked.map((i) => i.name),
    itemTag: null,
    isCombo: true,
    comboItems: picked.map((i) => ({ menuItemId: i.id, name: i.name, quantity: 1 })),
  };
}

export function ComboBuilderSheet({
  visible,
  onClose,
  categories,
  items,
  istHour,
  onAdd,
}: {
  visible: boolean;
  onClose: () => void;
  categories: Category[];
  items: MenuItem[];
  istHour: number;
  onAdd: (draft: CartLineDraft) => void;
}) {
  const c = useColors();
  const t = useT();
  const slots = useMemo(() => comboSlots(categories), [categories]);
  const catById = useMemo(() => new Map(categories.map((x) => [x.id, x])), [categories]);
  const [selection, setSelection] = useState<ComboSelection>({});
  const progress = comboProgress(slots, selection, t);
  const width = useSharedValue(0);

  useEffect(() => {
    if (!visible) setSelection({});
  }, [visible]);

  useEffect(() => {
    width.value = withSpring(progress.total ? progress.filled / progress.total : 0, motion.springSoft);
  }, [progress.filled, progress.total, width]);

  const bar = useAnimatedStyle(() => ({ width: `${width.value * 100}%` }));

  return (
    <Sheet
      visible={visible}
      onClose={onClose}
      title={t('combo.title')}
      subtitle={t('combo.sub')}
      testID="combo-sheet"
      footer={
        <Button
          testID="combo-add"
          label={progress.complete ? t('combo.addTotal', { amount: formatINR(progress.itemsTotal - progress.discount) }) : t('combo.complete')}
          disabled={!progress.complete}
          onPress={() => {
            const draft = buildComboDraft(slots, selection);
            if (draft) onAdd(draft);
          }}
        />
      }
    >
      <View style={[styles.progressCard, { backgroundColor: c.accentTint }]}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
          <Sparkles size={16} color={c.accent} />
          <Txt variant="bodyStrong" color={c.accent} testID="combo-progress" style={{ flex: 1 }}>
            {progress.message}
          </Txt>
        </View>
        <View style={[styles.track, { backgroundColor: c.card }]}>
          <Animated.View style={[styles.fill, { backgroundColor: c.accent }, bar]} />
        </View>
      </View>

      {slots.map((slot, idx) => {
        const options = items.filter(
          (i) => i.categoryId === slot.categoryId && isOrderable(availabilityOf(i, catById.get(i.categoryId), istHour)),
        );
        const chosen = selection[slot.key];
        return (
          <View key={slot.key} style={{ gap: space.xs }}>
            <Txt variant="subheading">
              {t('combo.pickA', { n: idx + 1, slot: slotLabel(slot, t) })}
              {chosen ? <Txt variant="caption" tone="veg">{`   ✓ ${chosen.name}`}</Txt> : null}
            </Txt>
            {options.length === 0 ? (
              <Txt variant="caption" tone="muted">
                {t('combo.none')}
              </Txt>
            ) : (
              <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: space.sm }}>
                {options.map((i) => {
                  const on = chosen?.id === i.id;
                  return (
                    <Tap
                      key={i.id}
                      testID={`combo-${slot.key}-${i.id}`}
                      accessibilityState={{ selected: on }}
                      haptic="select"
                      onPress={() => setSelection((s) => ({ ...s, [slot.key]: on ? undefined : i }))}
                      style={[styles.tile, { backgroundColor: c.card, borderColor: on ? c.accent : c.hairline }]}
                    >
                      <DishImage uri={i.imageUrl} size={96} radius={radius.md} />
                      <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
                        <VegMark isVeg={i.isVeg} size={12} />
                        <Txt variant="caption" numberOfLines={1} style={{ flex: 1 }}>
                          {i.name}
                        </Txt>
                      </View>
                      <Txt variant="caption" tone="muted" tabular>
                        {formatINR(effectivePrice(i))}
                      </Txt>
                      {on ? (
                        <View style={[styles.tick, { backgroundColor: c.accent }]}>
                          <Check size={12} color={c.onAccent} strokeWidth={3} />
                        </View>
                      ) : null}
                    </Tap>
                  );
                })}
              </ScrollView>
            )}
          </View>
        );
      })}
    </Sheet>
  );
}

const styles = StyleSheet.create({
  progressCard: { borderRadius: radius.lg, padding: space.md, gap: space.sm },
  track: { height: 6, borderRadius: 3, overflow: 'hidden' },
  fill: { height: 6, borderRadius: 3 },
  tile: { width: 120, padding: space.xs, borderRadius: radius.lg, borderWidth: 1.5, gap: 4 },
  tick: { position: 'absolute', top: 12, right: 12, width: 22, height: 22, borderRadius: 11, alignItems: 'center', justifyContent: 'center' },
});
