import { useEffect } from 'react';
import { StyleSheet } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring, withTiming } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useToast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, motion, radius, space } from '@/theme/tokens';
import { Txt } from './Txt';

export function ToastHost() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const { message, tone, id, hide } = useToast();
  const y = useSharedValue(-120);

  useEffect(() => {
    if (!message) return;
    y.value = withSpring(0, motion.spring);
    const t = setTimeout(() => {
      y.value = withTiming(-120, { duration: motion.base });
      setTimeout(hide, motion.base);
    }, 2600);
    return () => clearTimeout(t);
  }, [id, message, hide, y]);

  const style = useAnimatedStyle(() => ({ transform: [{ translateY: y.value }] }));
  if (!message) return null;
  const bg = tone === 'error' ? c.danger : tone === 'success' ? c.veg : c.ink;
  return (
    <Animated.View
      pointerEvents="none"
      accessibilityLiveRegion="polite"
      style={[styles.toast, { top: insets.top + space.xs, backgroundColor: bg }, elevation(c, 3), style]}
    >
      <Txt variant="bodyStrong" color={tone === 'neutral' ? c.inverseInk : '#FFFFFF'}>
        {message}
      </Txt>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  toast: {
    position: 'absolute',
    left: space.md,
    right: space.md,
    paddingHorizontal: space.md,
    paddingVertical: space.sm,
    borderRadius: radius.md,
    zIndex: 100,
  },
});
