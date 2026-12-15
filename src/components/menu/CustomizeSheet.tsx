import { useEffect, useMemo, useState } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { AlertTriangle, Camera, Check, Flame, Minus, Plus, Scale, Sparkles, Tag as TagIcon } from 'lucide-react-native';
import type { MenuItem, ModifierGroup, SelectedModifier } from '@/api/types';
import { itemCap, normaliseTag, remainingFor } from '@/domain/cart';
import { effectivePrice, isRadioGroup, modifierLabels, unitPriceWithModifiers, validateModifiers } from '@/domain/pricing';
import { creationName } from '@/domain/creations';
import { macroLine, passportConflicts, portionLine, spiceDefaultOption } from '@/domain/passport';
import { useIsAuthed } from '@/hooks/useAccount';
import { useActiveStoreCode } from '@/hooks/useCatalog';
import { useSaveCreation } from '@/hooks/useFlagship';
import { useLocalised, useT, type StringKey, type Tr } from '@/i18n';
import { resolveMediaUrl } from '@/lib/media';
import { getBaseUrl } from '@/config/serverUrl';
import { usePassport } from '@/store/passport';
import { toast } from '@/store/toast';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Chip, Divider, DishImage, Sheet, Tap, TextField, Txt, VegMark } from '@/components/ui';

export const KOT_PRESETS = ['For Mom', 'Less Spicy', 'No Onion', 'Extra Hot', 'For Kids'] as const;

/** A KOT tag as the customer reads it: presets in the active language, anything typed exactly as typed. The kitchen ticket always gets the stored value. */
export function kotLabel(tag: string, tr: Tr): string {
  return (KOT_PRESETS as readonly string[]).includes(tag) ? tr(`kot.${tag}` as StringKey) : tag;
}

export interface CustomizeSheetProps {
  item: MenuItem | null;
  onClose: () => void;
  onConfirm: (item: MenuItem, modifiers: SelectedModifier[], itemTag: string | null, quantity: number) => void;
}

/** Required radio groups start on their first option; the spice group on the passport's default level. */
export function defaultSelection(item: MenuItem, spiceLevel?: string | null): SelectedModifier[] {
  const spice = spiceDefaultOption(item, spiceLevel);
  return item.modifierGroups.flatMap((g) => {
    if (spice && spice.groupId === g.id) return [spice];
    if (!g.isRequired || !isRadioGroup(g)) return [];
    const first = g.options.find((o) => o.isAvailable);
    return first ? [{ groupId: g.id, optionId: first.id }] : [];
  });
}

/** v4.0 `verifiedPhotos`: newest customer photos from 4–5★ reviews, straight from the catalog. */
function DishPhotos({ urls }: { urls: readonly string[] | undefined }) {
  const c = useColors();
  const t = useT();
  const base = getBaseUrl();
  const photos = [...new Set(urls ?? [])].map((url) => ({ url, src: resolveMediaUrl(url, base) })).filter((p) => !!p.src);
  if (!photos.length) return null;
  return (
    <View testID="dish-photos" style={{ gap: space.xs }}>
      <View style={styles.inline}>
        <Camera size={14} color={c.inkMuted} />
        <Txt variant="caption" tone="muted">
          {t('menu.photos')} · {photos.length}
        </Txt>
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ gap: space.xs }}>
        {photos.slice(0, 12).map((p, i) => (
          <DishImage key={p.url} testID={`dish-photo-${i}`} uri={p.url} size={88} radius={radius.md} />
        ))}
      </ScrollView>
    </View>
  );
}

function FactPill({ icon, label, testID }: { icon: React.ReactNode; label: string; testID: string }) {
  const c = useColors();
  return (
    <View testID={testID} style={[styles.fact, { backgroundColor: c.cardSunken }]}>
      {icon}
      <Txt variant="caption" tabular>
        {label}
      </Txt>
    </View>
  );
}

