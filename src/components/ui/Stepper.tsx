import { StyleSheet, View } from 'react-native';
import { Minus, Plus } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius } from '@/theme/tokens';
import { Tap } from './Tap';
import { Txt } from './Txt';
import { useT } from '@/i18n';

export interface StepperProps {
  quantity: number;
  onAdd: () => void;
  onIncrement: () => void;
  onDecrement: () => void;
  disabled?: boolean;
  disabledLabel?: string;
  canIncrement?: boolean;
  /** Shown under ADD for dishes with modifiers. */
  hint?: string;
  name: string;
  compact?: boolean;
}

/** Floating ADD / − n + pill. */
export function Stepper({
  quantity,
  onAdd,
  onIncrement,
  onDecrement,
  disabled,
  disabledLabel,
  canIncrement = true,
  hint,
  name,
  compact,
}: StepperProps) {
  const c = useColors();
  const t = useT();
  const width = compact ? 92 : 104;
  if (quantity <= 0) {
    return (
      <View style={{ alignItems: 'center' }}>
        <Tap
          testID={`add-${name}`}
          accessibilityLabel={t(disabled ? 'stepper.unavailableA11y' : 'stepper.addA11y', { name })}
          disabled={disabled}
          onPress={onAdd}
          haptic="firm"
          style={[
            styles.pill,
            { width, backgroundColor: c.card, borderColor: disabled ? c.hairline : c.accent },
            elevation(c, 2),
          ]}
        >
          <Txt variant="label" color={disabled ? c.inkSubtle : c.accent} style={{ letterSpacing: 0.8 }}>
            {disabled ? disabledLabel ?? t('common.add') : t('stepper.add')}
          </Txt>
        </Tap>
        {hint && !disabled ? (
          <Txt variant="micro" tone="subtle" style={{ marginTop: 4, letterSpacing: 0.2 }}>
            {hint}
          </Txt>
        ) : null}
      </View>
    );
  }
  return (
    <View
      style={[styles.pill, styles.row, { width, backgroundColor: c.accent, borderColor: c.accent }, elevation(c, 2)]}
    >
      <Tap testID={`dec-${name}`} accessibilityLabel={t('stepper.removeOneA11y', { name })} onPress={onDecrement} style={styles.hit} haptic="tap">
        <Minus size={16} color={c.onAccent} strokeWidth={2.6} />
      </Tap>
      <Txt testID={`qty-${name}`} variant="label" color={c.onAccent} tabular>
        {quantity}
      </Txt>
      <Tap
        testID={`inc-${name}`}
        accessibilityLabel={t('stepper.addOneA11y', { name })}
        accessibilityState={{ disabled: !canIncrement }}
        onPress={onIncrement}
        style={[styles.hit, { opacity: canIncrement ? 1 : 0.45 }]}
        haptic={canIncrement ? 'tap' : false}
      >
        <Plus size={16} color={c.onAccent} strokeWidth={2.6} />
      </Tap>
    </View>
  );
}

const styles = StyleSheet.create({
  pill: {
    height: 40,
    borderRadius: radius.md,
    borderWidth: 1.5,
    alignItems: 'center',
    justifyContent: 'center',
  },
  row: { flexDirection: 'row', justifyContent: 'space-between' },
  hit: { width: 36, height: 40, alignItems: 'center', justifyContent: 'center' },
});
