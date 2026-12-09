import { useEffect, useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { Check, Minus, Plus, Tag as TagIcon } from 'lucide-react-native';
import type { MenuItem, ModifierGroup, SelectedModifier } from '@/api/types';
import { itemCap, normaliseTag, remainingFor } from '@/domain/cart';
import { effectivePrice, isRadioGroup, unitPriceWithModifiers, validateModifiers } from '@/domain/pricing';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Chip, Divider, DishImage, Sheet, Tap, TextField, Txt, VegMark } from '@/components/ui';

export const KOT_PRESETS = ['For Mom', 'Less Spicy', 'No Onion', 'Extra Hot', 'For Kids'] as const;

export interface CustomizeSheetProps {
  item: MenuItem | null;
  onClose: () => void;
  onConfirm: (item: MenuItem, modifiers: SelectedModifier[], itemTag: string | null, quantity: number) => void;
}

function defaultSelection(item: MenuItem): SelectedModifier[] {
  return item.modifierGroups.flatMap((g) => {
    if (!g.isRequired || !isRadioGroup(g)) return [];
    const first = g.options.find((o) => o.isAvailable);
    return first ? [{ groupId: g.id, optionId: first.id }] : [];
  });
}

export function CustomizeSheet({ item, onClose, onConfirm }: CustomizeSheetProps) {
  const c = useColors();
  const lines = useCart((s) => s.lines);
  const [selected, setSelected] = useState<SelectedModifier[]>([]);
  const [tag, setTag] = useState<string>('');
  const [qty, setQty] = useState(1);

  useEffect(() => {
    if (item) {
      setSelected(defaultSelection(item));
      setTag('');
      setQty(1);
    }
  }, [item]);

  const remaining = useMemo(
    () => (item ? remainingFor(lines, { isCombo: false, menuItemId: item.id }, () => itemCap(item)) : 0),
    [item, lines],
  );

  if (!item) return <Sheet visible={false} onClose={onClose}>{null}</Sheet>;

  const validation = validateModifiers(item, selected);
  const unit = unitPriceWithModifiers(item, selected);
  const total = unit * qty;
  const soldOut = remaining <= 0;

  const toggle = (g: ModifierGroup, optionId: number) => {
    setSelected((prev) => {
      const inGroup = prev.filter((s) => s.groupId === g.id);
      const has = inGroup.some((s) => s.optionId === optionId);
      if (isRadioGroup(g)) {
        if (has && g.isRequired) return prev;
        const rest = prev.filter((s) => s.groupId !== g.id);
        return has ? rest : [...rest, { groupId: g.id, optionId }];
      }
      if (has) return prev.filter((s) => !(s.groupId === g.id && s.optionId === optionId));
      if (g.maxSelect > 0 && inGroup.length >= g.maxSelect) return prev;
      return [...prev, { groupId: g.id, optionId }];
    });
  };

  const cta = soldOut
    ? remaining === 0 && itemCap(item) === 0
      ? 'Sold out'
      : 'Kitchen limit reached'
    : `ADD ITEM · ${formatINR(total)}`;

  return (
    <Sheet
      visible
      onClose={onClose}
      testID="customize-sheet"
      footer={
        <View style={styles.footer}>
          <View style={[styles.qty, { borderColor: c.hairline, backgroundColor: c.canvas }]}>
            <Tap accessibilityLabel="Decrease quantity" onPress={() => setQty((q) => Math.max(1, q - 1))} style={styles.qtyBtn}>
              <Minus size={16} color={c.accent} strokeWidth={2.6} />
            </Tap>
            <Txt variant="label" tabular testID="customize-qty">
              {qty}
            </Txt>
            <Tap
              accessibilityLabel="Increase quantity"
              onPress={() => setQty((q) => Math.min(Math.max(1, remaining), q + 1))}
              style={[styles.qtyBtn, { opacity: qty < remaining ? 1 : 0.4 }]}
            >
              <Plus size={16} color={c.accent} strokeWidth={2.6} />
            </Tap>
          </View>
          <Button
            testID="customize-add"
            label={cta}
            disabled={!validation.ok || soldOut}
            onPress={() => onConfirm(item, selected, normaliseTag(tag), Math.min(qty, remaining))}
            style={{ flex: 1 }}
          />
        </View>
      }
    >
      <View style={styles.hero}>
        <DishImage uri={item.imageUrl} size={72} radius={radius.md} />
        <View style={{ flex: 1, gap: 4 }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
            <VegMark isVeg={item.isVeg} />
            <Txt variant="caption" tone="muted">
              {item.prepTimeMins} min prep
            </Txt>
          </View>
          <Txt variant="heading">{item.name}</Txt>
          <Txt variant="bodyStrong" tabular>
            {formatINR(effectivePrice(item))}
          </Txt>
        </View>
      </View>
      {remaining > 0 && remaining <= 5 ? (
        <Txt variant="caption" tone="amber">
          Only {remaining} more can be added — live kitchen stock
        </Txt>
      ) : null}

      {item.modifierGroups.map((g) => {
        const radio = isRadioGroup(g);
        const invalid = !validation.ok && validation.groupId === g.id;
        return (
          <View key={g.id} style={[styles.group, { backgroundColor: c.card, borderColor: invalid ? c.accent : c.hairline }]}>
            <View style={styles.groupHead}>
              <Txt variant="subheading">{g.name}</Txt>
              <Txt variant="caption" tone={g.isRequired ? 'accent' : 'subtle'}>
                {g.isRequired ? 'Required' : radio ? 'Optional' : `Up to ${g.maxSelect || g.options.length}`}
              </Txt>
            </View>
            {g.options.map((o) => {
              const on = selected.some((s) => s.groupId === g.id && s.optionId === o.id);
              return (
                <Tap
                  key={o.id}
                  testID={`opt-${o.id}`}
                  accessibilityRole={radio ? 'radio' : 'checkbox'}
                  accessibilityState={{ checked: on, disabled: !o.isAvailable }}
                  disabled={!o.isAvailable}
                  haptic="select"
                  scaleTo={0.99}
                  onPress={() => toggle(g, o.id)}
                  style={[styles.option, { opacity: o.isAvailable ? 1 : 0.45 }]}
                >
                  <Txt variant="body" style={{ flex: 1 }}>
                    {o.name}
                    {!o.isAvailable ? '  · Unavailable' : ''}
                  </Txt>
                  {o.priceDelta ? (
                    <Txt variant="body" tone="muted" tabular>
                      +{formatINR(o.priceDelta)}
                    </Txt>
                  ) : null}
                  <View
                    style={[
                      radio ? styles.radio : styles.check,
                      { borderColor: on ? c.accent : c.inkSubtle, backgroundColor: on && !radio ? c.accent : 'transparent' },
                    ]}
                  >
                    {on ? radio ? <View style={[styles.radioDot, { backgroundColor: c.accent }]} /> : <Check size={12} color={c.onAccent} strokeWidth={3} /> : null}
                  </View>
                </Tap>
              );
            })}
          </View>
        );
      })}

      <View style={[styles.group, { backgroundColor: c.card, borderColor: c.hairline }]}>
        <View style={styles.groupHead}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
            <TagIcon size={16} color={c.accent} />
            <Txt variant="subheading">Tag this item</Txt>
          </View>
          <Txt variant="caption" tone="subtle">
            Printed on the kitchen ticket
          </Txt>
        </View>
        <View style={styles.presets}>
          {KOT_PRESETS.map((p) => (
            <Chip key={p} label={p} selected={tag === p} onPress={() => setTag(tag === p ? '' : p)} testID={`kot-${p}`} />
          ))}
        </View>
        <Divider dashed />
        <TextField
          testID="kot-input"
          placeholder="Or write your own (e.g. “Dad’s — no cheese”)"
          value={tag}
          onChangeText={(t) => setTag(t.slice(0, 40))}
          maxLength={40}
          returnKeyType="done"
        />
      </View>
    </Sheet>
  );
}

const styles = StyleSheet.create({
  hero: { flexDirection: 'row', gap: space.md, alignItems: 'center' },
  group: { borderRadius: radius.lg, borderWidth: 1, padding: space.md, gap: space.xs },
  groupHead: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 4 },
  option: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 44 },
  radio: { width: 20, height: 20, borderRadius: 10, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  radioDot: { width: 10, height: 10, borderRadius: 5 },
  check: { width: 20, height: 20, borderRadius: 6, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  presets: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
  footer: { flexDirection: 'row', gap: space.sm, alignItems: 'center' },
  qty: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, borderRadius: radius.lg, height: 56, paddingHorizontal: 4 },
  qtyBtn: { width: 40, height: 48, alignItems: 'center', justifyContent: 'center' },
});
