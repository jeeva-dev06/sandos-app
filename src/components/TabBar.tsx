import { StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { BottomTabBarProps } from 'expo-router/tabs';
import { Heart, House, ReceiptText, UserRound } from 'lucide-react-native';
import { useT } from '@/i18n';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { CartPillBar } from '@/components/cart/CartPillBar';
import { Tap, Txt } from '@/components/ui';

export const TAB_BAR_HEIGHT = 60;

const ICONS = { index: House, orders: ReceiptText, favorites: Heart, profile: UserRound } as const;
const LABEL_KEYS = { index: 'nav.home', orders: 'nav.orders', favorites: 'nav.favorites', profile: 'nav.profile' } as const;

export function SandosTabBar({ state, navigateToTab }: BottomTabBarProps) {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  return (
    <View style={styles.dock} pointerEvents="box-none">
      <CartPillBar />
      <View
        accessibilityRole="tablist"
        style={[styles.bar, { backgroundColor: c.card, borderTopColor: c.hairline, paddingBottom: Math.max(insets.bottom, space.xs) }]}
      >
        {state.routes.map((route, index) => {
          const name = route.name as keyof typeof ICONS;
          const Icon = ICONS[name] ?? House;
          const labelKey = LABEL_KEYS[name];
          const label = labelKey ? t(labelKey) : route.name;
          const focused = state.index === index;
          const color = focused ? c.accent : c.inkMuted;
          return (
            <Tap
              key={route.key}
              testID={`tab-${name}`}
              accessibilityRole="tab"
              accessibilityState={{ selected: focused }}
              accessibilityLabel={label}
              haptic="select"
              scaleTo={0.92}
              onPress={() => {
                if (!focused) navigateToTab(route.key);
              }}
              style={styles.tab}
            >
              <Icon size={22} color={color} strokeWidth={focused ? 2.4 : 1.8} fill={focused && name === 'favorites' ? color : 'transparent'} />
              <Txt variant="micro" color={color} style={{ letterSpacing: 0.3 }}>
                {label}
              </Txt>
            </Tap>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  dock: { position: 'absolute', left: 0, right: 0, bottom: 0 },
  bar: { flexDirection: 'row', borderTopWidth: 1, paddingTop: space.xs },
  tab: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: 4, minHeight: 48 },
});
