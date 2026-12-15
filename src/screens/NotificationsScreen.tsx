import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { BellOff, ChefHat, Gift, Info, Sparkles } from 'lucide-react-native';
import type { CustomerNotification } from '@/api/types';
import { groupNotifications, notificationHref } from '@/domain/notifications';
import { formatIstStamp } from '@/domain/time';
import { useIsAuthed } from '@/hooks/useAccount';
import { useMarkAllRead, useNotifications } from '@/hooks/useNotifications';
import { haptics } from '@/lib/haptics';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { SignInPrompt } from '@/components/SignInPrompt';
import { EmptyState, ListSkeleton, ScreenHeader, Tap, Txt } from '@/components/ui';
import { useT } from '@/i18n';

function KindIcon({ kind, color }: { kind: CustomerNotification['type']; color: string }) {
  if (kind === 'ORDER_STATUS') return <ChefHat size={18} color={color} />;
  if (kind === 'PROMO') return <Sparkles size={18} color={color} />;
  if (kind === 'REWARD') return <Gift size={18} color={color} />;
  return <Info size={18} color={color} />;
}

export function NotificationRow({ n }: { n: CustomerNotification }) {
  const c = useColors();
  const href = notificationHref(n);
  const body = (
    <>
      <View style={[styles.icon, { backgroundColor: n.isRead ? c.cardSunken : c.accentTint }]}>
        <KindIcon kind={n.type} color={n.isRead ? c.inkMuted : c.accent} />
      </View>
      <View style={{ flex: 1, gap: 2 }}>
        <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
          <Txt variant={n.isRead ? 'body' : 'bodyStrong'} numberOfLines={1} style={{ flex: 1 }}>
            {n.title}
          </Txt>
          {!n.isRead ? <View testID={`unread-${n.id}`} style={[styles.dot, { backgroundColor: c.accent }]} /> : null}
        </View>
        {n.body ? (
          <Txt variant="caption" tone="muted" numberOfLines={3}>
            {n.body}
          </Txt>
        ) : null}
        <Txt variant="caption" tone="subtle" tabular>
          {formatIstStamp(n.createdAtIst)}
        </Txt>
      </View>
    </>
  );
  const style = [styles.row, { backgroundColor: c.card, borderColor: n.isRead ? c.hairline : c.accentTint }];
  return href ? (
    <Tap testID={`notification-${n.id}`} onPress={() => router.push(href)} scaleTo={0.99} style={style} accessibilityRole="button">
      {body}
    </Tap>
  ) : (
    <View testID={`notification-${n.id}`} style={style}>
      {body}
    </View>
  );
}

export function NotificationsScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const q = useNotifications();
  const readAll = useMarkAllRead();
  const list = q.data?.notifications ?? [];
  const unread = q.data?.unreadCount ?? list.filter((n) => !n.isRead).length;
  const groups = groupNotifications(list);

  const markAll = () =>
    readAll.mutate(undefined, {
      onSuccess: () => haptics.success(),
      onError: () => toast(t('notif.updateFailed'), 'error'),
    });

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="notifications-screen">
      <ScreenHeader
        title={t('profile.notifications')}
        subtitle={unread > 0 ? t('notif.unread', { n: unread }) : t('notif.caughtUp')}
        right={
          unread > 0 ? (
            <Tap testID="mark-all-read" onPress={markAll} disabled={readAll.isPending} style={styles.markAll} accessibilityRole="button">
              <Txt variant="label" tone="accent" style={{ fontSize: 13 }}>
                {t('notif.markAll')}
              </Txt>
            </Tap>
          ) : null
        }
      />
      {!authed ? (
        <SignInPrompt
          icon={<BellOff size={28} color={c.accent} />}
          title={t('notif.signInTitle')}
          body={t('notif.signInBody')}
          reason="notifications"
        />
      ) : q.isLoading ? (
        <ListSkeleton rows={5} height={84} />
      ) : (
        <ScrollView
          contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: insets.bottom + space.xxl }}
          refreshControl={<RefreshControl refreshing={q.isRefetching} onRefresh={() => void q.refetch()} tintColor={c.accent} />}
        >
          {q.isError && !q.data ? (
            <EmptyState
              icon={<BellOff size={28} color={c.accent} />}
              title={t('notif.loadFailed')}
              body={t('common.pullToRetry')}
              actionLabel={t('common.retry')}
              onAction={() => void q.refetch()}
            />
          ) : groups.length === 0 ? (
            <EmptyState
              icon={<BellOff size={28} color={c.accent} />}
              title={t('notif.empty')}
              body={t('notif.emptyBody')}
              actionLabel={t('orders.browse')}
              onAction={() => router.navigate('/')}
            />
          ) : (
            groups.map((g) => (
              <View key={g.title} style={{ gap: space.xs }} testID={`group-${g.title}`}>
                <Txt variant="micro" tone={g.title === 'Today' ? 'accent' : 'muted'}>
                  {t(g.title === 'Today' ? 'notif.today' : 'notif.earlier').toUpperCase()}
                </Txt>
                {g.items.map((n) => (
                  <NotificationRow key={n.id} n={n} />
                ))}
              </View>
            ))
          )}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', gap: space.sm, padding: space.md, borderRadius: radius.lg, borderWidth: 1 },
  icon: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
  dot: { width: 8, height: 8, borderRadius: 4 },
  markAll: { minHeight: 44, justifyContent: 'center', paddingHorizontal: space.xs },
});
