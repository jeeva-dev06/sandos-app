import { useState } from 'react';
import { View } from 'react-native';
import { space } from '@/theme/tokens';
import { Button, Chip, Sheet, Txt } from '@/components/ui';

export const CANCEL_REASONS = ['Ordered by mistake', 'Changed my mind', 'Wrong address', 'Taking too long'] as const;

export function CancelSheet({
  visible,
  onClose,
  onConfirm,
  busy,
}: {
  visible: boolean;
  onClose: () => void;
  onConfirm: (reason: string) => void;
  busy?: boolean;
}) {
  const [reason, setReason] = useState<string>(CANCEL_REASONS[0]);
  return (
    <Sheet
      visible={visible}
      onClose={onClose}
      title="Cancel this order?"
      subtitle="You can cancel free of charge until the kitchen starts preparing."
      testID="cancel-sheet"
      footer={
        <View style={{ flexDirection: 'row', gap: space.sm }}>
          <Button label="Keep order" variant="ghost" onPress={onClose} style={{ flex: 1 }} />
          <Button
            testID="confirm-cancel"
            label="Yes, cancel"
            variant="danger"
            loading={busy}
            loadingLabel="Cancelling…"
            onPress={() => onConfirm(reason)}
            style={{ flex: 1 }}
          />
        </View>
      }
    >
      <Txt variant="caption" tone="muted">
        Tell us why (optional)
      </Txt>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
        {CANCEL_REASONS.map((r) => (
          <Chip key={r} label={r} selected={reason === r} onPress={() => setReason(r)} />
        ))}
      </View>
    </Sheet>
  );
}
