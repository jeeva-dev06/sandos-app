import { StyleSheet, View } from 'react-native';
import type { CustomerOrder, OrderLineSummary } from '@/api/types';
import { modifierNames } from '@/domain/reorder';
import { billFromOrder } from '@/domain/quote';
import { formatINR, formatToken } from '@/lib/format';
import { formatIstStamp } from '@/domain/time';
import { space } from '@/theme/tokens';
import { BillBreakdown } from '@/components/cart/BillBreakdown';
import { Card, Divider, Sheet, Txt } from '@/components/ui';
import { useT, type StringKey } from '@/i18n';
import { tEn, type Tr } from '@/i18n/translate';
import { kotLabel } from '@/components/menu/CustomizeSheet';

const PAYMENT_LABEL: Record<CustomerOrder['paymentMethod'], StringKey> = {
  COD: 'pm.COD',
  PAY_AT_PICKUP: 'pm.PAY_AT_PICKUP',
  ONLINE_UPI: 'pm.ONLINE_UPI',
  ONLINE_CARD: 'pm.ONLINE_CARD',
  WALLET: 'pm.WALLET',
};

export function paymentLabel(order: Pick<CustomerOrder, 'paymentMethod' | 'paymentStatus'>, tr: Tr = tEn): string {
  const paid = order.paymentStatus === 'PAID' ? 'pm.paid' : order.paymentStatus === 'REFUNDED' ? 'pm.refunded' : 'pm.unpaid';
  return `${tr(PAYMENT_LABEL[order.paymentMethod])} · ${tr(paid)}`;
}

/** Full GST tax invoice, sourced from the persisted order. */
export function ReceiptSheet({ order, onClose }: { order: CustomerOrder | null; onClose: () => void }) {
  const t = useT();
  return (
    <Sheet visible={!!order} onClose={onClose} title={t('rcpt.title')} subtitle={order ? t('trk.gstInvoiceNo', { number: order.invoiceNumber }) : undefined} testID="receipt-sheet">
      {order ? (
        <>
          <Card style={{ gap: space.xs }}>
            <View style={styles.row}>
              <Txt variant="caption" tone="muted">
                {t('trk.token')}
              </Txt>
              <Txt variant="bodyStrong" tabular>
                {formatToken(order.tokenNumber)}
              </Txt>
            </View>
            <View style={styles.row}>
              <Txt variant="caption" tone="muted">
                {t('rcpt.placed')}
              </Txt>
              <Txt variant="caption" tabular>
                {formatIstStamp(order.createdAtIst)}
              </Txt>
            </View>
            <View style={styles.row}>
              <Txt variant="caption" tone="muted">
                {t('rcpt.payment')}
              </Txt>
              <Txt variant="caption">{paymentLabel(order, t)}</Txt>
            </View>
            <Divider dashed style={{ marginVertical: 4 }} />
            {order.items.map((l, i) => (
              <View key={l.id || `${l.name}-${i}`} style={{ gap: 2 }}>
                <View style={styles.row}>
                  <View style={{ flexDirection: 'row', gap: 6, alignItems: 'center', flex: 1 }}>
                    <Txt variant="body" numberOfLines={1} style={{ flex: 1 }}>
                      {l.quantity} × {l.name}
                    </Txt>
                  </View>
                  <Txt variant="body" tabular>
                    {formatINR(l.totalPrice)}
                  </Txt>
                </View>
                {lineDetail(l) ? (
                  <Txt variant="caption" tone="muted" numberOfLines={2}>
                    {lineDetail(l)}
                  </Txt>
                ) : null}
                {l.itemTag ? (
                  <Txt variant="caption" tone="accent">
                    {t('rcpt.tag', { tag: kotLabel(l.itemTag, t) })}
                  </Txt>
                ) : null}
              </View>
            ))}
          </Card>
          <BillBreakdown rows={billFromOrder(order, t)} taxBreakdown={order.taxBreakdown} title={t('rcpt.billSummary')} />
          <Txt variant="caption" tone="subtle" center>
            {t('rcpt.direct')}
          </Txt>
        </>
      ) : null}
    </Sheet>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: space.sm },
});

/** "Fries · Coke · Extra cheese" — combo dishes, then the line's recorded options. */
export function lineDetail(l: OrderLineSummary): string {
  return [...(l.comboItems ?? []).map((x) => x.name), ...modifierNames(l.modifiers)].join(' · ');
}
