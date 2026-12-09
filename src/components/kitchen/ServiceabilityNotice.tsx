import { StyleSheet, View } from 'react-native';
import { MapPinOff, Store } from 'lucide-react-native';
import type { ServiceabilityResult } from '@/api/types';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Txt } from '@/components/ui';

export function unserviceableReason(result: Pick<ServiceabilityResult, 'reason' | 'pincode'>): string {
  const reason = (result.reason ?? '').trim();
  return reason || `We don’t deliver to ${result.pincode} from this kitchen yet.`;
}

/**
 * Never a dead end: when an address is outside the delivery zone, explain why
 * and offer a 1-tap switch to Self-Pickup from the same kitchen.
 */
export function ServiceabilityNotice({
  result,
  onSwitchToPickup,
  testID = 'unserviceable-notice',
}: {
  result: ServiceabilityResult;
  onSwitchToPickup: () => void;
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
            {unserviceableReason(result)}
          </Txt>
        </View>
      </View>
      {result.pickupAvailable ? (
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
