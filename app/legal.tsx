import { ScrollView, View, Linking, TouchableOpacity, Text } from 'react-native';
import { Stack } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Phone, Mail, ShieldCheck, ChevronRight } from 'lucide-react-native';
import { ScreenHeader } from '@/components/ui';
import { Txt } from '@/components/ui';
import { useTheme } from '@/theme/ThemeProvider';
import { useT } from '@/i18n';
import { usePrefs } from '@/store/prefs';
import { useStores } from '@/hooks/useCatalog';
import { useAppConfig } from '@/hooks/useAppConfig';
import { BrandConfig, supportContact } from '@/config/brand';

function ExternalLinkRow({ label, url }: { label: string; url?: string }) {
  const { colors } = useTheme();

  if (!url) return null;

  return (
    <TouchableOpacity
      activeOpacity={0.7}
      onPress={() => Linking.openURL(url).catch(() => {})}
      style={{
        flexDirection: 'row',
        alignItems: 'center',
        justifyContent: 'space-between',
        paddingVertical: 16,
        borderBottomWidth: 1,
        borderBottomColor: colors.hairline,
      }}
    >
      <Txt variant="body" color={colors.ink}>
        {label}
      </Txt>
      <ChevronRight size={20} color={colors.inkMuted} />
    </TouchableOpacity>
  );
}

export default function LegalScreen() {
  const { colors } = useTheme();
  const insets = useSafeAreaInsets();
  const { data: config } = useAppConfig();
  const t = useT();
  const storeCode = usePrefs((s) => s.storeCode);
  const { data: stores } = useStores();
  const store = stores?.find(s => s.code === storeCode);
  const support = supportContact(store);

  return (
    <View style={{ flex: 1, backgroundColor: colors.canvas }}>
      <Stack.Screen options={{ headerShown: false }} />
      <ScreenHeader title={t('legal.title')} />

      <ScrollView contentContainerStyle={{ padding: 16, paddingBottom: insets.bottom + 24 }}>
        {store?.fssaiLicense && (
          <View style={{
            backgroundColor: colors.card,
            borderRadius: 16,
            padding: 16,
            marginBottom: 24,
            borderWidth: 1,
            borderColor: colors.hairline
          }}>
            <View style={{ flexDirection: 'row', alignItems: 'center', marginBottom: 12 }}>
              <ShieldCheck size={24} color={colors.accent} style={{ marginRight: 8 }} />
              <Txt variant="heading" color={colors.ink}>
                FSSAI License
              </Txt>
            </View>
            <Txt variant="body" tone="muted" style={{ marginBottom: 4 }}>
              License No. {store.fssaiLicense}
            </Txt>
            <Txt variant="caption" tone="muted">
              {store.name}
            </Txt>
          </View>
        )}

        <Txt variant="heading" color={colors.ink} style={{ marginBottom: 8, marginTop: 8 }}>
          {t('legal.support')}
        </Txt>

        <View style={{ marginBottom: 32 }}>
          <TouchableOpacity
            activeOpacity={0.7}
            onPress={() => Linking.openURL(`tel:${support.phone}`).catch(() => {})}
            style={{
              flexDirection: 'row',
              alignItems: 'center',
              paddingVertical: 16,
              borderBottomWidth: 1,
              borderBottomColor: colors.hairline,
            }}
          >
            <View style={{ width: 40 }}>
              <Phone size={20} color={colors.inkMuted} />
            </View>
            <Txt variant="body" color={colors.ink}>
              Call Support
            </Txt>
          </TouchableOpacity>

          <TouchableOpacity
            activeOpacity={0.7}
            onPress={() => Linking.openURL(`mailto:${support.email}`).catch(() => {})}
            style={{
              flexDirection: 'row',
              alignItems: 'center',
              paddingVertical: 16,
              borderBottomWidth: 1,
              borderBottomColor: colors.hairline,
            }}
          >
            <View style={{ width: 40 }}>
              <Mail size={20} color={colors.inkMuted} />
            </View>
            <Txt variant="body" color={colors.ink}>
              Email Support
            </Txt>
          </TouchableOpacity>
        </View>

        <Txt variant="heading" color={colors.ink} style={{ marginBottom: 8 }}>
          {t('legal.policies')}
        </Txt>

        <View style={{ marginBottom: 32 }}>
          <ExternalLinkRow label={t('legal.tos')} url={config?.termsUrl || BrandConfig.legalUrls.terms} />
          <ExternalLinkRow label={t('legal.privacy')} url={config?.privacyUrl || BrandConfig.legalUrls.privacy} />
          <ExternalLinkRow label={t('legal.refund')} url={config?.cancellationPolicyUrl || BrandConfig.legalUrls.refund} />
        </View>
      </ScrollView>
    </View>
  );
}
