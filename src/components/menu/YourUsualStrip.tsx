import { ScrollView, StyleSheet, View } from 'react-native';
import { RotateCcw } from 'lucide-react-native';
import type { MenuItem, UsualItem } from '@/api/types';
import { effectivePrice } from '@/domain/pricing';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { DishImage, Tap, Txt, VegMark } from '@/components/ui';
import { useT } from '@/i18n';

export function YourUsualStrip({
  usual,
  itemsById,
  onReorder,
}: {
  usual: UsualItem[];
  itemsById: Map<number, MenuItem>;
  onReorder: (item: MenuItem) => void;
}) {
  const c = useColors();
  const t = useT();
  const rows = usual
    .map((u) => ({ u, item: itemsById.get(u.menuItemId) }))
    .filter((r): r is { u: UsualItem; item: MenuItem } => !!r.item && r.item.isAvailable);
  if (rows.length === 0) return null;
  return (
    <View style={{ gap: space.sm }} testID="your-usual">
      <View style={{ paddingHorizontal: space.md }}>
        <Txt variant="heading">{t('usual.title')}</Txt>
        <Txt variant="caption" tone="muted">
          {t('usual.sub')}
        </Txt>
      </View>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={{ paddingHorizontal: space.md, gap: space.sm }}>
        {rows.map(({ u, item }) => (
          <Tap
            key={u.menuItemId}
            testID={`usual-${item.id}`}
            accessibilityLabel={t('usual.reorderA11y', { name: item.name })}
            onPress={() => onReorder(item)}
            haptic="firm"
            style={[styles.card, { backgroundColor: c.card, borderColor: c.hairline }]}
          >
            <DishImage uri={item.imageUrl} size={48} radius={radius.md} />
            <View style={{ flex: 1, gap: 2 }}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
                <VegMark isVeg={item.isVeg} size={11} />
                <Txt variant="caption" numberOfLines={1} style={{ flex: 1, fontFamily: 'PlusJakartaSans_600SemiBold' }}>
                  {item.name}
                </Txt>
              </View>
              <Txt variant="caption" tone="muted" tabular>
                {formatINR(effectivePrice(item))} · ordered {u.timesOrdered}×
              </Txt>
            </View>
            <View style={[styles.again, { backgroundColor: c.accentTint }]}>
              <RotateCcw size={14} color={c.accent} />
            </View>
          </Tap>
        ))}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    width: 236,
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
