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
        toast('Account deleted successfully.', 'success');
        router.dismissAll();
        router.replace('/');
      });
    },
    onError: (e) => {
      if (e instanceof ApiError && e.status === 409) {
        // Active order blocking deletion. Do not log out!
        setActiveOrderError({
          message: e.detail || 'You have an active order. Please wait for it to complete or cancel it before deleting your account.',
          orderId: undefined // The API could theoretically return the active order ID in a structured detail
        });
      } else {
        toast(e instanceof ApiError ? e.detail : 'Could not delete account. Please try again.', 'error');
      }
    }
  });

  return (
    <View style={{ flex: 1, backgroundColor: colors.canvas }}>
      <Stack.Screen options={{ headerShown: false }} />
      <ScreenHeader title="Delete Account" />

      <ScrollView contentContainerStyle={{ padding: 24, paddingBottom: insets.bottom + 24 }}>
        <View style={{ alignItems: 'center', marginBottom: 24 }}>
          <View style={{ width: 64, height: 64, borderRadius: 32, backgroundColor: colors.danger + '20', alignItems: 'center', justifyContent: 'center', marginBottom: 16 }}>
            <TriangleAlert size={32} color={colors.danger} />
          </View>
          <Txt variant="heading" color={colors.ink} style={{ textAlign: 'center' }}>
            This action is permanent
          </Txt>
        </View>

        <View style={{ marginBottom: 24 }}>
          <Txt variant="body" color={colors.ink} style={{ marginBottom: 16 }}>
            If you delete your account, you will permanently lose:
          </Txt>
          <View style={{ paddingLeft: 16, marginBottom: 16 }}>
            <Txt variant="body" tone="muted">• Your profile and saved addresses</Txt>
            <Txt variant="body" tone="muted">• Loyalty points and wallet balance</Txt>
            <Txt variant="body" tone="muted">• Saved creations and favorites</Txt>
            <Txt variant="body" tone="muted">• Active passes and subscriptions</Txt>
          </View>

          <Txt variant="body" tone="muted" style={{ marginBottom: 16 }}>
            Note: For compliance with Indian tax laws, anonymized GST tax invoice records of your past orders will be legally retained.
          </Txt>
        </View>

        {activeOrderError ? (
          <View style={{ backgroundColor: colors.danger + '10', padding: 16, borderRadius: 12, marginBottom: 24, borderWidth: 1, borderColor: colors.danger + '30' }}>
            <Txt variant="body" color={colors.danger} style={{ marginBottom: 8, fontWeight: '500' }}>
              {activeOrderError.message}
            </Txt>
            <Button
              label="View Active Orders"
              onPress={() => router.push('/orders')}
              variant="secondary"
              size="sm"
              style={{ alignSelf: 'flex-start' }}
            />
          </View>
        ) : (
          <View style={{ marginBottom: 32 }}>
            <Txt variant="body" color={colors.ink} style={{ marginBottom: 8, fontWeight: '500' }}>
              Type "DELETE" to confirm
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
          label="Permanently Delete Account"
          onPress={() => delMutation.mutate()}
          loading={delMutation.isPending}
          disabled={confirmText !== 'DELETE' || !!activeOrderError}
          style={{ backgroundColor: colors.danger, width: '100%' }}
          size="lg"
        />
        <Button
          label="Cancel"
          onPress={() => router.back()}
          variant="ghost"
          style={{ marginTop: 8, width: '100%' }}
          size="lg"
        />
      </ScrollView>
    </View>
  );
}
