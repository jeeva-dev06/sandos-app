import { StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { BottomTabBarProps } from 'expo-router/tabs';
import { Heart, House, ReceiptText, UserRound } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { CartPillBar } from '@/components/cart/CartPillBar';
import { Tap, Txt } from '@/components/ui';

export const TAB_BAR_HEIGHT = 60;

const ICONS = { index: House, orders: ReceiptText, favorites: Heart, profile: UserRound } as const;
const LABELS = { index: 'Home', orders: 'Orders', favorites: 'Favourites', profile: 'Profile' } as const;

export function SandosTabBar({ state, navigateToTab }: BottomTabBarProps) {
  const c = useColors();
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
          const focused = state.index === index;
          const color = focused ? c.accent : c.inkMuted;
          return (
            <Tap
              key={route.key}
              testID={`tab-${name}`}
              accessibilityRole="tab"
              accessibilityState={{ selected: focused }}
              accessibilityLabel={LABELS[name] ?? route.name}
              haptic="select"
              scaleTo={0.92}
              onPress={() => {
                if (!focused) navigateToTab(route.key);
              }}
              style={styles.tab}
            >
              <Icon size={22} color={color} strokeWidth={focused ? 2.4 : 1.8} fill={focused && name === 'favorites' ? color : 'transparent'} />
              <Txt variant="micro" color={color} style={{ letterSpacing: 0.3 }}>
                {LABELS[name] ?? route.name}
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
