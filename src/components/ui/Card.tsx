import type { ReactNode } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius, space } from '@/theme/tokens';

export function Card({
  children,
  style,
  padded = true,
  raised = false,
  testID,
}: {
  children: ReactNode;
  style?: StyleProp<ViewStyle>;
  padded?: boolean;
  raised?: boolean;
  testID?: string;
}) {
  const c = useColors();
  return (
    <View
      testID={testID}
      style={[
        {
          backgroundColor: c.card,
          borderRadius: radius.lg,
          borderWidth: 1,
          borderColor: c.hairline,
          padding: padded ? space.md : 0,
        },
        raised ? elevation(c, 1) : null,
        style,
      ]}
    >
      {children}
    </View>
  );
}

export function Divider({ dashed, style }: { dashed?: boolean; style?: StyleProp<ViewStyle> }) {
  const c = useColors();
  return (
    <View
      style={[
        { height: 0, borderTopWidth: 1, borderColor: c.hairline, borderStyle: dashed ? 'dashed' : 'solid' },
        style,
      ]}
    />
  );
}
