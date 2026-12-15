import { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withRepeat, withTiming } from 'react-native-reanimated';
import { Check } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { currentStepIndex, trackerSteps } from '@/domain/tracker';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Txt } from '@/components/ui';
import { useT } from '@/i18n';

function PulseDot({ color }: { color: string }) {
  const s = useSharedValue(1);
  useEffect(() => {
    s.value = withRepeat(withTiming(1.8, { duration: 1100 }), -1, false);
  }, [s]);
  const ring = useAnimatedStyle(() => ({ transform: [{ scale: s.value }], opacity: 2 - s.value }));
  return (
    <View style={styles.dotWrap}>
      <Animated.View style={[styles.ring, { backgroundColor: color }, ring]} />
      <View style={[styles.dot, { backgroundColor: color }]} />
    </View>
  );
}

export function Timeline({ order }: { order: Pick<CustomerOrder, 'status' | 'fulfillmentType'> }) {
  const c = useColors();
  const t = useT();
  const steps = trackerSteps(order.fulfillmentType, t);
  const current = currentStepIndex(order);
  return (
    <View testID="timeline" accessibilityRole="progressbar">
      {steps.map((step, i) => {
        const done = i < current || (i === current && order.status === 'COMPLETED');
        const active = i === current && order.status !== 'COMPLETED';
        const last = i === steps.length - 1;
        const color = done || active ? c.accent : c.hairline;
        return (
          <View key={step.status} style={styles.row} testID={`step-${step.status}`} accessibilityState={{ selected: active }}>
            <View style={styles.rail}>
              {active ? (
                <PulseDot color={c.accent} />
              ) : (
                <View style={[styles.node, { backgroundColor: done ? c.accent : c.card, borderColor: color }]}>
                  {done ? <Check size={12} color={c.onAccent} strokeWidth={3} /> : null}
                </View>
              )}
              {!last ? <View style={[styles.line, { backgroundColor: i < current ? c.accent : c.hairline }]} /> : null}
            </View>
            <View style={{ flex: 1, paddingBottom: last ? 0 : space.lg }}>
              <Txt variant={active ? 'heading' : 'bodyStrong'} tone={done || active ? 'ink' : 'subtle'}>
                {step.label}
              </Txt>
              {active || (done && last) ? (
                <Txt variant="caption" tone="muted">
                  {step.hint}
                </Txt>
              ) : null}
            </View>
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', gap: space.sm },
  rail: { width: 24, alignItems: 'center' },
  node: { width: 22, height: 22, borderRadius: 11, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  line: { width: 2, flex: 1, marginVertical: 2, borderRadius: 1 },
  dotWrap: { width: 22, height: 22, alignItems: 'center', justifyContent: 'center' },
  ring: { position: 'absolute', width: 14, height: 14, borderRadius: 7 },
  dot: { width: 14, height: 14, borderRadius: 7 },
});