export function CustomizeSheet({ item, onClose, onConfirm }: CustomizeSheetProps) {
  const c = useColors();
  const t = useT();
  const L = useLocalised();
  const authed = useIsAuthed();
  const passportTags = usePassport((s) => s.dietaryPrefs);
  const spiceLevel = usePassport((s) => s.defaultSpiceLevel);
  const save = useSaveCreation();
  const storeCode = useActiveStoreCode();
  const lines = useCart((s) => s.lines);
  const [selected, setSelected] = useState<SelectedModifier[]>([]);
  const [tag, setTag] = useState<string>('');
  const [qty, setQty] = useState(1);
  const [saveUsual, setSaveUsual] = useState(false);

  useEffect(() => {
    if (item) {
      setSelected(defaultSelection(item, spiceLevel));
      setTag('');
      setQty(1);
      setSaveUsual(false);
    }
  }, [item, spiceLevel]);

  const remaining = useMemo(
    () => (item ? remainingFor(lines, { isCombo: false, menuItemId: item.id }, () => itemCap(item)) : 0),
    [item, lines],
  );

  if (!item) return <Sheet visible={false} onClose={onClose}>{null}</Sheet>;

  const validation = validateModifiers(item, selected);
  const unit = unitPriceWithModifiers(item, selected);
  const total = unit * qty;
  const soldOut = remaining <= 0;
  const conflicts = passportConflicts(item, passportTags);
  const portion = portionLine(item);
  const macros = macroLine(item, t);

  const confirm = () => {
    const itemTag = normaliseTag(tag);
    if (saveUsual && authed && storeCode) {
      save.mutate(
        {
          storeCode,
          label: creationName({ name: L.name(item) }, modifierLabels(item, selected)),
          menuItemId: item.id,
          optionIds: [...new Set(selected.map((m) => m.optionId))],
          itemTag: itemTag ? itemTag.slice(0, 80) : null,
        },
        {
          onSuccess: (created) => toast(created ? t('menu.savedUsual') : t('cz.usualUnavailable'), created ? 'success' : 'neutral'),
          onError: () => toast(t('cz.usualFailed'), 'error'),
        },
      );
    }
    onConfirm(item, selected, itemTag, Math.min(qty, remaining));
  };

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
      ? t('cz.soldOut')
      : t('cz.limit')
    : t('cz.addItem', { amount: formatINR(total) });

  return (
    <Sheet
      visible
      onClose={onClose}
      testID="customize-sheet"
      footer={
        <View style={styles.footer}>
          <View style={[styles.qty, { borderColor: c.hairline, backgroundColor: c.canvas }]}>
            <Tap accessibilityLabel={t('cz.dec')} onPress={() => setQty((q) => Math.max(1, q - 1))} style={styles.qtyBtn}>
              <Minus size={16} color={c.accent} strokeWidth={2.6} />
            </Tap>
            <Txt variant="label" tabular testID="customize-qty">
              {qty}
            </Txt>
            <Tap
              accessibilityLabel={t('cz.inc')}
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
            onPress={confirm}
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
              {t('cz.prep', { n: item.prepTimeMins })}
            </Txt>
          </View>
          <Txt variant="heading">{L.name(item)}</Txt>
          <Txt variant="bodyStrong" tabular>
            {formatINR(effectivePrice(item))}
          </Txt>
        </View>
      </View>
      {portion || macros ? (
        <View style={styles.facts}>
          {portion ? <FactPill testID="dish-portion" icon={<Scale size={12} color={c.inkMuted} />} label={portion} /> : null}
          {macros ? <FactPill testID="dish-macros" icon={<Flame size={12} color={c.inkMuted} />} label={macros} /> : null}
        </View>
      ) : null}
      {conflicts.length ? (
        <View testID="allergen-warning" style={[styles.warn, { backgroundColor: c.amberTint, borderColor: c.hairline }]}>
          <AlertTriangle size={16} color={c.amber} />
          <Txt variant="caption" tone="amber" style={{ flex: 1 }}>
            {t('menu.allergenWarning', { list: conflicts.join(', ') })}
          </Txt>
        </View>
      ) : null}
      <DishPhotos urls={item.verifiedPhotos} />
      {remaining > 0 && remaining <= 5 ? (
        <Txt variant="caption" tone="amber">
          {t('cz.onlyMore', { n: remaining })}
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
                {g.isRequired ? t('cz.required') : radio ? t('cz.optional') : t('cz.upTo', { n: g.maxSelect || g.options.length })}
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
                    {!o.isAvailable ? t('cz.unavailable') : ''}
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
            <Txt variant="subheading">{t('cz.tagTitle')}</Txt>
          </View>
          <Txt variant="caption" tone="subtle">
            {t('cz.tagSub')}
          </Txt>
        </View>
        <View style={styles.presets}>
          {KOT_PRESETS.map((p) => (
            <Chip key={p} label={kotLabel(p, t)} selected={tag === p} onPress={() => setTag(tag === p ? '' : p)} testID={`kot-${p}`} />
          ))}
        </View>
        <Divider dashed />
        <TextField
          testID="kot-input"
          placeholder={t('cz.tagPlaceholder')}
          value={tag}
          onChangeText={(t) => setTag(t.slice(0, 40))}
          maxLength={40}
          returnKeyType="done"
        />
      </View>

      {authed ? (
        <Tap
          testID="save-usual"
          haptic="select"
          accessibilityRole="switch"
          accessibilityState={{ checked: saveUsual }}
          onPress={() => setSaveUsual((v) => !v)}
          style={[styles.group, styles.saveRow, { backgroundColor: c.card, borderColor: saveUsual ? c.accent : c.hairline }]}
        >
          <Sparkles size={16} color={c.accent} />
          <View style={{ flex: 1 }}>
            <Txt variant="subheading">{t('menu.saveUsual')}</Txt>
            <Txt variant="caption" tone="muted">
              {t('cz.usualSub')}
            </Txt>
          </View>
          <View style={[styles.switch, { backgroundColor: saveUsual ? c.accent : c.cardSunken }]}>
            <View style={[styles.knob, { backgroundColor: c.card, alignSelf: saveUsual ? 'flex-end' : 'flex-start' }]} />
          </View>
        </Tap>
      ) : null}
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
  inline: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  facts: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
  fact: { flexDirection: 'row', alignItems: 'center', gap: 4, paddingHorizontal: space.xs, paddingVertical: 4, borderRadius: radius.pill },
  warn: { flexDirection: 'row', alignItems: 'center', gap: space.xs, borderRadius: radius.md, borderWidth: 1, padding: space.sm },
  saveRow: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 56 },
  switch: { width: 44, height: 26, borderRadius: 13, padding: 3, justifyContent: 'center' },
  knob: { width: 20, height: 20, borderRadius: 10 },
  footer: { flexDirection: 'row', gap: space.sm, alignItems: 'center' },
  qty: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, borderRadius: radius.lg, height: 56, paddingHorizontal: 4 },
  qtyBtn: { width: 40, height: 48, alignItems: 'center', justifyContent: 'center' },
});
