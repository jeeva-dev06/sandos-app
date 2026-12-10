import { ReactNode } from 'react';
import { View, Text, Linking } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useAppConfig } from '@/hooks/useAppConfig';
import { useTheme } from '@/theme/ThemeProvider';
import { Button, Txt } from './ui';
import { CloudOff, Download, Wrench } from 'lucide-react-native';

export function AppGate({ children }: { children: ReactNode }) {
  const { data, refetch, isError } = useAppConfig();
  const { colors } = useTheme();
  const insets = useSafeAreaInsets();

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
          We'll be back shortly
        </Txt>
        <Txt variant="body" tone="muted" style={{ marginBottom: 32, textAlign: 'center' }}>
          {data.maintenanceMessage || 'Sandos is temporarily offline for planned maintenance. Hang tight, we are working fast!'}
        </Txt>
        <Button label="Check Again" onPress={() => refetch()} style={{ width: '100%' }} size="lg" />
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
          Update Required
        </Txt>
        <Txt variant="body" tone="muted" style={{ marginBottom: 32, textAlign: 'center' }}>
          To keep your ordering experience crisp and reliable, please update Sandos to the latest version.
        </Txt>
        <Button
          label="Update App"
          onPress={() => {
            if (data.storeLink) {
              Linking.openURL(data.storeLink).catch(() => {});
            }
          }}
          style={{ width: '100%' }}
          size="lg"
        />
      </View>
    );
  }

  return <>{children}</>;
}
