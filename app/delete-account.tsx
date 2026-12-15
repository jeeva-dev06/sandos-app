import { useState } from 'react';
import { View, ScrollView, TextInput } from 'react-native';
import { Stack, router } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { TriangleAlert } from 'lucide-react-native';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { deleteAccount } from '@/api/endpoints';
import { ApiError } from '@/api/client';
import { useSession } from '@/store/session';
import { useTheme } from '@/theme/ThemeProvider';
import { ScreenHeader, Txt, Button } from '@/components/ui';
import { useToast, toast } from '@/store/toast';
import { useT } from '@/i18n';

export default function DeleteAccountScreen() {
  const { colors } = useTheme();
  const insets = useSafeAreaInsets();
  const t = useT();
  const qc = useQueryClient();
  const signOut = useSession((s) => s.signOut);
  const [confirmText, setConfirmText] = useState('');
  const [activeOrderError, setActiveOrderError] = useState<{ message: string; orderId?: number } | null>(null);

  const delMutation = useMutation({
    mutationFn: () => deleteAccount(confirmText),
    onSuccess: () => {
      qc.clear();
      void signOut().then(() => {
        toast(t('deleteAccount.success'), 'success');
        router.dismissAll();
        router.replace('/');
      });
    },
    onError: (e) => {
      if (e instanceof ApiError && e.status === 409) {
        // Active order blocking deletion. Do not log out!
        setActiveOrderError({
          message: e.detail || t('deleteAccount.activeOrder'),
          orderId: undefined // The API could theoretically return the active order ID in a structured detail
        });
      } else {
        toast(e instanceof ApiError ? e.detail : t('deleteAccount.error'), 'error');
      }
    }
  });

  return (
    <View style={{ flex: 1, backgroundColor: colors.canvas }}>
      <Stack.Screen options={{ headerShown: false }} />
      <ScreenHeader title={t('deleteAccount.title')} />

      <ScrollView contentContainerStyle={{ padding: 24, paddingBottom: insets.bottom + 24 }}>
        <View style={{ alignItems: 'center', marginBottom: 24 }}>
          <View style={{ width: 64, height: 64, borderRadius: 32, backgroundColor: colors.danger + '20', alignItems: 'center', justifyContent: 'center', marginBottom: 16 }}>
            <TriangleAlert size={32} color={colors.danger} />
          </View>
          <Txt variant="heading" color={colors.ink} style={{ textAlign: 'center' }}>
            {t('deleteAccount.warningTitle')}
          </Txt>
        </View>

        <View style={{ marginBottom: 24 }}>
          <Txt variant="body" color={colors.ink} style={{ marginBottom: 16 }}>
            {t('deleteAccount.willLose')}
          </Txt>
          <View style={{ paddingLeft: 16, marginBottom: 16 }}>
            <Txt variant="body" tone="muted">• {t('deleteAccount.loseItem1')}</Txt>
            <Txt variant="body" tone="muted">• {t('deleteAccount.loseItem2')}</Txt>
            <Txt variant="body" tone="muted">• {t('deleteAccount.loseItem3')}</Txt>
            <Txt variant="body" tone="muted">• {t('deleteAccount.loseItem4')}</Txt>
          </View>

          <Txt variant="body" tone="muted" style={{ marginBottom: 16 }}>
            {t('deleteAccount.retained')}
          </Txt>
        </View>

        {activeOrderError ? (
          <View style={{ backgroundColor: colors.danger + '10', padding: 16, borderRadius: 12, marginBottom: 24, borderWidth: 1, borderColor: colors.danger + '30' }}>
            <Txt variant="body" color={colors.danger} style={{ marginBottom: 8, fontWeight: '500' }}>
              {activeOrderError.message}
            </Txt>
            <Button
              label={t('deleteAccount.viewActiveOrders')}
              onPress={() => router.push('/orders')}
              variant="secondary"
              size="sm"
              style={{ alignSelf: 'flex-start' }}
            />
          </View>
        ) : (
          <View style={{ marginBottom: 32 }}>
            <Txt variant="body" color={colors.ink} style={{ marginBottom: 8, fontWeight: '500' }}>
              {t('deleteAccount.typeConfirm')}
            </Txt>
            <TextInput
              value={confirmText}
              onChangeText={setConfirmText}
              placeholder="DELETE"
              placeholderTextColor={colors.inkMuted}
              autoCapitalize="characters"
              style={{
                backgroundColor: colors.card,
                borderWidth: 1,
                borderColor: colors.hairline,
                borderRadius: 12,
                padding: 16,
                fontSize: 16,
                fontFamily: 'PlusJakartaSans_500Medium',
                color: colors.ink,
              }}
            />
          </View>
        )}

        <Button
          label={t('deleteAccount.action')}
          onPress={() => delMutation.mutate()}
          loading={delMutation.isPending}
          disabled={confirmText !== 'DELETE' || !!activeOrderError}
          style={{ backgroundColor: colors.danger, width: '100%' }}
          size="lg"
        />
        <Button
          label={t('common.cancel')}
          onPress={() => router.back()}
          variant="ghost"
          style={{ marginTop: 8, width: '100%' }}
          size="lg"
        />
      </ScrollView>
    </View>
  );
}
