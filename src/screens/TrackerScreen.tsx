import { useEffect, useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { Ban, ChefHat, CircleCheck, Radio, ReceiptText, Star } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { ApiError } from '@/api/client';
import { canRate, canSelfCancel, statusHeadline, trackerSteps, currentStepIndex } from '@/domain/tracker';
import { formatIstStamp } from '@/domain/time';
import { isPreorderToken, isUpcoming, orderTypeBadgeKey, prepStartLabel, scheduledSlotLabel, statusKey } from '@/domain/scheduling';
import { usePrefs } from '@/store/prefs';
import { useT } from '@/i18n';
import { showDeliveryHandoff } from '@/domain/handoff';
import { delayApologyFor, showArrivalSignal, showDoorstepPhoto, showSealBadge, supportOpen } from '@/domain/orderExtras';
import { useNow } from '@/hooks/useNow';
import { updateLiveProgress } from '@/lib/liveProgress';
import { useCancelOrder, useOrder, useReviewOrder } from '@/hooks/useAccount';
import { useReorder } from '@/hooks/useReorder';
import { useWallet } from '@/hooks/useFlagship';
import { haptics } from '@/lib/haptics';
import { formatINR, formatToken } from '@/lib/format';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius, space } from '@/theme/tokens';
import { CancelSheet } from '@/components/tracker/CancelSheet';
import { DeliveryHandoffCard } from '@/components/tracker/DeliveryHandoffCard';
import { MerchantReplyCard } from '@/components/tracker/MerchantReplyCard';
import { RatingSheet } from '@/components/tracker/RatingSheet';
import { paymentLabel, ReceiptSheet } from '@/components/tracker/ReceiptSheet';
import { Timeline } from '@/components/tracker/Timeline';
import { TrackerMap } from '@/components/maps/TrackerMap';
import { RiderTipCard } from '@/components/tracker/RiderTipCard';
import {
  ArrivalButtons,
  DelayApology,
  DoorstepPhoto,
  GraceAddon,
  GstPdfButton,
  QuickChat,
  RiderTelemetry,
  SealBadge,
  ShareTracking,
  SupportFlow,
} from '@/components/tracker/Flagship';
import { Button, Card, EmptyState, ListSkeleton, ScreenHeader, Txt } from '@/components/ui';

