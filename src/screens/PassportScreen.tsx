import { ScrollView, StyleSheet, Switch, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { ApiError } from '@/api/client';
import { DIETARY_TAGS, type SpiceLevel } from '@/api/types';
import { isValidGstin } from '@/domain/passport';
import { useIsAuthed, useUpdateMe } from '@/hooks/useAccount';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { passportPatch, usePassport } from '@/store/passport';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, Chip, ScreenHeader, TextField, Txt } from '@/components/ui';

const SPICE: { value: SpiceLevel | null; label: string }[] = [
  { value: null, label: 'Ask each time' },
  { value: 'MILD', label: 'Mild' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'SPICY', label: 'Spicy' },
];

/** Dietary & GST Passport: saved on the phone, mirrored to the account on Save. */
export function PassportScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const p = usePassport();
  const update = useUpdateMe();
  const gstinBad = p.gstin.length > 0 && !isValidGstin(p.gstin);

  const save = () => {
    if (gstinBad) {
      haptics.warn();
      toast('Check the GSTIN — it should be 15 characters', 'error');
      return;
    }
    if (!authed) {
      haptics.success();
      toast('Saved on this phone', 'success');
      router.back();
      return;
    }
    update.mutate(passportPatch(p), {
      onSuccess: () => {
        haptics.success();
        toast('Passport saved', 'success');
        router.back();
      },
      onError: (e) => toast(e instanceof ApiError ? e.detail : 'Saved on this phone — sync failed', 'error'),
    });
  };

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="passport-screen">
      <ScreenHeader title="Dietary & GST Passport" subtitle="Used for filters, defaults and invoices" />
      <ScrollView contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: insets.bottom + 120 }} keyboardShouldPersistTaps="handled">
        <Card style={{ gap: space.sm }}>
          <Txt variant="subheading">Dietary preferences</Txt>
          <Txt variant="caption" tone="muted">
            We pre-select these filters and warn you about allergens in a dish.
          </Txt>
          <View style={styles.chips}>
            {DIETARY_TAGS.map((tag) => (
              <Chip key={tag} testID={`passport-diet-${tag}`} label={t(`diet.${tag}`)} selected={p.dietaryPrefs.includes(tag)} onPress={() => p.toggleTag(tag)} />
            ))}
          </View>
        </Card>
        <Card style={{ gap: space.sm }}>
          <Txt variant="subheading">Default spice level</Txt>
          <View style={styles.chips}>
            {SPICE.map((s) => (
              <Chip
                key={s.label}
                testID={`passport-spice-${s.value ?? 'ASK'}`}
                label={s.label}
                selected={p.defaultSpiceLevel === s.value}
                onPress={() => p.set({ defaultSpiceLevel: s.value })}
              />
            ))}
          </View>
        </Card>
        <Card style={{ gap: space.sm }}>
          <Txt variant="subheading">Corporate GST</Txt>
          <TextField
            testID="passport-company"
            label="Company name"
            value={p.companyName}
            onChangeText={(v) => p.set({ companyName: v.slice(0, 120) })}
          />
          <TextField
            testID="passport-gstin"
            label="GSTIN"
            autoCapitalize="characters"
            value={p.gstin}
            onChangeText={(v) => p.set({ gstin: v.toUpperCase().replace(/[^0-9A-Z]/g, '').slice(0, 15) })}
            maxLength={15}
            error={gstinBad ? 'Enter a valid 15-character GSTIN' : undefined}
          />
        </Card>
        <View style={[styles.toggle, { backgroundColor: c.card, borderColor: c.hairline }]}>
          <View style={{ flex: 1 }}>
            <Txt variant="bodyStrong">Flash Drop alerts</Txt>
            <Txt variant="caption" tone="muted">
              A push when the kitchen drops a limited deal
            </Txt>
          </View>
          <Switch
            testID="passport-flash"
            value={p.flashDropsOptIn}
            onValueChange={(v) => {
              haptics.select();
              p.set({ flashDropsOptIn: v });
            }}
            trackColor={{ true: c.accent, false: c.hairline }}
            thumbColor={c.card}
          />
        </View>
      </ScrollView>
      <View style={[styles.footer, { backgroundColor: c.card, borderTopColor: c.hairline, paddingBottom: insets.bottom + space.sm }]}>
        <Button testID="passport-save" label="Save passport" loading={update.isPending} onPress={save} />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
  toggle: { flexDirection: 'row', alignItems: 'center', gap: space.sm, padding: space.md, borderRadius: radius.lg, borderWidth: 1, minHeight: 64 },
  footer: { paddingHorizontal: space.md, paddingTop: space.sm, borderTopWidth: 1 },
});
