import { StyleSheet, View } from 'react-native';
import { ShieldCheck } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Txt } from '@/components/ui';
import { useT } from '@/i18n';

/** Why ordering direct beats aggregator apps — always visible on Home. */
export function DirectAdvantageStrip() {
  const c = useColors();
  const t = useT();
  return (
    <View testID="direct-strip" style={[styles.strip, { backgroundColor: c.vegTint, borderColor: c.hairline }]}>
      <ShieldCheck size={16} color={c.veg} />
      <Txt variant="caption" color={c.veg} style={{ flex: 1, fontFamily: 'PlusJakartaSans_600SemiBold' }} numberOfLines={1}>
        {t('direct.strip')}
      </Txt>
    </View>
  );
}

const styles = StyleSheet.create({
  strip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.xs,
    paddingHorizontal: space.sm,
    paddingVertical: space.xs,
    borderRadius: radius.md,
    borderWidth: 1,
  },
});
