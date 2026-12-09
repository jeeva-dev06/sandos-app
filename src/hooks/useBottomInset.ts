import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { cartCount } from '@/domain/cart';
import { useCart } from '@/store/cart';
import { space } from '@/theme/tokens';
import { CART_PILL_HEIGHT } from '@/components/cart/CartPillBar';
import { TAB_BAR_HEIGHT } from '@/components/TabBar';

/** Scroll padding so content clears the tab bar and the floating cart pill. */
export function useTabScreenBottomPadding(): number {
  const insets = useSafeAreaInsets();
  const hasCart = useCart((s) => cartCount(s.lines) > 0);
  return TAB_BAR_HEIGHT + Math.max(insets.bottom, space.xs) + (hasCart ? CART_PILL_HEIGHT + space.xs : 0) + space.lg;
}
