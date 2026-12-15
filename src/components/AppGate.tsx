import { ReactNode, useState } from 'react';
import { View, Linking, Platform } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useAppConfig } from '@/hooks/useAppConfig';
import { useTheme } from '@/theme/ThemeProvider';
import { Button, Txt } from './ui';
import { Download, Wrench } from 'lucide-react-native';
import { useT } from '@/i18n';

export type StoreOpenResult = 'opened' | 'missing' | 'failed';

/**
 * Opens the store page for a forced update. Never fails silently: a missing link or a device that cannot open
 * it comes back as 'missing' / 'failed', so the gate can tell the customer how to update by hand.
 */
export async function openStoreLink(link: string | null | undefined): Promise<StoreOpenResult> {
  const url = link?.trim();
  if (!url) return 'missing';
  try {
    await Linking.openURL(url);
    return 'opened';
  } catch {
    return 'failed';
  }
}

export function AppGate({ children }: { children: ReactNode }) {
  const { data, refetch, isError } = useAppConfig();
  const { colors } = useTheme();
  const insets = useSafeAreaInsets();
  const t = useT();
  const [updateProblem, setUpdateProblem] = useState(false);
  const store = t(Platform.OS === 'android' ? 'gate.store.android' : 'gate.store.ios');

  if (!data) {
    // If it's still fetching or failed, we let the app boot.
    // Non-blocking approach.
    return <>{children}</>;
  }

  if (data.maintenanceMode) {
    return (
      <View
        style={{
          flex: 1,
          backgroundColor: colors.canvas,
          alignItems: 'center',
          justifyContent: 'center',
          padding: 24,
          paddingTop: insets.top,
          paddingBottom: insets.bottom,
        }}
      >
        <View style={{ width: 80, height: 80, borderRadius: 40, backgroundColor: colors.inkMuted, alignItems: 'center', justifyContent: 'center', marginBottom: 24 }}>
          <Wrench size={40} color={colors.ink} />
        </View>
        <Txt variant="heading" color={colors.ink} style={{ marginBottom: 12, textAlign: 'center' }}>
          {t('gate.maintenanceTitle')}
        </Txt>
        <Txt variant="body" tone="muted" style={{ marginBottom: 32, textAlign: 'center' }}>
          {data.maintenanceMessage || t('gate.maintenanceBody')}
        </Txt>
        <Button testID="gate-check-again" label={t('gate.checkAgain')} onPress={() => void refetch()} style={{ width: '100%' }} size="lg" />
      </View>
    );
  }

  if (data.forceUpdate) {
    return (
      <View
        style={{
          flex: 1,
          backgroundColor: colors.canvas,
          alignItems: 'center',
          justifyContent: 'center',
          padding: 24,
          paddingTop: insets.top,
          paddingBottom: insets.bottom,
        }}
      >
        <View style={{ width: 80, height: 80, borderRadius: 40, backgroundColor: colors.inkMuted, alignItems: 'center', justifyContent: 'center', marginBottom: 24 }}>
          <Download size={40} color={colors.ink} />
        </View>
        <Txt variant="heading" color={colors.ink} style={{ marginBottom: 12, textAlign: 'center' }}>
          {t('gate.updateTitle')}
        </Txt>
        <Txt variant="body" tone="muted" style={{ marginBottom: 32, textAlign: 'center' }}>
          {t('gate.updateBody')}
        </Txt>
        <Button
          testID="gate-update"
          label={t('gate.updateCta')}
          onPress={async () => {
            setUpdateProblem(false);
            const result = await openStoreLink(data.storeLink);
            setUpdateProblem(result !== 'opened');
          }}
          style={{ width: '100%' }}
          size="lg"
        />
        {updateProblem ? (
          <Txt
            testID="gate-update-failed"
            variant="body"
            color={colors.nonVeg}
            accessibilityRole="alert"
            accessibilityLiveRegion="polite"
            style={{ marginTop: 16, textAlign: 'center' }}
          >
            {t('gate.updateFailed', { store })}
          </Txt>
        ) : null}
      </View>
    );
  }

  return <>{children}</>;
}
