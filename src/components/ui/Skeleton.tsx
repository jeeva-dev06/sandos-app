import { useEffect } from 'react';
import { StyleSheet, View, type DimensionValue, type StyleProp, type ViewStyle } from 'react-native';
import Animated, {
  Easing,
  useAnimatedStyle,
  useSharedValue,
  withRepeat,
  withTiming,
} from 'react-native-reanimated';
import { useColors } from '@/theme/ThemeProvider';
import { radius as radii, space } from '@/theme/tokens';

export function Shimmer({
  width = '100%',
  height = 14,
  radius = radii.sm,
  style,
}: {
  width?: DimensionValue;
  height?: number;
  radius?: number;
  style?: StyleProp<ViewStyle>;
}) {
  const c = useColors();
  const x = useSharedValue(-1);
  useEffect(() => {
    x.value = withRepeat(withTiming(1, { duration: 1200, easing: Easing.inOut(Easing.quad) }), -1, false);
  }, [x]);
  const band = useAnimatedStyle(() => ({ transform: [{ translateX: x.value * 240 }, { skewX: '-18deg' }] }));
  return (
    <View
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
      style={[{ width, height, borderRadius: radius, backgroundColor: c.shimmerBase, overflow: 'hidden' }, style]}
    >
      <Animated.View style={[StyleSheet.absoluteFill, { width: 80, backgroundColor: c.shimmerHighlight, opacity: 0.9 }, band]} />
    </View>
  );
}

/** Skeleton matching the dish card silhouette. */
export function DishCardSkeleton() {
  return (
    <View style={styles.dish} testID="dish-skeleton">
      <View style={{ flex: 1, gap: space.xs }}>
        <Shimmer width={14} height={14} radius={3} />
        <Shimmer width="70%" height={16} />
        <Shimmer width="30%" height={14} />
        <Shimmer width="90%" height={12} />
        <Shimmer width="60%" height={12} />
      </View>
      <Shimmer width={116} height={116} radius={radii.lg} />
    </View>
  );
}

export function HomeSkeleton() {
  return (
    <View style={{ paddingHorizontal: space.md, gap: space.md }} testID="home-skeleton">
      <Shimmer height={132} radius={radii.xl} />
      <View style={{ flexDirection: 'row', gap: space.xs }}>
        {[72, 96, 84, 70].map((w) => (
          <Shimmer key={w} width={w} height={36} radius={radii.pill} />
        ))}
      </View>
      {[0, 1, 2, 3].map((i) => (
        <DishCardSkeleton key={i} />
      ))}
    </View>
  );
}

export function ListSkeleton({ rows = 4, height = 96 }: { rows?: number; height?: number }) {
  return (
    <View style={{ gap: space.sm, padding: space.md }} testID="list-skeleton">
      {Array.from({ length: rows }, (_, i) => (
        <Shimmer key={i} height={height} radius={radii.lg} />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  dish: { flexDirection: 'row', gap: space.md, paddingVertical: space.md },
});
