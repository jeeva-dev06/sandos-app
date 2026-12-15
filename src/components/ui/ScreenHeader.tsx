import type { ReactNode } from 'react';
import { StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { ArrowLeft } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Tap } from './Tap';
import { Txt } from './Txt';
import { useT } from '@/i18n';

export function goBack(): void {
  if (router.canGoBack()) router.back();
  else router.replace('/');
}

export function ScreenHeader({
  title,
  subtitle,
  right,
  onBack = goBack,
  safeTop = true,
}: {
  title: string;
  subtitle?: string;
  right?: ReactNode;
  onBack?: () => void;
  safeTop?: boolean;
}) {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  return (
    <View
      style={[
        styles.bar,
        { paddingTop: (safeTop ? insets.top : 0) + space.xs, backgroundColor: c.canvas, borderBottomColor: c.hairline },
      ]}
    >
      <Tap onPress={onBack} accessibilityLabel={t('common.goBack')} style={[styles.back, { backgroundColor: c.card, borderColor: c.hairline }]}>
        <ArrowLeft size={20} color={c.ink} />
      </Tap>
      <View style={{ flex: 1 }}>
        <Txt variant="heading" numberOfLines={1}>
          {title}
        </Txt>
        {subtitle ? (
          <Txt variant="caption" tone="muted" numberOfLines={1}>
            {subtitle}
          </Txt>
        ) : null}
      </View>
      {right}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.sm,
    paddingHorizontal: space.md,
    paddingBottom: space.sm,
    borderBottomWidth: 1,
  },
  back: { width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center', borderWidth: 1 },
});
