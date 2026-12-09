import type { ComponentProps, ReactNode } from 'react';
import { StyleSheet, TextInput, View, type TextInputProps } from 'react-native';
import { useColors } from '@/theme/ThemeProvider';
import { fonts, MIN_TAP, radius, space } from '@/theme/tokens';
import { Txt } from './Txt';

export interface TextFieldProps extends TextInputProps {
  ref?: ComponentProps<typeof TextInput>['ref'];
  label?: string;
  error?: string | null;
  prefix?: ReactNode;
  hint?: string;
}

export function TextField({ label, error, prefix, hint, style, ref, ...rest }: TextFieldProps) {
  const c = useColors();
  return (
    <View style={{ gap: 6 }}>
      {label ? (
        <Txt variant="caption" tone="muted">
          {label}
        </Txt>
      ) : null}
      <View
        style={[
          styles.box,
          { backgroundColor: c.card, borderColor: error ? c.danger : c.hairline },
        ]}
      >
        {prefix}
        <TextInput
          ref={ref}
          placeholderTextColor={c.inkSubtle}
          selectionColor={c.accent}
          style={[styles.input, { color: c.ink }, style]}
          {...rest}
        />
      </View>
      {error ? (
        <Txt variant="caption" tone="danger">
          {error}
        </Txt>
      ) : hint ? (
        <Txt variant="caption" tone="subtle">
          {hint}
        </Txt>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: {
    flexDirection: 'row',
    alignItems: 'center',
    minHeight: MIN_TAP + 4,
    borderRadius: radius.md,
    borderWidth: 1,
    paddingHorizontal: space.md,
    gap: space.xs,
  },
  input: { flex: 1, fontFamily: fonts.medium, fontSize: 15, paddingVertical: space.sm },
});
