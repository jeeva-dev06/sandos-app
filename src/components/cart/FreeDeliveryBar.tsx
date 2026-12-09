import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring } from 'react-native-reanimated';
import { Bike, PartyPopper } from 'lucide-react-native';
import type { FreeDeliveryProgress } from '@/domain/quote';
import { useColors } from '@/theme/ThemeProvider';
import { motion, radius, space } from '@/theme/tokens';
import { Txt } from '@/components/ui';

export function FreeDeliveryBar({ progress }: { progress: FreeDeliveryProgress }) {
  const c = useColors();
  const w = useSharedValue(progress.progress);
  useEffect(() => {
    w.value = withSpring(progress.progress, motion.springSoft);
  }, [progress.progress, w]);
  const fill = useAnimatedStyle(() => ({ width: `${Math.round(w.value * 100)}%` }));
  const color = progress.unlocked ? c.veg : c.accent;
  return (
    <View testID="free-delivery-bar" style={[styles.card, { backgroundColor: progress.unlocked ? c.vegTint : c.accentTint }]}>
      <View style={styles.row}>
        {progress.unlocked ? <PartyPopper size={16} color={color} /> : <Bike size={16} color={color} />}
        <Txt variant="bodyStrong" color={color} tabular testID="free-delivery-message">
          {progress.message}
        </Txt>
      </View>
      <View style={[styles.track, { backgroundColor: c.card }]}>
        <Animated.View style={[styles.fill, { backgroundColor: color }, fill]} />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderRadius: radius.lg, padding: space.md, gap: space.xs },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  track: { height: 6, borderRadius: 3, overflow: 'hidden' },
  fill: { height: 6, borderRadius: 3 },
});
