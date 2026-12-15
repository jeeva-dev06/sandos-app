import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring, withTiming } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { BellRing, ChevronRight, X } from 'lucide-react-native';
import { useBanner } from '@/store/banner';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, motion, radius, space } from '@/theme/tokens';
import { Tap, Txt } from '@/components/ui';
import { useT } from '@/i18n';

export const BANNER_MS = 4_500;

/** Subtle top banner for pushes that arrive while the app is open. */
export function InAppBanner() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const banner = useBanner((s) => s.current);
  const hide = useBanner((s) => s.hide);
  const y = useSharedValue(-120);

  useEffect(() => {
    if (!banner) {
      y.value = withTiming(-120, { duration: motion.fast });
      return;
    }
    y.value = withSpring(0, motion.spring);
    const t = setTimeout(hide, BANNER_MS);
    return () => clearTimeout(t);
  }, [banner, hide, y]);

  const style = useAnimatedStyle(() => ({ transform: [{ translateY: y.value }] }));
  if (!banner) return null;

  const open = () => {
    hide();
    if (banner.href) router.push(banner.href);
  };

  return (
    <Animated.View pointerEvents="box-none" style={[styles.wrap, { top: insets.top + space.xs }, style]}>
      <View style={[styles.card, { backgroundColor: c.card, borderColor: c.hairline }, elevation(c, 3)]}>
        <Tap testID="in-app-banner" onPress={open} haptic="tap" scaleTo={0.99} style={styles.main} accessibilityRole="button">
          <View style={[styles.icon, { backgroundColor: c.accentTint }]}>
            <BellRing size={16} color={c.accent} />
          </View>
          <View style={{ flex: 1 }}>
            <Txt variant="bodyStrong" numberOfLines={1}>
              {banner.title}
            </Txt>
            {banner.body ? (
              <Txt variant="caption" tone="muted" numberOfLines={2}>
                {banner.body}
              </Txt>
            ) : null}
          </View>
          {banner.href ? <ChevronRight size={16} color={c.inkSubtle} /> : null}
        </Tap>
        <Tap testID="in-app-banner-close" onPress={hide} haptic={false} style={styles.close} accessibilityLabel={t('common.dismiss')}>
          <X size={16} color={c.inkSubtle} />
        </Tap>
      </View>
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  wrap: { position: 'absolute', left: space.md, right: space.md, zIndex: 50 },
  card: { flexDirection: 'row', alignItems: 'center', borderRadius: radius.lg, borderWidth: 1, paddingLeft: space.sm },
  main: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: space.sm, paddingVertical: space.sm, minHeight: 56 },
  icon: { width: 32, height: 32, borderRadius: 16, alignItems: 'center', justifyContent: 'center' },
  close: { width: 44, height: 56, alignItems: 'center', justifyContent: 'center' },
});
