import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { Camera, CheckCircle2, ImagePlus, LocateFixed, MapPinned, XCircle } from 'lucide-react-native';
import { uploadCustomerPhoto } from '@/api/endpoints';
import type { ServiceabilityResult } from '@/api/types';
import { useServiceability } from '@/hooks/useServiceability';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { currentGpsFix, formatCoords, type GpsFix } from '@/lib/location';
import { pickPhoto, type PhotoSource } from '@/lib/photos';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, DishImage, Shimmer, Txt } from '@/components/ui';
import { useT } from '@/i18n';
import { tEn, type Tr } from '@/i18n/translate';

/** "Use Current GPS Location" — fills the pin and, where the OS knows them, street / city / PIN. */
export function GpsButton({ onFix }: { onFix: (fix: GpsFix) => void }) {
  const c = useColors();
  const [busy, setBusy] = useState(false);
  const t = useT();
  return (
    <Button
      testID="use-gps"
      label={t('addr.gps')}
      variant="secondary"
      size="md"
      loading={busy}
      loadingLabel={t('addr.finding')}
      icon={<LocateFixed size={16} color={c.accent} />}
      onPress={async () => {
        setBusy(true);
        const res = await currentGpsFix();
        setBusy(false);
        if (res.ok) {
          haptics.success();
          onFix(res.fix);
        } else {
          haptics.warn();
          toast(res.message, 'error');
        }
      }}
    />
  );
}

export function zoneLine(r: ServiceabilityResult, tr: Tr = tEn): string {
  if (!r.serviceable) return r.reason?.trim() || tr('addr.outside');
  const parts = [tr('addr.deliversIn', { n: r.liveDeliveryEtaMins })];
  if (typeof r.distanceKm === 'number') parts.push(`${r.distanceKm.toFixed(1)} km`);
  parts.push(r.deliveryFee > 0 ? tr('loc.deliveryFee', { amount: formatINR(r.deliveryFee) }) : tr('loc.freeDelivery'));
  return parts.join(' · ');
}

/** Pin confirmation card with a live /serviceability verdict for the exact point. */
export function PinCard({
  storeCode,
  lat,
  lng,
  pincode,
  accuracy,
}: {
  storeCode: string | null;
  lat: number;
  lng: number;
  pincode?: string;
  accuracy?: number | null;
}) {
  const c = useColors();
  const t = useT();
  const zone = useServiceability(storeCode, { lat, lng, pincode: pincode ?? null }, !!storeCode);
  const r = zone.data;
  return (
    <View style={[styles.pin, { borderColor: c.hairline, backgroundColor: c.cardSunken }]} testID="pin-card">
      <View style={styles.row}>
        <MapPinned size={18} color={c.accent} />
        <View style={{ flex: 1 }}>
          <Txt variant="bodyStrong">{t('addr.pinDropped')}</Txt>
          <Txt variant="caption" tone="muted" tabular testID="pin-coords">
            {formatCoords(lat, lng)}
            {typeof accuracy === 'number' ? ` · ±${Math.round(accuracy)} m` : ''}
          </Txt>
        </View>
      </View>
      {zone.isLoading ? (
        <Shimmer height={18} radius={radius.sm} />
      ) : r ? (
        <View style={styles.row} testID="pin-zone">
          {r.serviceable ? <CheckCircle2 size={16} color={c.veg} /> : <XCircle size={16} color={c.amber} />}
          <Txt variant="caption" tone={r.serviceable ? 'veg' : 'amber'} tabular style={{ flex: 1 }}>
            {zoneLine(r, t)}
          </Txt>
        </View>
      ) : (
        <Txt variant="caption" tone="subtle">
          {t('addr.zoneAtCheckout')}
        </Txt>
      )}
    </View>
  );
}

/** Gate / entrance photo so riders find the right door. Uploads to /uploads/customer-photo; the address keeps the returned `/uploads/c_…` url as `gatePhotoUrl`. */
export function GatePhoto({ url, onChange }: { url: string | null | undefined; onChange: (url: string | null) => void }) {
  const c = useColors();
  const [busy, setBusy] = useState<PhotoSource | null>(null);
  const t = useT();

  const take = async (source: PhotoSource) => {
    setBusy(source);
    try {
      const picked = await pickPhoto(source);
      if (!picked.ok) {
        if (!picked.cancelled && picked.message) toast(picked.message, 'error');
        return;
      }
      const up = await uploadCustomerPhoto(picked.photo);
      if (!up) {
        toast(t('addr.gateUnsupported'), 'error');
        return;
      }
      haptics.success();
      onChange(up.url);
    } catch {
      haptics.error();
      toast(t('common.photoFailed'), 'error');
    } finally {
      setBusy(null);
    }
  };

  return (
    <View style={{ gap: space.xs }} testID="gate-photo">
      <Txt variant="label" tone="muted">
        {t('addr.gatePhoto')}
      </Txt>
      {url ? (
        <View style={styles.row}>
          <DishImage uri={url} size={72} testID="gate-photo-preview" />
          <Button testID="gate-photo-remove" label={t('common.remove')} variant="ghost" size="md" onPress={() => onChange(null)} />
        </View>
      ) : (
        <View style={styles.row}>
          <Button
            testID="gate-photo-camera"
            label={t('common.takePhoto')}
            variant="secondary"
            size="md"
            style={{ flex: 1 }}
            loading={busy === 'camera'}
            icon={<Camera size={16} color={c.accent} />}
            onPress={() => void take('camera')}
          />
          <Button
            testID="gate-photo-library"
            label={t('common.gallery')}
            variant="secondary"
            size="md"
            style={{ flex: 1 }}
            loading={busy === 'library'}
            icon={<ImagePlus size={16} color={c.accent} />}
            onPress={() => void take('library')}
          />
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm },
  pin: { borderWidth: 1, borderRadius: radius.md, padding: space.sm, gap: space.xs },
});
