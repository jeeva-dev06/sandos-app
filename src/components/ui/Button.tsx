import type { ReactNode } from 'react';
import { StyleSheet, View, type StyleProp, type ViewStyle } from 'react-native';
import { useColors } from '@/theme/ThemeProvider';
import { MIN_TAP, radius, space } from '@/theme/tokens';
import { Tap } from './Tap';
import { Txt } from './Txt';

export interface ButtonProps {
  label: string;
  onPress?: () => void;
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger';
  size?: 'lg' | 'md' | 'sm';
  disabled?: boolean;
  loading?: boolean;
  loadingLabel?: string;
  icon?: ReactNode;
  trailing?: ReactNode;
  style?: StyleProp<ViewStyle>;
  testID?: string;
  accessibilityLabel?: string;
}

export function Button({
  label,
  onPress,
  variant = 'primary',
  size = 'lg',
  disabled,
  loading,
  loadingLabel,
  icon,
  trailing,
  style,
  testID,
  accessibilityLabel,
}: ButtonProps) {
  const c = useColors();
  const inactive = disabled || loading;
  const bg = {
    primary: inactive ? c.inkSubtle : c.accent,
    secondary: c.accentTint,
    ghost: 'transparent',
    danger: c.dangerTint,
  }[variant];
  const fg = {
    primary: c.onAccent,
    secondary: c.accent,
    ghost: c.accent,
    danger: c.danger,
  }[variant];
  const height = size === 'lg' ? 56 : size === 'md' ? MIN_TAP : 40;
  return (
    <Tap
      testID={testID}
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityState={{ disabled: !!inactive, busy: !!loading }}
      disabled={inactive}
      onPress={onPress}
      haptic={variant === 'primary' ? 'firm' : 'tap'}
      style={[
        styles.base,
        {
          backgroundColor: bg,
          minHeight: height,
          borderRadius: size === 'sm' ? radius.md : radius.lg,
          paddingHorizontal: size === 'sm' ? space.sm : space.lg,
          opacity: inactive && variant !== 'primary' ? 0.5 : 1,
          borderWidth: variant === 'ghost' ? StyleSheet.hairlineWidth * 2 : 0,
          borderColor: c.hairline,
        },
        style,
      ]}
    >
      <View style={styles.row}>
        {icon}
        <Txt variant="label" color={fg} style={size === 'sm' ? { fontSize: 13 } : undefined} tabular>
          {loading && loadingLabel ? loadingLabel : label}
        </Txt>
      </View>
      {trailing ? <View style={styles.trailing}>{trailing}</View> : null}
    </Tap>
  );
}

const styles = StyleSheet.create({
  base: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center' },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  trailing: { position: 'absolute', right: space.lg },
});
