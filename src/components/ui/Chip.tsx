import type { ReactNode } from 'react';
import { StyleSheet } from 'react-native';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Tap } from './Tap';
import { Txt } from './Txt';

export interface ChipProps {
  label: string;
  selected?: boolean;
  onPress?: () => void;
  icon?: ReactNode;
  testID?: string;
}

export function Chip({ label, selected, onPress, icon, testID }: ChipProps) {
  const c = useColors();
  return (
    <Tap
      testID={testID}
      haptic="select"
      hitSlop={6}
      accessibilityRole="button"
      onPress={onPress}
      accessibilityState={{ selected: !!selected }}
      style={[
        styles.chip,
        {
          backgroundColor: selected ? c.accentTint : c.card,
          borderColor: selected ? c.accent : c.hairline,
        },
      ]}
    >
      {icon}
      <Txt variant="caption" color={selected ? c.accent : c.ink} style={{ fontSize: 13 }}>
        {label}
      </Txt>
    </Tap>
  );
}

const styles = StyleSheet.create({
  chip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    minHeight: 36,
    paddingHorizontal: space.sm,
    borderRadius: radius.pill,
    borderWidth: 1,
  },
});
