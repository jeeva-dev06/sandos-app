import { useState } from 'react';
import { View } from 'react-native';
import { space } from '@/theme/tokens';
import { Button, Chip, Sheet, Txt } from '@/components/ui';
import { useT, type StringKey } from '@/i18n';

export const CANCEL_REASONS = ['Ordered by mistake', 'Changed my mind', 'Wrong address', 'Taking too long'] as const;

/** Shown in the customer's language; the English reason is what the server stores. */
const REASON_KEY: Record<(typeof CANCEL_REASONS)[number], StringKey> = {
  'Ordered by mistake': 'cancel.r.mistake',
  'Changed my mind': 'cancel.r.mind',
  'Wrong address': 'cancel.r.address',
  'Taking too long': 'cancel.r.slow',
};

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
  const t = useT();
  const [reason, setReason] = useState<string>(CANCEL_REASONS[0]);
  return (
    <Sheet
      visible={visible}
      onClose={onClose}
      title={t('cancel.title')}
      subtitle={t('cancel.sub')}
      testID="cancel-sheet"
      footer={
        <View style={{ flexDirection: 'row', gap: space.sm }}>
          <Button label={t('cancel.keep')} variant="ghost" onPress={onClose} style={{ flex: 1 }} />
          <Button
            testID="confirm-cancel"
            label={t('cancel.yes')}
            variant="danger"
            loading={busy}
            loadingLabel={t('cancel.busy')}
            onPress={() => onConfirm(reason)}
            style={{ flex: 1 }}
          />
        </View>
      }
    >
      <Txt variant="caption" tone="muted">
        {t('cancel.why')}
      </Txt>
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
        {CANCEL_REASONS.map((r) => (
          <Chip key={r} label={t(REASON_KEY[r])} selected={reason === r} onPress={() => setReason(r)} />
        ))}
      </View>
    </Sheet>
  );
}
