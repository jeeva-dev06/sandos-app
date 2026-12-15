import { useState } from 'react';
import { ScrollView, StyleSheet, Switch, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { MapPin, Pencil, Plus, Trash2 } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { useQueryClient } from '@tanstack/react-query';
import { PHONE_REGEX, type Address, type AddressInput, type AddressLabel, type ServiceabilityResult } from '@/api/types';
import { useActiveStoreCode } from '@/hooks/useCatalog';
import { ensureServiceable, isUnserviceable, useSwitchToPickup } from '@/hooks/useServiceability';
import { ServiceabilityNotice } from '@/components/kitchen/ServiceabilityNotice';
import { useAddresses, useDeleteAddress, useIsAuthed, useSaveAddress } from '@/hooks/useAccount';
import { haptics } from '@/lib/haptics';
import { formatPhone } from '@/lib/format';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { addressIcon } from '@/components/menu/LocationSheet';
import { GatePhoto, GpsButton, PinCard } from '@/components/address/AddressTools';
import { AddressPicker } from '@/components/maps/AddressPicker';
import { storeAnchorPoint } from '@/domain/maps';
import { useMenu } from '@/hooks/useCatalog';
import { useT } from '@/i18n';
import { Map as MapIcon } from 'lucide-react-native';
import { SignInPrompt } from '@/components/SignInPrompt';
import { Button, Card, EmptyState, ListSkeleton, ScreenHeader, Segmented, Sheet, Tag, Tap, TextField, Txt } from '@/components/ui';
import { tEn, type Tr } from '@/i18n/translate';

const EMPTY: AddressInput = {
  label: 'Home',
  recipientName: '',
  recipientPhone: '',
  addressLine1: '',
  addressLine2: '',
  landmark: '',
  city: '',
  pincode: '',
  isDefault: false,
};

export function validateAddress(a: AddressInput, tr: Tr = tEn): Partial<Record<keyof AddressInput, string>> {
  const e: Partial<Record<keyof AddressInput, string>> = {};
  if (!a.recipientName.trim()) e.recipientName = tr('addr.err.name');
  if (!PHONE_REGEX.test(a.recipientPhone)) e.recipientPhone = tr('addr.err.phone');
  if (a.addressLine1.trim().length < 4) e.addressLine1 = tr('addr.err.line1');
  if (!a.city.trim()) e.city = tr('addr.err.city');
  if (!/^[1-9]\d{5}$/.test(a.pincode)) e.pincode = tr('addr.err.pin');
  return e;
}

export function AddressesScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const q = useAddresses();
  const save = useSaveAddress();
  const remove = useDeleteAddress();
  const setAddressId = usePrefs((s) => s.setAddressId);
  const [editing, setEditing] = useState<{ id?: number; form: AddressInput } | null>(null);
  const [errors, setErrors] = useState<ReturnType<typeof validateAddress>>({});
  const [confirmDelete, setConfirmDelete] = useState<Address | null>(null);
  const qc = useQueryClient();
  const storeCode = useActiveStoreCode();
  const switchToPickup = useSwitchToPickup();
  const [zoneIssue, setZoneIssue] = useState<{ addressId: number; result: ServiceabilityResult } | null>(null);
  const [accuracy, setAccuracy] = useState<number | null>(null);
  const [pickerOpen, setPickerOpen] = useState(false);
  const menu = useMenu();
  const t = useT();
  /** Home / Work / Other read in the customer's language; anything the user typed stays as saved. */
  const labelText = (l: string) => (l === 'Home' || l === 'Work' || l === 'Other' ? t(`addr.label.${l}`) : l);

  const open = (a?: Address) => {
    setErrors({});
    setAccuracy(null);
    setEditing(
      a
        ? { id: a.id, form: { ...EMPTY, ...a, addressLine2: a.addressLine2 ?? '', landmark: a.landmark ?? '' } }
        : {
            form: {
              ...EMPTY,
              recipientName: customer?.name ?? '',
              recipientPhone: customer?.phone ?? '',
              isDefault: (q.data?.length ?? 0) === 0,
            },
          },
    );
  };

  const set = <K extends keyof AddressInput>(k: K, v: AddressInput[K]) =>
    setEditing((e) => (e ? { ...e, form: { ...e.form, [k]: v } } : e));

  const submit = () => {
    if (!editing) return;
    const errs = validateAddress(editing.form, t);
    setErrors(errs);
    if (Object.keys(errs).length) {
      haptics.error();
      return;
    }
    const f = editing.form;
    const input: AddressInput = {
      label: f.label,
      recipientName: f.recipientName.trim(),
      recipientPhone: f.recipientPhone,
      addressLine1: f.addressLine1.trim(),
      addressLine2: f.addressLine2?.trim() || null,
      landmark: f.landmark?.trim() || null,
      city: f.city.trim(),
      pincode: f.pincode,
      isDefault: f.isDefault,
      ...(f.lat != null && f.lng != null ? { lat: f.lat, lng: f.lng } : {}),
      // v4.0 field — only sent once a gate photo exists, so v3.x bodies stay unchanged.
      ...(f.gatePhotoUrl !== undefined && (f.gatePhotoUrl || editing.id) ? { gatePhotoUrl: f.gatePhotoUrl ?? null } : {}),
    };
    save.mutate(
      { id: editing.id, input },
      {
        onSuccess: async (saved) => {
          if (saved.isDefault) setAddressId(saved.id);
          setEditing(null);
          const zone = storeCode ? await ensureServiceable(qc, storeCode, saved) : null;
          if (isUnserviceable(zone)) {
            haptics.warn();
            setZoneIssue({ addressId: saved.id, result: zone });
            toast(t('addr.savedOutside'));
          } else {
            haptics.success();
            setZoneIssue((z) => (z?.addressId === saved.id ? null : z));
            toast(t('addr.saved'), 'success');
          }
        },
        onError: (e) => toast(e instanceof ApiError ? e.detail : t('addr.saveFailed'), 'error'),
      },
    );
  };

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="addresses-screen">
      <ScreenHeader title={t('profile.addresses')} />
      {!authed ? (
        <SignInPrompt icon={<MapPin size={28} color={c.accent} />} title={t('addr.signIn')} body={t('addr.signInBody')} reason="addresses" />
      ) : q.isLoading ? (
        <ListSkeleton rows={3} height={96} />
      ) : (
        <ScrollView contentContainerStyle={{ padding: space.md, gap: space.sm, paddingBottom: insets.bottom + 120 }}>
          {(q.data ?? []).length === 0 ? (
            <EmptyState icon={<MapPin size={28} color={c.accent} />} title={t('addr.empty')} body={t('addr.emptyBody')} />
          ) : null}
          {(q.data ?? []).map((a) => (
            <Card key={a.id} testID={`address-${a.id}`} style={{ gap: space.xs }}>
              <View style={styles.head}>
                {addressIcon(a.label, c.accent)}
                <Txt variant="subheading" style={{ flex: 1 }}>
                  {labelText(a.label)}
                </Txt>
                {a.isDefault ? <Tag label={t('addr.default')} tone="veg" /> : null}
              </View>
              <Txt variant="body">
                {[a.addressLine1, a.addressLine2, a.landmark].filter(Boolean).join(', ')}
              </Txt>
              <Txt variant="caption" tone="muted" tabular>
                {a.city} {a.pincode} · {a.recipientName}, {formatPhone(a.recipientPhone)}
              </Txt>
              {zoneIssue?.addressId === a.id ? (
                <ServiceabilityNotice
                  result={zoneIssue.result}
                  pincode={a.pincode}
                  onSwitchToPickup={() => {
                    setZoneIssue(null);
                    switchToPickup();
                  }}
                />
              ) : null}
              <View style={styles.actions}>
                <Tap testID={`edit-address-${a.id}`} onPress={() => open(a)} style={styles.action}>
                  <Pencil size={16} color={c.accent} />
                  <Txt variant="label" tone="accent" style={{ fontSize: 13 }}>
                    {t('common.edit')}
                  </Txt>
                </Tap>
                {!a.isDefault ? (
                  <Tap
                    onPress={() =>
                      save.mutate(
                        { id: a.id, input: { isDefault: true } },
                        { onSuccess: () => { setAddressId(a.id); toast(t('addr.nowDefault', { label: labelText(a.label) })); } },
                      )
                    }
                    style={styles.action}
                  >
                    <Txt variant="label" style={{ fontSize: 13 }}>
                      {t('addr.makeDefault')}
                    </Txt>
                  </Tap>
                ) : null}
                <Tap testID={`delete-address-${a.id}`} onPress={() => setConfirmDelete(a)} style={styles.action}>
                  <Trash2 size={16} color={c.danger} />
                  <Txt variant="label" tone="danger" style={{ fontSize: 13 }}>
                    {t('common.delete')}
                  </Txt>
                </Tap>
              </View>
            </Card>
          ))}
        </ScrollView>
      )}
      {authed ? (
        <View style={[styles.footer, { paddingBottom: insets.bottom + space.sm, backgroundColor: c.card, borderTopColor: c.hairline }]}>
          <Button testID="add-address" label={t('addr.addNew')} icon={<Plus size={18} color={c.onAccent} />} onPress={() => open()} />
        </View>
      ) : null}

      <Sheet
        visible={!!editing}
        onClose={() => setEditing(null)}
        title={editing?.id ? t('addr.editTitle') : t('addr.newTitle')}
        testID="address-form"
        footer={<Button testID="save-address" label={t('addr.save')} loading={save.isPending} loadingLabel={t('common.saving')} onPress={submit} />}
      >
        {editing ? (
          <>
            <Segmented<AddressLabel>
              value={editing.form.label}
              onChange={(v) => set('label', v)}
              options={[
                { value: 'Home', label: t('addr.label.Home') },
                { value: 'Work', label: t('addr.label.Work') },
                { value: 'Other', label: t('addr.label.Other') },
              ]}
            />
            <GpsButton
              onFix={(fix) => {
                setAccuracy(fix.accuracy);
                setEditing((e) =>
                  e
                    ? {
                        ...e,
                        form: {
                          ...e.form,
                          lat: fix.lat,
                          lng: fix.lng,
                          addressLine1: e.form.addressLine1.trim() ? e.form.addressLine1 : fix.line1,
                          city: fix.city || e.form.city,
                          pincode: fix.pincode || e.form.pincode,
                        },
                      }
                    : e,
                );
              }}
            />
            <Button
              testID="pick-on-map"
              label={t('picker.open')}
              variant="secondary"
              size="md"
              icon={<MapIcon size={16} color={c.accent} />}
              onPress={() => setPickerOpen(true)}
            />
            <AddressPicker
              visible={pickerOpen}
              start={
                editing.form.lat != null && editing.form.lng != null
                  ? { lat: editing.form.lat, lng: editing.form.lng }
                  : storeAnchorPoint(menu.store)
              }
              onClose={() => setPickerOpen(false)}
              onPick={(p) => {
                setPickerOpen(false);
                setAccuracy(null);
                setEditing((e) =>
                  e
                    ? {
                        ...e,
                        form: {
                          ...e.form,
                          lat: p.lat,
                          lng: p.lng,
                          addressLine1: p.line1 || e.form.addressLine1,
                          addressLine2: p.line2 ?? e.form.addressLine2,
                          city: p.city || e.form.city,
                          pincode: p.pincode || e.form.pincode,
                        },
                      }
                    : e,
                );
              }}
            />
            {editing.form.lat != null && editing.form.lng != null ? (
              <PinCard storeCode={storeCode} lat={editing.form.lat} lng={editing.form.lng} pincode={editing.form.pincode} accuracy={accuracy} />
            ) : null}
            <TextField label={t('extras.recipientName')} value={editing.form.recipientName} onChangeText={(t) => set('recipientName', t)} error={errors.recipientName} />
            <TextField
              label={t('addr.recipientPhone')}
              value={editing.form.recipientPhone}
              onChangeText={(t) => set('recipientPhone', t.replace(/\D/g, '').slice(0, 10))}
              keyboardType="number-pad"
              error={errors.recipientPhone}
              prefix={<Txt variant="bodyStrong" tone="muted">+91</Txt>}
            />
            <TextField label={t('addr.line1')} value={editing.form.addressLine1} onChangeText={(t) => set('addressLine1', t)} error={errors.addressLine1} />
            <TextField label={t('addr.line2')} value={editing.form.addressLine2 ?? ''} onChangeText={(t) => set('addressLine2', t)} />
            <TextField label={t('addr.landmark')} value={editing.form.landmark ?? ''} onChangeText={(t) => set('landmark', t)} />
            <View style={{ flexDirection: 'row', gap: space.sm }}>
              <View style={{ flex: 1 }}>
                <TextField label={t('addr.city')} value={editing.form.city} onChangeText={(t) => set('city', t)} error={errors.city} />
              </View>
              <View style={{ flex: 1 }}>
                <TextField
                  label={t('addr.pin')}
                  value={editing.form.pincode}
                  onChangeText={(t) => set('pincode', t.replace(/\D/g, '').slice(0, 6))}
                  keyboardType="number-pad"
                  error={errors.pincode}
                />
              </View>
            </View>
            <GatePhoto url={editing.form.gatePhotoUrl} onChange={(u) => set('gatePhotoUrl', u)} />
            <View style={[styles.defaultRow, { borderColor: c.hairline, backgroundColor: c.card }]}>
              <Txt variant="bodyStrong" style={{ flex: 1 }}>
                {t('addr.setDefault')}
              </Txt>
              <Switch value={editing.form.isDefault} onValueChange={(v) => set('isDefault', v)} trackColor={{ true: c.accent, false: c.hairline }} thumbColor={c.card} />
            </View>
          </>
        ) : null}
      </Sheet>

      <Sheet
        visible={!!confirmDelete}
        onClose={() => setConfirmDelete(null)}
        title={t('addr.deleteTitle')}
        subtitle={confirmDelete ? `${labelText(confirmDelete.label)} · ${confirmDelete.addressLine1}` : undefined}
        footer={
          <View style={{ flexDirection: 'row', gap: space.sm }}>
            <Button label={t('common.keep')} variant="ghost" style={{ flex: 1 }} onPress={() => setConfirmDelete(null)} />
            <Button
              testID="confirm-delete-address"
              label={t('common.delete')}
              variant="danger"
              style={{ flex: 1 }}
              loading={remove.isPending}
              onPress={() =>
                confirmDelete &&
                remove.mutate(confirmDelete.id, {
                  onSuccess: () => {
                    setConfirmDelete(null);
                    toast(t('addr.deleted'));
                  },
                  onError: (e) => toast(e instanceof ApiError ? e.detail : t('addr.deleteFailed'), 'error'),
                })
              }
            />
          </View>
        }
      >
        <Txt variant="body" tone="muted">
          {t('addr.deleteBody')}
        </Txt>
      </Sheet>
    </View>
  );
}

const styles = StyleSheet.create({
  head: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  actions: { flexDirection: 'row', gap: space.xs, marginTop: 4 },
  action: { flexDirection: 'row', alignItems: 'center', gap: 4, minHeight: 44, paddingRight: space.sm },
  footer: { paddingHorizontal: space.md, paddingTop: space.sm, borderTopWidth: 1 },
  defaultRow: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, borderRadius: radius.md, paddingHorizontal: space.md, minHeight: 56 },
});
