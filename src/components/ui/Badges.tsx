import { StyleSheet, View } from 'react-native';
import { Star } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Txt } from './Txt';
import { useT } from '@/i18n';

/** FSSAI-style mark: green square + dot for veg, red square + triangle for non-veg. */
export function VegMark({ isVeg, size = 14 }: { isVeg: boolean; size?: number }) {
  const c = useColors();
  const t = useT();
  const color = isVeg ? c.veg : c.nonVeg;
  return (
    <View
      accessibilityLabel={isVeg ? t('a11y.veg') : t('a11y.nonVeg')}
      testID={isVeg ? 'veg-mark' : 'nonveg-mark'}
      style={[styles.mark, { width: size, height: size, borderColor: color }]}
    >
      {isVeg ? (
        <View style={{ width: size * 0.45, height: size * 0.45, borderRadius: size, backgroundColor: color }} />
      ) : (
        <View
          style={{
            width: 0,
            height: 0,
            borderLeftWidth: size * 0.26,
            borderRightWidth: size * 0.26,
            borderBottomWidth: size * 0.44,
            borderLeftColor: 'transparent',
            borderRightColor: 'transparent',
            borderBottomColor: color,
          }}
        />
      )}
    </View>
  );
}

export function RatingPill({ rating, count }: { rating: number; count?: number }) {
  const c = useColors();
  const t = useT();
  return (
    <View style={[styles.rating, { backgroundColor: c.vegTint }]} accessibilityLabel={t('a11y.rated', { n: rating.toFixed(1) })}>
      <Star size={11} color={c.veg} fill={c.veg} />
      <Txt variant="caption" color={c.veg} tabular style={{ fontFamily: 'PlusJakartaSans_700Bold' }}>
        {rating.toFixed(1)}
      </Txt>
      {count ? (
        <Txt variant="caption" tone="muted" tabular>
          ({count > 999 ? `${(count / 1000).toFixed(1)}k` : count})
        </Txt>
      ) : null}
    </View>
  );
}

export function Tag({
  label,
  tone = 'accent',
  solid,
  testID,
}: {
  label: string;
  tone?: 'accent' | 'amber' | 'veg' | 'danger' | 'muted';
  solid?: boolean;
  testID?: string;
}) {
  const c = useColors();
  const fg = { accent: c.accent, amber: c.amber, veg: c.veg, danger: c.danger, muted: c.inkMuted }[tone];
  const bg = { accent: c.accentTint, amber: c.amberTint, veg: c.vegTint, danger: c.dangerTint, muted: c.cardSunken }[tone];
  return (
    <View testID={testID} style={[styles.tag, { backgroundColor: solid ? fg : bg }]}>
      <Txt variant="micro" color={solid ? c.onAccent : fg} numberOfLines={1}>
        {label}
      </Txt>
    </View>
  );
}

const styles = StyleSheet.create({
  mark: { borderWidth: 1.5, borderRadius: 3, alignItems: 'center', justifyContent: 'center' },
  rating: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
    paddingHorizontal: 6,
    paddingVertical: 2,
    borderRadius: radius.sm,
  },
  tag: { paddingHorizontal: space.xs, paddingVertical: 3, borderRadius: 6, alignSelf: 'flex-start' },
});