/** Pure view of an order — exported for testing without network. */
export function TrackerView({
  order,
  live,
  onCancel,
  onRate,
  onReceipt,
  onReorder,
}: {
  order: CustomerOrder;
  live: boolean;
  onCancel: () => void;
  onRate: () => void;
  onReceipt: () => void;
  onReorder: () => void;
}) {
  const c = useColors();
  const t = useT();
  const english = usePrefs((s) => s.locale) === 'en';
  const cancelled = order.status === 'CANCELLED';
  const pickup = order.fulfillmentType === 'SELF_PICKUP';
  const upcoming = isUpcoming(order);
  const typeKey = orderTypeBadgeKey(order);
  const slot = scheduledSlotLabel(order);
  const prepAt = prepStartLabel(order);
  const steps = trackerSteps(order.fulfillmentType);
  const idx = currentStepIndex(order);
  const done = order.status === 'COMPLETED';
  // Minute clock is enough for the 2-hour support window.
  const now = useNow(60_000, done);
  // The delay monitor's apology lands as an APOLOGY_CREDIT row in the wallet.
  const wallet = useWallet();
  const apology = delayApologyFor(order.id, wallet.data?.transactions);

  return (
    <View style={{ gap: space.md }}>
      {apology && !cancelled ? <DelayApology amount={apology.amountDelta} /> : null}
      {cancelled ? (
        <View testID="cancelled-banner" style={[styles.banner, { backgroundColor: c.dangerTint, borderColor: c.danger }]}>
          <Ban size={20} color={c.danger} />
          <View style={{ flex: 1 }}>
            <Txt variant="subheading" tone="danger">
              Order cancelled
            </Txt>
            <Txt variant="caption" tone="muted">
              {order.paymentStatus === 'REFUNDED'
                ? 'Your payment has been refunded to the original method.'
                : 'Nothing was charged for this order.'}
            </Txt>
          </View>
        </View>
      ) : (
        <Card raised style={{ gap: space.xs }}>
          <View style={styles.heroTop}>
            <View style={[styles.heroIcon, { backgroundColor: done ? c.vegTint : c.accentTint }]}>
              {done ? <CircleCheck size={22} color={c.veg} /> : <ChefHat size={22} color={c.accent} />}
            </View>
            <View style={{ flex: 1 }}>
              <Txt variant="title" testID="tracker-headline">
                {english ? statusHeadline(order) : t(statusKey(order))}
              </Txt>
              <Txt variant="caption" tone="muted" testID={upcoming ? 'tracker-upcoming' : undefined}>
                {upcoming ? (prepAt ? t('tracker.upcomingHint', { time: prepAt }) : t('tracker.upcomingNoTime')) : steps[idx]?.hint}
              </Txt>
            </View>
            <View style={[styles.live, { backgroundColor: live ? c.vegTint : c.cardSunken }]} testID="live-indicator">
              <Radio size={12} color={live ? c.veg : c.inkSubtle} />
              <Txt variant="micro" color={live ? c.veg : c.inkSubtle}>
                {live ? 'LIVE' : 'SYNCING'}
              </Txt>
            </View>
          </View>
          {slot || typeKey ? (
            <View style={styles.schedRow}>
              {typeKey ? (
                <View testID="tracker-order-type" style={[styles.typeBadge, { backgroundColor: c.accentTint }]}>
                  <Txt variant="micro" tone="accent" numberOfLines={1}>
                    {t(typeKey)}
                  </Txt>
                </View>
              ) : null}
              {slot ? (
                <Txt variant="caption" tone="accent" testID="tracker-slot" style={{ flexShrink: 1 }}>
                  {t('tracker.scheduled', { time: slot })}
                </Txt>
              ) : null}
            </View>
          ) : null}
          {order.fulfillmentType === 'DINE_IN' && order.tableNumber ? (
            <Txt variant="caption" tone="accent" testID="tracker-table">
              Serving at Table {order.tableNumber}
            </Txt>
          ) : null}
        </Card>
      )}

      {!cancelled ? <GraceAddon order={order} /> : null}

      {pickup && !cancelled ? (
        <View testID="pickup-token" style={[styles.token, { backgroundColor: c.accent }, elevation(c, 2)]}>
          <Txt variant="micro" color={c.onAccent} style={{ opacity: 0.85 }}>
            SHOW AT COUNTER
          </Txt>
          {/* "#P-0001" pre-order tokens: one line, shrunk to fit a 320 pt screen instead of wrapping. */}
          <Txt
            variant="display"
            color={c.onAccent}
            tabular
            numberOfLines={1}
            adjustsFontSizeToFit
            minimumFontScale={0.6}
            testID="pickup-token-text"
            style={{ fontSize: isPreorderToken(order.tokenNumber) ? 38 : 44, lineHeight: 52 }}
          >
            {formatToken(order.tokenNumber)}
          </Txt>
          <Txt variant="caption" color={c.onAccent} style={{ opacity: 0.9 }}>
            {order.status === 'READY'
              ? 'Your order is ready — collect it now'
              : upcoming && slot
                ? t('tracker.scheduled', { time: slot })
                : 'We’ll buzz you the moment it’s ready'}
          </Txt>
        </View>
      ) : (
        <Card style={styles.metaRow}>
          <View>
            <Txt variant="caption" tone="muted">
              Token
            </Txt>
            <Txt variant="heading" tabular testID="tracker-token" numberOfLines={1}>
              {formatToken(order.tokenNumber)}
            </Txt>
          </View>
          <View style={{ alignItems: 'flex-end' }}>
            <Txt variant="caption" tone="muted">
              GST Invoice
            </Txt>
            <Txt variant="bodyStrong" tabular>
              {order.invoiceNumber}
            </Txt>
          </View>
        </Card>
      )}

      {showArrivalSignal(order) ? <ArrivalButtons order={order} /> : null}
      {showSealBadge(order) ? <SealBadge /> : null}
      {!cancelled && !done ? <TrackerMap order={order} /> : null}
      {order.status === 'OUT_FOR_DELIVERY' ? <RiderTelemetry order={order} /> : null}
      {showDeliveryHandoff(order) ? <DeliveryHandoffCard order={order} /> : null}

      {!cancelled ? (
        <Card>
          <Timeline order={order} />
        </Card>
      ) : null}

      {!cancelled && !done ? (
        <View style={{ gap: space.xs }}>
          <QuickChat order={order} />
          <ShareTracking order={order} />
        </View>
      ) : null}

      <RiderTipCard order={order} />

      {showDoorstepPhoto(order) && order.doorstepPhotoUrl ? <DoorstepPhoto url={order.doorstepPhotoUrl} /> : null}

      {supportOpen(order, now) ? <SupportFlow order={order} /> : null}

      {done && order.review ? <MerchantReplyCard review={order.review} /> : null}

      {canSelfCancel(order) ? (
        <Button testID="cancel-order" label="Cancel order" variant="danger" size="md" onPress={onCancel} />
      ) : null}

      {canRate(order) ? (
        <Button testID="rate-order" label="Rate your meal" variant="secondary" size="md" icon={<Star size={16} color={c.accent} />} onPress={onRate} />
      ) : null}

      <Card style={{ gap: space.sm }}>
        <View style={styles.metaRow}>
          <Txt variant="subheading">Order summary</Txt>
          <Txt variant="caption" tone="muted" tabular>
            {formatIstStamp(order.createdAtIst)}
          </Txt>
        </View>
        {order.items.map((l, i) => (
          <View key={l.id || `${l.name}-${i}`} style={styles.metaRow}>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6, flex: 1 }}>
              <Txt variant="body" numberOfLines={1} style={{ flex: 1 }}>
                {l.quantity} × {l.name}
                {l.itemTag ? <Txt variant="caption" tone="accent">{`  “${l.itemTag}”`}</Txt> : null}
              </Txt>
            </View>
            <Txt variant="body" tabular>
              {formatINR(l.totalPrice)}
            </Txt>
          </View>
        ))}
        <View style={styles.metaRow}>
          <Txt variant="bodyStrong">Paid via {paymentLabel(order)}</Txt>
          <Txt variant="heading" tabular>
            {formatINR(order.grandTotal)}
          </Txt>
        </View>
        {order.deliveryAddress && !pickup ? (
          <Txt variant="caption" tone="muted">
            Delivering to {order.deliveryAddress.label}: {order.deliveryAddress.addressLine1}, {order.deliveryAddress.city}
          </Txt>
        ) : null}
        <View style={{ flexDirection: 'row', gap: space.sm }}>
          <Button
            label="View receipt"
            variant="ghost"
            size="md"
            icon={<ReceiptText size={16} color={c.accent} />}
            onPress={onReceipt}
            style={{ flex: 1 }}
            testID="view-receipt"
          />
          {done || cancelled ? (
            <Button label="Reorder" variant="secondary" size="md" onPress={onReorder} style={{ flex: 1 }} testID="tracker-reorder" />
          ) : null}
        </View>
        {!cancelled ? <GstPdfButton order={order} /> : null}
      </Card>
    </View>
  );
}

