import { StyleSheet, View } from 'react-native';
import { MapPinOff, Store } from 'lucide-react-native';
import type { ServiceabilityResult } from '@/api/types';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Txt } from '@/components/ui';
import { tEn, type Tr } from '@/i18n/translate';
import { useT } from '@/i18n';

export function unserviceableReason(result: Pick<ServiceabilityResult, 'reason' | 'distanceKm'>, pincode?: string | null, tr: Tr = tEn): string {
  const reason = (result.reason ?? '').trim();
  if (reason) return reason;
  if (typeof result.distanceKm === 'number') return tr('zone.tooFar', { km: result.distanceKm.toFixed(1) });
  return pincode ? tr('zone.noPincode', { pincode }) : tr('zone.noHere');
}

/**
 * Never a dead end: when an address is outside the delivery zone, explain why
 * and offer a 1-tap switch to Self-Pickup from the same kitchen.
 */
export function ServiceabilityNotice({
  result,
  onSwitchToPickup,
  pincode,
  pickupAvailable = true,
  testID = 'unserviceable-notice',
}: {
  result: ServiceabilityResult;
  onSwitchToPickup: () => void;
  pincode?: string | null;
  /** Whether this branch takes Self-Pickup orders right now (store.pickupEnabled && accepting). */
  pickupAvailable?: boolean;
  testID?: string;
}) {
  const c = useColors();
  const t = useT();
  return (
    <View testID={testID} style={[styles.box, { backgroundColor: c.amberTint, borderColor: c.hairline }]}>
      <View style={styles.row}>
        <MapPinOff size={18} color={c.amber} />
        <View style={{ flex: 1, gap: 2 }}>
          <Txt variant="bodyStrong">{t('zone.outside')}</Txt>
          <Txt variant="caption" tone="muted">
            {unserviceableReason(result, pincode, t)}
          </Txt>
        </View>
      </View>
      {pickupAvailable ? (
        <Button
          testID="switch-to-pickup"
          label={t('zone.switchPickup')}
          variant="secondary"
          size="sm"
          icon={<Store size={16} color={c.accent} />}
          onPress={onSwitchToPickup}
        />
      ) : (
        <Txt variant="caption" tone="amber">
          {t('zone.pickupPaused')}
        </Txt>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderRadius: radius.lg, borderWidth: 1, padding: space.md, gap: space.sm },
  row: { flexDirection: 'row', gap: space.sm, alignItems: 'flex-start' },
});
