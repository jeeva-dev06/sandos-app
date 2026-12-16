import type { ReactNode } from 'react';
import { ScrollView, View, TouchableOpacity } from 'react-native';
import { Stack } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Phone, Mail, ShieldCheck, ChevronRight } from 'lucide-react-native';
import { ScreenHeader } from '@/components/ui';
import { Txt } from '@/components/ui';
import { useTheme } from '@/theme/ThemeProvider';
import { useT } from '@/i18n';
import { useActiveStore } from '@/hooks/useCatalog';
import { useAppConfig } from '@/hooks/useAppConfig';
import { BrandConfig, supportContact } from '@/config/brand';
import { openExternalLink, telUrl } from '@/lib/links';

function LinkRow({ testID, label, icon, url, trailing }: { testID: string; label: string; icon?: ReactNode; url: string; trailing?: boolean }) {
  const { colors } = useTheme();
  return (
    <TouchableOpacity
      testID={testID}
      activeOpacity={0.7}
      accessibilityRole={trailing ? 'link' : 'button'}
      accessibilityLabel={label}
      onPress={() => void openExternalLink(url)}
      style={{
        flexDirection: 'row',
        alignItems: 'center',
        justifyContent: trailing ? 'space-between' : 'flex-start',
        paddingVertical: 16,
        borderBottomWidth: 1,
        borderBottomColor: colors.hairline,
      }}
    >
      {icon ? <View style={{ width: 40 }}>{icon}</View> : null}
      <Txt variant="body" color={colors.ink}>
        {label}
      </Txt>
      {trailing ? <ChevronRight size={20} color={colors.inkMuted} /> : null}
    </TouchableOpacity>
  );
}

export default function LegalScreen() {
  const { colors } = useTheme();
  const insets = useSafeAreaInsets();
  const { data: config } = useAppConfig();
  const t = useT();
  // The active branch (saved choice, else the first branch, else the cached menu's branch).
  const store = useActiveStore();
  const support = supportContact(store);
  const fssai = store?.fssaiLicense?.trim();

  return (
    <View style={{ flex: 1, backgroundColor: colors.canvas }}>
      <Stack.Screen options={{ headerShown: false }} />
      <ScreenHeader title={t('legal.title')} />

      <ScrollView contentContainerStyle={{ padding: 16, paddingBottom: insets.bottom + 24 }}>
        {fssai ? (
          <View
            testID="legal-fssai"
            style={{
              backgroundColor: colors.card,
              borderRadius: 16,
              padding: 16,
              marginBottom: 24,
              borderWidth: 1,
              borderColor: colors.hairline,
            }}
          >
            <View style={{ flexDirection: 'row', alignItems: 'center', marginBottom: 12 }}>
              <ShieldCheck size={24} color={colors.accent} style={{ marginRight: 8 }} />
              <Txt variant="heading" color={colors.ink}>
                {t('legal.fssaiTitle')}
              </Txt>
            </View>
            <Txt variant="body" tone="muted" style={{ marginBottom: 4 }}>
              {t('legal.licenseNo', { n: fssai })}
            </Txt>
            {store?.name ? (
              <Txt variant="caption" tone="muted">
                {store.name}
              </Txt>
            ) : null}
          </View>
        ) : null}

        <Txt variant="heading" color={colors.ink} style={{ marginBottom: 8, marginTop: 8 }}>
          {t('legal.support')}
        </Txt>

        <View style={{ marginBottom: 32 }}>
          <LinkRow testID="legal-call" label={t('legal.call')} icon={<Phone size={20} color={colors.inkMuted} />} url={telUrl(support.phone)} />
          <LinkRow testID="legal-email" label={t('legal.email')} icon={<Mail size={20} color={colors.inkMuted} />} url={`mailto:${support.email}`} />
        </View>

        <Txt variant="heading" color={colors.ink} style={{ marginBottom: 8 }}>
          {t('legal.policies')}
        </Txt>

        <View style={{ marginBottom: 32 }}>
          <LinkRow testID="legal-terms" trailing label={t('legal.tos')} url={config?.termsUrl || BrandConfig.legalUrls.terms} />
          <LinkRow testID="legal-privacy" trailing label={t('legal.privacy')} url={config?.privacyUrl || BrandConfig.legalUrls.privacy} />
          <LinkRow testID="legal-refund" trailing label={t('legal.refund')} url={config?.cancellationPolicyUrl || BrandConfig.legalUrls.refund} />
        </View>
      </ScrollView>
    </View>
  );
}
