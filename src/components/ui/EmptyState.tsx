import type { ReactNode } from 'react';
import { StyleSheet, View } from 'react-native';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Button } from './Button';
import { Txt } from './Txt';

export function EmptyState({
  icon,
  title,
  body,
  actionLabel,
  onAction,
  testID,
}: {
  icon: ReactNode;
  title: string;
  body?: string;
  actionLabel?: string;
  onAction?: () => void;
  testID?: string;
}) {
  const c = useColors();
  return (
    <View style={styles.wrap} testID={testID}>
      <View style={[styles.icon, { backgroundColor: c.accentTint }]}>{icon}</View>
      <Txt variant="heading" center>
        {title}
      </Txt>
      {body ? (
        <Txt variant="body" tone="muted" center style={{ maxWidth: 280 }}>
          {body}
        </Txt>
      ) : null}
      {actionLabel && onAction ? (
        <Button label={actionLabel} onPress={onAction} size="md" style={{ marginTop: space.xs, minWidth: 200 }} />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { alignItems: 'center', justifyContent: 'center', padding: space.xxl, gap: space.xs },
  icon: { width: 72, height: 72, borderRadius: 36, alignItems: 'center', justifyContent: 'center', marginBottom: space.xs },
});
