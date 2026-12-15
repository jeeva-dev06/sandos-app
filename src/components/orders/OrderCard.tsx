import { StyleSheet, View } from 'react-native';
import { router } from 'expo-router';
import { ChevronRight, ReceiptText, RotateCcw, Star } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { canRate, isActiveOrder, statusHeadline } from '@/domain/tracker';
import { formatIstStamp } from '@/domain/time';
import { orderTypeBadgeKey } from '@/domain/scheduling';
import { useT } from '@/i18n';
import { formatINR, formatToken } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius, space } from '@/theme/tokens';
import { Divider, DishImage, Tag, Tap, Txt } from '@/components/ui';

export function OrderCard({
  order,
  onReorder,
  onReceipt,
  onRate,
  thumbUrl,
}: {
  order: CustomerOrder;
  /** Photo of the order's first dish (from the live catalog); placeholder when absent. */
  thumbUrl?: string | null;
  onReorder: (o: CustomerOrder) => void;
  onReceipt: (o: CustomerOrder) => void;
  onRate: (o: CustomerOrder) => void;
}) {
  const c = useColors();
  const t = useT();
  const typeKey = orderTypeBadgeKey(order);
  const active = isActiveOrder(order);
  const cancelled = order.status === 'CANCELLED';
  const summary = order.items.map((i) => `${i.quantity} × ${i.name}`).join(', ');
  return (
    <View
      testID={`order-${order.id}`}
      style={[styles.card, { backgroundColor: c.card, borderColor: active ? c.accent : c.hairline }, active ? elevation(c, 1) : null]}
    >
      <Tap
        haptic="tap"
        scaleTo={0.99}
        onPress={() => router.push({ pathname: '/tracker/[id]', params: { id: String(order.id) } })}
        accessibilityLabel={t('orders.cardA11y', { token: formatToken(order.tokenNumber), status: statusHeadline(order, t) })}
        style={styles.head}
      >
        <DishImage uri={thumbUrl} size={56} radius={radius.md} testID={`order-thumb-${order.id}`} />
        <View style={{ flex: 1, gap: 4 }}>
          {/* "#P-0001" pre-order tokens never wrap: the tags give way (shrink / wrap below) first. */}
          <View style={{ flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: space.xs }}>
            <Txt variant="subheading" tabular numberOfLines={1} testID={`order-token-${order.id}`} style={{ flexShrink: 0 }}>
              {formatToken(order.tokenNumber)}
            </Txt>
            <Tag
              label={statusHeadline(order, t).toUpperCase()}
              tone={cancelled ? 'danger' : active ? 'accent' : 'veg'}
            />
            {typeKey ? <Tag testID={`order-type-${order.id}`} label={t(typeKey).toUpperCase()} tone="accent" /> : null}
          </View>
          <Txt variant="caption" tone="muted" numberOfLines={2}>
            {summary}
          </Txt>
          <Txt variant="caption" tone="subtle" tabular>
            {formatIstStamp(order.createdAtIst)} · {order.fulfillmentType === 'DELIVERY' ? t('orders.delivery') : t('orders.pickup')}
          </Txt>
        </View>
        <View style={{ alignItems: 'flex-end', gap: 4 }}>
          <Txt variant="bodyStrong" tabular>
            {formatINR(order.grandTotal)}
          </Txt>
          <ChevronRight size={18} color={c.inkSubtle} />
        </View>
      </Tap>
      {!active ? (
        <>
          <Divider />
          <View style={styles.actions}>
            <Tap testID={`reorder-${order.id}`} onPress={() => onReorder(order)} style={styles.action} haptic="firm">
              <RotateCcw size={16} color={c.accent} />
              <Txt variant="label" tone="accent" style={{ fontSize: 13 }}>
                {t('trk.reorder')}
              </Txt>
            </Tap>
            <Tap testID={`receipt-${order.id}`} onPress={() => onReceipt(order)} style={styles.action}>
              <ReceiptText size={16} color={c.ink} />
              <Txt variant="label" style={{ fontSize: 13 }}>
                {t('orders.receipt')}
              </Txt>
            </Tap>
            {canRate(order) ? (
              <Tap testID={`rate-${order.id}`} onPress={() => onRate(order)} style={styles.action}>
                <Star size={16} color={c.amber} />
                <Txt variant="label" tone="amber" style={{ fontSize: 13 }}>
                  {t('orders.rate')}
                </Txt>
              </Tap>
            ) : null}
          </View>
        </>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderRadius: radius.lg, borderWidth: 1, overflow: 'hidden' },
  head: { flexDirection: 'row', gap: space.sm, padding: space.md },
  actions: { flexDirection: 'row', paddingHorizontal: space.xs },
  action: { flex: 1, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 6, minHeight: 48 },
});
