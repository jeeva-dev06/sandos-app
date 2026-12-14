import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { HandCoins } from 'lucide-react-native';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import type { CustomerOrder } from '@/api/types';
import { ApiError } from '@/api/client';
import { TIP_MAX, TIP_MIN, TIP_PRESETS, isValidTip, tipRider } from '@/api/v33';
import { Button, Card, Chip, TextField, Txt } from '@/components/ui';
import { useWalletBalance } from '@/hooks/useFlagship';
import { useT } from '@/i18n';
import { formatINR } from '@/lib/format';
import { haptics } from '@/lib/haptics';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';

/** A delivered DELIVERY order with a Sandos rider can be tipped once, from the wallet (whole rupees ₹10–₹500). */
export const canTipRider = (order: Pick<CustomerOrder, 'fulfillmentType' | 'status' | 'deliveryPartnerName'>): boolean =>
  order.fulfillmentType === 'DELIVERY' && order.status === 'COMPLETED' && !!order.deliveryPartnerName?.trim();

export function RiderTipCard({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const qc = useQueryClient();
  const balance = useWalletBalance();
  const [amount, setAmount] = useState<number>(TIP_PRESETS[1]);
  const [custom, setCustom] = useState('');
  const [done, setDone] = useState<number | null>(null);

  const send = useMutation({
    mutationFn: (rupees: number) => tipRider(order.id, rupees),
    onSuccess: (r) => {
      haptics.success();
      setDone(r.amount);
      void qc.invalidateQueries({ queryKey: ['wallet'] });
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError ? e.detail : t('tip.insufficient', { amount: formatINR(balance ?? 0) }), 'error');
    },
  });

  if (!canTipRider(order)) return null;

  if (done !== null) {
    return (
      <Card testID="tip-done" style={styles.row}>
        <HandCoins size={20} color={c.veg} />
        <Txt variant="bodyStrong" style={{ flex: 1 }}>
          {t('tip.confirmed', { amount: formatINR(done) })}
        </Txt>
      </Card>
    );
  }

  const chosen = custom.trim() ? Number(custom.trim()) : amount;
  const valid = isValidTip(chosen);
  const short = balance !== null && valid && chosen > balance;

  return (
    <Card testID="tip-card" style={{ gap: space.sm }}>
      <View style={styles.row}>
        <HandCoins size={20} color={c.accent} />
        <View style={{ flex: 1 }}>
          <Txt variant="subheading">{t('tip.title')}</Txt>
          <Txt variant="caption" tone="muted">
            {balance !== null ? t('tip.walletLine', { amount: formatINR(balance) }) : t('tip.promise')}
          </Txt>
        </View>
      </View>
      <View style={styles.chips}>
        {TIP_PRESETS.map((p) => (
          <Chip
            key={p}
            testID={`tip-${p}`}
            label={formatINR(p)}
            selected={!custom.trim() && amount === p}
            onPress={() => {
              setCustom('');
              setAmount(p);
            }}
          />
        ))}
      </View>
      <TextField
        testID="tip-custom"
        placeholder={t('tip.custom')}
        keyboardType="number-pad"
        value={custom}
        onChangeText={(v) => setCustom(v.replace(/\D/g, '').slice(0, 3))}
      />
      {!valid ? (
        <Txt variant="caption" tone="amber">
          {t('tip.range', { min: formatINR(TIP_MIN), max: formatINR(TIP_MAX) })}
        </Txt>
      ) : short ? (
        <Txt variant="caption" tone="amber">
          {t('tip.insufficient', { amount: formatINR(balance ?? 0) })}
        </Txt>
      ) : null}
      <Button
        testID="tip-send"
        label={t('tip.send', { amount: formatINR(valid ? chosen : 0) })}
        loading={send.isPending}
        loadingLabel={t('tip.sending')}
        disabled={!valid || short}
        onPress={() => send.mutate(chosen)}
      />
    </Card>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm },
  chips: { flexDirection: 'row', gap: space.xs, flexWrap: 'wrap' },
});
