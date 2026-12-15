import { ScrollView, StyleSheet, View } from 'react-native';
import { RotateCcw, Sparkles } from 'lucide-react-native';
import type { MenuItem, SavedCreation, UsualItem } from '@/api/types';
import { resolveCreation } from '@/domain/creations';
import { effectivePrice, unitPriceWithModifiers } from '@/domain/pricing';
import { useLocalised, useT } from '@/i18n';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { DishImage, Tap, Txt, VegMark } from '@/components/ui';

export interface MyUsualHandlers {
  /** A saved creation that resolves cleanly: add it with its exact options. */
  onAddCreation: (c: SavedCreation) => void;
  /** A usual dish (or a creation that needs a fresh choice): reorder / customise. */
  onReorder: (item: MenuItem) => void;
}

function Card({
  testID,
  item,
  title,
  meta,
  saved,
  onPress,
}: {
  testID: string;
  item: MenuItem;
  title: string;
  meta: string;
  saved: boolean;
  onPress: () => void;
}) {
  const c = useColors();
  const t = useT();
  return (
    <Tap
      testID={testID}
      accessibilityLabel={t('common.addName', { name: title })}
      onPress={onPress}
      haptic="firm"
      style={[styles.card, { backgroundColor: c.card, borderColor: saved ? c.accent : c.hairline }]}
    >
      <DishImage uri={item.imageUrl} size={48} radius={radius.md} />
      <View style={{ flex: 1, gap: 2 }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
          <VegMark isVeg={item.isVeg} size={11} />
          <Txt variant="caption" numberOfLines={1} style={{ flex: 1, fontFamily: 'PlusJakartaSans_600SemiBold' }}>
            {title}
          </Txt>
        </View>
        <Txt variant="caption" tone="muted" tabular numberOfLines={1}>
          {meta}
        </Txt>
      </View>
      <View style={[styles.again, { backgroundColor: c.accentTint }]}>
        {saved ? <Sparkles size={14} color={c.accent} /> : <RotateCcw size={14} color={c.accent} />}
      </View>
    </Tap>
  );
}

/**
 * "My Usual": saved custom creations first (exact options, 1 tap), then the
 * dishes the customer orders most. Hidden when there is nothing to show.
 */
export function MyUsualStrip({
  creations,
  usual,
  itemsById,
  onAddCreation,
  onReorder,
}: MyUsualHandlers & { creations: SavedCreation[]; usual: UsualItem[]; itemsById: Map<number, MenuItem> }) {
  const t = useT();
  const L = useLocalised();
  const saved = creations
    .map((c) => ({ c, ready: resolveCreation(c, itemsById) }))
    .filter((r) => r.ready.item && r.ready.item.isAvailable);
  const savedIds = new Set(saved.map((s) => s.c.menuItemId));
  const usualRows = usual
    .map((u) => ({ u, item: itemsById.get(u.menuItemId) }))
    .filter((r): r is { u: UsualItem; item: MenuItem } => !!r.item && r.item.isAvailable && !savedIds.has(r.u.menuItemId));
  if (!saved.length && !usualRows.length) return null;

  return (
    <View style={{ gap: space.sm }} testID="my-usual">
      <View style={{ paddingHorizontal: space.md }}>
        <Txt variant="heading">{t('home.myUsual')}</Txt>
        <Txt variant="caption" tone="muted">
          {saved.length ? t('home.myUsualHint') : t('home.reorder')}
        </Txt>
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ paddingHorizontal: space.md, gap: space.sm }}>
        {saved.map(({ c, ready }) => {
          const item = ready.item as MenuItem;
          const price = ready.ok ? unitPriceWithModifiers(item, ready.modifiers) : effectivePrice(item);
          return (
            <Card
              key={`c-${c.id}`}
              testID={`creation-${c.id}`}
              item={item}
              saved
              title={c.label.trim() || L.name(item)}
              meta={`${formatINR(price)} · ${ready.ok ? t('usual.yourWay') : t('usual.pickOptions')}`}
              onPress={() => (ready.ok ? onAddCreation(c) : onReorder(item))}
            />
          );
        })}
        {usualRows.map(({ u, item }) => (
          <Card
            key={`u-${u.menuItemId}`}
            testID={`usual-${item.id}`}
            item={item}
            saved={false}
            title={L.name(item)}
            meta={`${formatINR(effectivePrice(item))} · ${t('usual.ordered', { n: u.timesOrdered })}`}
            onPress={() => onReorder(item)}
          />
        ))}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    width: 236,
    minHeight: 64,
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.sm,
    padding: space.xs,
    paddingRight: space.sm,
    borderRadius: radius.lg,
    borderWidth: 1,
  },
  again: { width: 32, height: 32, borderRadius: 16, alignItems: 'center', justifyContent: 'center' },
});
