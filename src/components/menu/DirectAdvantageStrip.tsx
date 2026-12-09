import { StyleSheet, View } from 'react-native';
import { ShieldCheck } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Txt } from '@/components/ui';

/** Why ordering direct beats aggregator apps — always visible on Home. */
export function DirectAdvantageStrip() {
  const c = useColors();
  return (
    <View testID="direct-strip" style={[styles.strip, { backgroundColor: c.vegTint, borderColor: c.hairline }]}>
      <ShieldCheck size={16} color={c.veg} />
      <Txt variant="caption" color={c.veg} style={{ flex: 1, fontFamily: 'PlusJakartaSans_600SemiBold' }} numberOfLines={1}>
        Direct from Sandos · ₹0 Platform Fee · Live Kitchen Prices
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
