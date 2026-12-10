import { StyleSheet, View } from 'react-native';
import type { CustomerOrder, OrderLineSummary } from '@/api/types';
import { modifierNames } from '@/domain/reorder';
import { billFromOrder } from '@/domain/quote';
import { formatINR, formatToken } from '@/lib/format';
import { formatIstStamp } from '@/domain/time';
import { space } from '@/theme/tokens';
import { BillBreakdown } from '@/components/cart/BillBreakdown';
import { Card, Divider, Sheet, Txt } from '@/components/ui';

const PAYMENT_LABEL: Record<CustomerOrder['paymentMethod'], string> = {
  COD: 'Cash on Delivery',
  PAY_AT_PICKUP: 'Pay at Pickup',
  ONLINE_UPI: 'UPI',
  ONLINE_CARD: 'Card',
  WALLET: 'Sandos Wallet',
};

export function paymentLabel(order: Pick<CustomerOrder, 'paymentMethod' | 'paymentStatus'>): string {
  return `${PAYMENT_LABEL[order.paymentMethod]} · ${order.paymentStatus === 'PAID' ? 'Paid' : order.paymentStatus === 'REFUNDED' ? 'Refunded' : 'Unpaid'}`;
}

/** Full GST tax invoice, sourced from the persisted order. */
export function ReceiptSheet({ order, onClose }: { order: CustomerOrder | null; onClose: () => void }) {
  return (
    <Sheet visible={!!order} onClose={onClose} title="Tax invoice" subtitle={order ? `GST Invoice ${order.invoiceNumber}` : undefined} testID="receipt-sheet">
      {order ? (
        <>
          <Card style={{ gap: space.xs }}>
            <View style={styles.row}>
              <Txt variant="caption" tone="muted">
                Token
              </Txt>
              <Txt variant="bodyStrong" tabular>
                {formatToken(order.tokenNumber)}
              </Txt>
            </View>
            <View style={styles.row}>
              <Txt variant="caption" tone="muted">
                Placed
              </Txt>
              <Txt variant="caption" tabular>
                {formatIstStamp(order.createdAtIst)}
              </Txt>
            </View>
            <View style={styles.row}>
              <Txt variant="caption" tone="muted">
                Payment
              </Txt>
              <Txt variant="caption">{paymentLabel(order)}</Txt>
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
                    Tag: {l.itemTag}
                  </Txt>
                ) : null}
              </View>
            ))}
          </Card>
          <BillBreakdown rows={billFromOrder(order)} taxBreakdown={order.taxBreakdown} title="Bill summary" />
          <Txt variant="caption" tone="subtle" center>
            Ordered direct on the Sandos app · ₹0 platform fee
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