export function TrackerScreen({ orderId, live }: { orderId: number; live: boolean }) {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const q = useOrder(orderId, live);
  const cancel = useCancelOrder(orderId);
  const review = useReviewOrder(orderId);
  const reorder = useReorder();
  const [cancelOpen, setCancelOpen] = useState(false);
  const [rateOpen, setRateOpen] = useState(false);
  const [receipt, setReceipt] = useState<CustomerOrder | null>(null);
  const order = q.data;

  // Polled updates also refresh the lock-screen progress (sockets cover the rest).
  useEffect(() => {
    if (order) void updateLiveProgress(order).catch(() => undefined);
  }, [order?.id, order?.status]);

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="tracker-screen">
      <ScreenHeader
        title={order ? `Order ${formatToken(order.tokenNumber)}` : 'Your order'}
        subtitle={order ? `GST Invoice ${order.invoiceNumber}` : undefined}
        onBack={() => (router.canGoBack() ? router.back() : router.replace('/orders'))}
      />
      <ScrollView
        contentContainerStyle={{ padding: space.md, paddingBottom: insets.bottom + space.xxl }}
        refreshControl={<RefreshControl refreshing={q.isRefetching} onRefresh={() => void q.refetch()} tintColor={c.accent} />}
      >
        {order ? (
          <TrackerView
            order={order}
            live={live}
            onCancel={() => setCancelOpen(true)}
            onRate={() => setRateOpen(true)}
            onReceipt={() => setReceipt(order)}
            onReorder={() => reorder(order)}
          />
        ) : q.isError ? (
          <EmptyState
            icon={<ReceiptText size={28} color={c.accent} />}
            title="Couldn’t load this order"
            body={q.error instanceof ApiError ? q.error.detail : 'Pull down to try again.'}
            actionLabel="Retry"
            onAction={() => void q.refetch()}
          />
        ) : (
          <ListSkeleton rows={4} height={110} />
        )}
      </ScrollView>

      <CancelSheet
        visible={cancelOpen}
        busy={cancel.isPending}
        onClose={() => setCancelOpen(false)}
        onConfirm={(reason) =>
          cancel.mutate(reason, {
            onSuccess: () => {
              haptics.success();
              setCancelOpen(false);
              toast('Order cancelled');
            },
            onError: (e) => {
              setCancelOpen(false);
              haptics.error();
              toast(e instanceof ApiError ? e.detail : 'The kitchen has already started — it can’t be cancelled now', 'error');
              void q.refetch();
            },
          })
        }
      />
      {order ? (
        <RatingSheet
          visible={rateOpen}
          busy={review.isPending}
          fulfillment={order.fulfillmentType}
          lines={order.items}
          onClose={() => setRateOpen(false)}
          onSubmit={(body) =>
            review.mutate(body, {
              onSuccess: () => {
                haptics.success();
                setRateOpen(false);
                toast('Thanks! The kitchen team sees every rating', 'success');
              },
              onError: (e) => toast(e instanceof ApiError ? e.detail : 'Could not submit rating', 'error'),
            })
          }
        />
      ) : null}
      <ReceiptSheet order={receipt} onClose={() => setReceipt(null)} />
    </View>
  );
}

const styles = StyleSheet.create({
  banner: { flexDirection: 'row', gap: space.sm, alignItems: 'center', padding: space.md, borderRadius: radius.lg, borderWidth: 1 },
  heroTop: { flexDirection: 'row', alignItems: 'center', gap: space.sm },
  heroIcon: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
  schedRow: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: space.xs },
  typeBadge: { paddingHorizontal: space.xs, paddingVertical: 2, borderRadius: radius.sm },
  live: { flexDirection: 'row', alignItems: 'center', gap: 4, paddingHorizontal: space.xs, paddingVertical: 4, borderRadius: radius.pill },
  token: { borderRadius: radius.xl, padding: space.lg, alignItems: 'center', gap: 2 },
  metaRow: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: space.sm },
});
