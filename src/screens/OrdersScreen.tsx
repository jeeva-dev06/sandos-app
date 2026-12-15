import { useState } from 'react';
import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { ReceiptText } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { ApiError } from '@/api/client';
import { isActiveOrder } from '@/domain/tracker';
import { useIsAuthed, useOrders, useReviewOrder } from '@/hooks/useAccount';
import { useMenu } from '@/hooks/useCatalog';
import { useTabScreenBottomPadding } from '@/hooks/useBottomInset';
import { useReorder } from '@/hooks/useReorder';
import { haptics } from '@/lib/haptics';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { OrderCard } from '@/components/orders/OrderCard';
import { RatingSheet } from '@/components/tracker/RatingSheet';
import { ReceiptSheet } from '@/components/tracker/ReceiptSheet';
import { SignInPrompt } from '@/components/SignInPrompt';
import { EmptyState, ListSkeleton, Txt } from '@/components/ui';
import { useT } from '@/i18n';

function RateOrderSheet({ order, onClose }: { order: CustomerOrder | null; onClose: () => void }) {
  const review = useReviewOrder(order?.id ?? -1);
  const t = useT();
  return (
    <RatingSheet
      visible={!!order}
      fulfillment={order?.fulfillmentType ?? 'DELIVERY'}
      busy={review.isPending}
      onClose={onClose}
      onSubmit={(body) =>
        review.mutate(body, {
          onSuccess: () => {
            haptics.success();
            toast(t('orders.thanksRating'), 'success');
            onClose();
          },
          onError: (e) => toast(e instanceof ApiError ? e.detail : t('trk.ratingFailed'), 'error'),
        })
      }
    />
  );
}

export function OrdersScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const bottomPad = useTabScreenBottomPadding();
  const authed = useIsAuthed();
  const q = useOrders();
  const reorder = useReorder();
  const [receipt, setReceipt] = useState<CustomerOrder | null>(null);
  const [rating, setRating] = useState<CustomerOrder | null>(null);

  const { itemsById } = useMenu();
  const thumbOf = (o: CustomerOrder) => {
    const first = o.items[0];
    const id = first?.isCombo ? first.comboItems[0]?.id : first?.menuItemId;
    return id != null ? itemsById.get(id)?.imageUrl ?? null : null;
  };
  const orders = q.data?.orders ?? [];
  const active = orders.filter(isActiveOrder);
  const past = orders.filter((o) => !isActiveOrder(o));

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas, paddingTop: insets.top }} testID="orders-screen">
      <View style={styles.header}>
        <Txt variant="display">{t('orders.title')}</Txt>
      </View>
      {!authed ? (
        <SignInPrompt
          icon={<ReceiptText size={28} color={c.accent} />}
          title={t('orders.signInTitle')}
          body={t('orders.signInBody')}
          reason="orders"
        />
      ) : q.isLoading ? (
        <ListSkeleton rows={4} height={120} />
      ) : (
        <ScrollView
          contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: bottomPad }}
          refreshControl={<RefreshControl refreshing={q.isRefetching} onRefresh={() => void q.refetch()} tintColor={c.accent} />}
        >
          {q.isError && !q.data ? (
            <EmptyState
              icon={<ReceiptText size={28} color={c.accent} />}
              title={t('orders.loadFailed')}
              body={t('common.pullToRetry')}
              actionLabel={t('common.retry')}
              onAction={() => void q.refetch()}
            />
          ) : null}
          {q.data && orders.length === 0 ? (
            <EmptyState
              icon={<ReceiptText size={28} color={c.accent} />}
              title={t('orders.empty')}
              body={t('orders.emptyBody')}
              actionLabel={t('orders.browse')}
              onAction={() => router.navigate('/')}
            />
          ) : null}
          {active.length ? (
            <View style={{ gap: space.sm }}>
              <Txt variant="micro" tone="accent">
                {t('orders.active')}
              </Txt>
              {active.map((o) => (
                <OrderCard key={o.id} order={o} thumbUrl={thumbOf(o)} onReorder={reorder} onReceipt={setReceipt} onRate={setRating} />
              ))}
            </View>
          ) : null}
          {past.length ? (
            <View style={{ gap: space.sm }}>
              <Txt variant="micro" tone="muted">
                {t('orders.past')}
              </Txt>
              {past.map((o) => (
                <OrderCard key={o.id} order={o} thumbUrl={thumbOf(o)} onReorder={reorder} onReceipt={setReceipt} onRate={setRating} />
              ))}
            </View>
          ) : null}
        </ScrollView>
      )}
      <ReceiptSheet order={receipt} onClose={() => setReceipt(null)} />
      <RateOrderSheet order={rating} onClose={() => setRating(null)} />
    </View>
  );
}

const styles = StyleSheet.create({
  header: { paddingHorizontal: space.md, paddingTop: space.sm, paddingBottom: space.xs },
});
