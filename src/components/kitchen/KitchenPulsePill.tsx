import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withRepeat, withSequence, withTiming } from 'react-native-reanimated';
import type { FulfillmentType, StoreBranch } from '@/api/types';
import { kitchenPulse } from '@/domain/kitchen';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Txt } from '@/components/ui';
import { useT } from '@/i18n';

/**
 * Live KDS honesty: a soft breathing dot + "Kitchen Fast · ~18 mins".
 * Renders nothing when the server does not report kitchen load.
 */
export function KitchenPulsePill({
  store,
  fulfillment,
  compact,
  testID = 'kitchen-pulse',
}: {
  store: StoreBranch | null | undefined;
  fulfillment: FulfillmentType;
  compact?: boolean;
  testID?: string;
}) {
  const c = useColors();
  const t = useT();
  const pulse = kitchenPulse(store, fulfillment, t);
  const halo = useSharedValue(0.35);
  useEffect(() => {
    halo.value = withRepeat(withSequence(withTiming(0.9, { duration: 900 }), withTiming(0.35, { duration: 900 })), -1, false);
  }, [halo]);
  const haloStyle = useAnimatedStyle(() => ({ opacity: halo.value }));
  if (!pulse) return null;

  const fg = { veg: c.veg, amber: c.amber, accent: c.accent }[pulse.tone];
  const bg = { veg: c.vegTint, amber: c.amberTint, accent: c.accentTint }[pulse.tone];
  return (
    <View
      testID={testID}
      accessibilityRole="text"
      accessibilityLabel={t('pulse.a11y', { label: pulse.label })}
      style={[styles.pill, { backgroundColor: bg }, compact ? styles.compact : null]}
    >
      <View style={styles.dotWrap}>
        <Animated.View style={[styles.halo, { backgroundColor: fg }, haloStyle]} />
        <View testID={`${testID}-dot-${pulse.load}`} style={[styles.dot, { backgroundColor: fg }]} />
      </View>
      <Txt variant="caption" color={fg} tabular style={{ fontFamily: 'PlusJakartaSans_700Bold' }} numberOfLines={1}>
        {pulse.label}
      </Txt>
    </View>
  );
}

const styles = StyleSheet.create({
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    alignSelf: 'flex-start',
    paddingHorizontal: space.xs + 2,
    paddingVertical: space.xxs,
    borderRadius: radius.pill,
  },
  compact: { paddingVertical: 2 },
  dotWrap: { width: 10, height: 10, alignItems: 'center', justifyContent: 'center' },
  halo: { position: 'absolute', width: 10, height: 10, borderRadius: 5, transform: [{ scale: 1.4 }] },
  dot: { width: 6, height: 6, borderRadius: 3 },
});
