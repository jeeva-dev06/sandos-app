import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSequence, withSpring } from 'react-native-reanimated';
import { router } from 'expo-router';
import { ChevronRight, ShoppingBag } from 'lucide-react-native';
import { cartCount, cartPreviewTotal } from '@/domain/cart';
import { formatINR, pluralize } from '@/lib/format';
import { useCart } from '@/store/cart';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, motion, radius, space } from '@/theme/tokens';
import { Tap, Txt } from '@/components/ui';

export const CART_PILL_HEIGHT = 60;

/** Spring-animated "View Cart" bar docked above the tab bar. */
export function CartPillBar() {
  const c = useColors();
  const lines = useCart((s) => s.lines);
  const count = cartCount(lines);
  const total = cartPreviewTotal(lines);
  const y = useSharedValue(count > 0 ? 0 : 120);
  const bump = useSharedValue(1);

  useEffect(() => {
    y.value = withSpring(count > 0 ? 0 : 120, motion.spring);
    if (count > 0) bump.value = withSequence(withSpring(1.04, motion.spring), withSpring(1, motion.spring));
  }, [count, y, bump]);

  const style = useAnimatedStyle(() => ({ transform: [{ translateY: y.value }, { scale: bump.value }] }));
  if (count === 0) return null;

  return (
    <Animated.View style={[styles.wrap, style]} pointerEvents="box-none">
      <Tap
        testID="view-cart"
        accessibilityLabel={`View cart, ${pluralize(count, 'item')}, ${formatINR(total)}`}
        haptic="firm"
        scaleTo={0.98}
        onPress={() => router.push('/checkout')}
        style={[styles.pill, { backgroundColor: c.accent }, elevation(c, 3)]}
      >
        <View style={[styles.bag, { backgroundColor: 'rgba(255,255,255,0.18)' }]}>
          <ShoppingBag size={18} color={c.onAccent} />
        </View>
        <View style={{ flex: 1 }}>
          <Txt variant="caption" color={c.onAccent} tabular style={{ opacity: 0.9 }}>
            {pluralize(count, 'item')} added
          </Txt>
          <Txt variant="heading" color={c.onAccent} tabular>
            {formatINR(total)}
            <Txt variant="caption" color={c.onAccent} style={{ opacity: 0.85 }}>
              {'  plus taxes'}
            </Txt>
          </Txt>
        </View>
        <Txt variant="label" color={c.onAccent}>
          View Cart
        </Txt>
        <ChevronRight size={18} color={c.onAccent} />
      </Tap>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  wrap: { paddingHorizontal: space.md, paddingBottom: space.xs },
  pill: {
    height: CART_PILL_HEIGHT,
    borderRadius: radius.lg,
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: space.sm,
    gap: space.sm,
  },
  bag: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
});
