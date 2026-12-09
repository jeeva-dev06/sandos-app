import { useEffect, useState } from 'react';
import { StyleSheet, View, type LayoutChangeEvent } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring } from 'react-native-reanimated';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, motion, radius } from '@/theme/tokens';
import { Tap } from './Tap';
import { Txt } from './Txt';

export interface SegmentOption<T extends string> {
  value: T;
  label: string;
  icon?: (active: boolean) => React.ReactNode;
}

export function Segmented<T extends string>({
  options,
  value,
  onChange,
  testID,
}: {
  options: SegmentOption<T>[];
  value: T;
  onChange: (v: T) => void;
  testID?: string;
}) {
  const c = useColors();
  const [width, setWidth] = useState(0);
  const index = Math.max(0, options.findIndex((o) => o.value === value));
  const x = useSharedValue(0);
  const segW = width / options.length;

  useEffect(() => {
    x.value = withSpring(index * segW, motion.spring);
  }, [index, segW, x]);

  const thumb = useAnimatedStyle(() => ({ transform: [{ translateX: x.value }] }));

  return (
    <View
      testID={testID}
      accessibilityRole="tablist"
      onLayout={(e: LayoutChangeEvent) => setWidth(e.nativeEvent.layout.width - 8)}
      style={[styles.track, { backgroundColor: c.cardSunken, borderColor: c.hairline }]}
    >
      {width > 0 ? (
        <Animated.View style={[styles.thumb, { width: segW, backgroundColor: c.card }, elevation(c, 1), thumb]} />
      ) : null}
      {options.map((o) => {
        const active = o.value === value;
        return (
          <Tap
            key={o.value}
            testID={`segment-${o.value}`}
            accessibilityRole="tab"
            accessibilityState={{ selected: active }}
            haptic="select"
            scaleTo={1}
            onPress={() => onChange(o.value)}
            style={styles.seg}
          >
            {o.icon?.(active)}
            <Txt variant="bodyStrong" color={active ? c.ink : c.inkMuted}>
              {o.label}
            </Txt>
          </Tap>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  track: { flexDirection: 'row', padding: 4, borderRadius: radius.lg, borderWidth: 1, height: 48 },
  thumb: { position: 'absolute', top: 4, bottom: 4, left: 4, borderRadius: radius.md },
  seg: { flex: 1, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6 },
});
