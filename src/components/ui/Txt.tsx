import { Text, type TextProps, type TextStyle } from 'react-native';
import { useColors } from '@/theme/ThemeProvider';
import { tabular as tabularStyle, type, type ColorScheme, type TypeVariant } from '@/theme/tokens';

type Tone = 'ink' | 'muted' | 'subtle' | 'accent' | 'veg' | 'danger' | 'amber' | 'onAccent' | 'inverse';

export interface TxtProps extends TextProps {
  variant?: TypeVariant;
  tone?: Tone;
  color?: string;
  tabular?: boolean;
  center?: boolean;
  strike?: boolean;
  uppercase?: boolean;
}

const toneColor = (c: ColorScheme, tone: Tone): string =>
  ({
    ink: c.ink,
    muted: c.inkMuted,
    subtle: c.inkSubtle,
    accent: c.accent,
    veg: c.veg,
    danger: c.danger,
    amber: c.amber,
    onAccent: c.onAccent,
    inverse: c.inverseInk,
  })[tone];

export function Txt({
  variant = 'body',
  tone = 'ink',
  color,
  tabular,
  center,
  strike,
  uppercase,
  style,
  ...rest
}: TxtProps) {
  const colors = useColors();
  const s: TextStyle[] = [type[variant], { color: color ?? toneColor(colors, tone) }];
  if (tabular) s.push(tabularStyle);
  if (center) s.push({ textAlign: 'center' });
  if (strike) s.push({ textDecorationLine: 'line-through' });
  if (uppercase) s.push({ textTransform: 'uppercase' });
  return <Text allowFontScaling maxFontSizeMultiplier={1.4} style={[s, style]} {...rest} />;
}

/** Price text — always tabular. */
export function Price(props: Omit<TxtProps, 'tabular'>) {
  return <Txt variant="bodyStrong" {...props} tabular />;
}
