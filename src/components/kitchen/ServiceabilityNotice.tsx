import { StyleSheet, View } from 'react-native';
import { MapPinOff, Store } from 'lucide-react-native';
import type { ServiceabilityResult } from '@/api/types';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Txt } from '@/components/ui';

export function unserviceableReason(result: Pick<ServiceabilityResult, 'reason' | 'distanceKm'>, pincode?: string | null): string {
  const reason = (result.reason ?? '').trim();
  if (reason) return reason;
  if (typeof result.distanceKm === 'number') return `You’re ${result.distanceKm.toFixed(1)} km away — beyond this kitchen’s delivery radius.`;
  return pincode ? `We don’t deliver to ${pincode} from this kitchen yet.` : 'We don’t deliver here from this kitchen yet.';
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
  return (
    <View testID={testID} style={[styles.box, { backgroundColor: c.amberTint, borderColor: c.hairline }]}>
      <View style={styles.row}>
        <MapPinOff size={18} color={c.amber} />
        <View style={{ flex: 1, gap: 2 }}>
          <Txt variant="bodyStrong">Outside our delivery zone</Txt>
          <Txt variant="caption" tone="muted">
            {unserviceableReason(result, pincode)}
          </Txt>
        </View>
      </View>
      {pickupAvailable ? (
        <Button
          testID="switch-to-pickup"
          label="Switch to Express Self-Pickup"
          variant="secondary"
          size="sm"
          icon={<Store size={16} color={c.accent} />}
          onPress={onSwitchToPickup}
        />
      ) : (
        <Txt variant="caption" tone="amber">
          Pickup is paused at this kitchen right now — try another branch.
        </Txt>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderRadius: radius.lg, borderWidth: 1, padding: space.md, gap: space.sm },
  row: { flexDirection: 'row', gap: space.sm, alignItems: 'flex-start' },
});
