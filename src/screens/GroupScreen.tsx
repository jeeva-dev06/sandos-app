import { useEffect, useState } from 'react';
import { Linking, ScrollView, Share, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router, useLocalSearchParams } from 'expo-router';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Crown, Share2, ShoppingBag, Users, X } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { addGroupItem, checkoutGroupCart, createGroupCart, fetchGroupCart, removeGroupItem } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import { GroupSocket } from '@/api/socket';
import type { GroupCart, GroupCartResponse, GroupFulfillment, GroupSplitShare, PaymentMethod } from '@/api/types';
import { cartPreviewTotal } from '@/domain/cart';
import {
  budgetFraction,
  canCheckoutGroup,
  checkBudget,
  groupInviteMessage,
  groupItemsFromCart,
  groupTotals,
  groupTotalsError,
  hasPicks,
  lineLabel,
  normaliseGroupCode,
  participantFor,
  removableLineIds,
  splitShareMessage,
} from '@/domain/group';
import { upsertOrderCache, useAddresses, useIsAuthed } from '@/hooks/useAccount';
import { useMenu } from '@/hooks/useCatalog';
import { useServerConfig } from '@/config/serverUrl';
import { haptics } from '@/lib/haptics';
import { formatINR, formatToken } from '@/lib/format';
import { newClientOrderId } from '@/lib/ids';
import { useCart } from '@/store/cart';
import { useGroupSeat } from '@/store/group';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, Chip, Divider, EmptyState, ScreenHeader, Sheet, Shimmer, Tap, TextField, Txt } from '@/components/ui';
import { useT } from '@/i18n';
import { BrandConfig } from '@/config/brand';

const BUDGETS = [null, 150, 250, 400] as const;

const errText = (e: unknown, fallback: string) => (e instanceof ApiError ? e.detail : fallback);

/** Live budget bar for one member. */
function BudgetBar({ budget, subtotal }: { budget: number | null; subtotal: number }) {
  const c = useColors();
  const t = useT();
  if (!budget) return null;
  const check = checkBudget(budget, subtotal);
  const fill = budgetFraction(budget, subtotal);
  return (
    <View style={{ gap: 4 }} testID="budget-bar">
      <View style={[styles.track, { backgroundColor: c.cardSunken }]}>
        <View style={{ width: `${fill * 100}%`, height: '100%', borderRadius: radius.pill, backgroundColor: check.ok ? c.accent : c.danger }} />
      </View>
      <Txt variant="caption" tone={check.ok ? 'muted' : 'amber'} tabular testID="budget-left">
        {check.ok ? t('grp.left', { left: formatINR(check.left ?? 0), budget: formatINR(budget) }) : t('grp.over', { over: formatINR(check.over), budget: formatINR(budget) })}
      </Txt>
    </View>
  );
}

function StartGroup() {
  const c = useColors();
  const t = useT();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const store = useMenu().store;
  const fulfillment = usePrefs((s) => s.fulfillment);
  const joinSeat = useGroupSeat((s) => s.join);
  const [name, setName] = useState(customer?.name ?? '');
  const [budget, setBudget] = useState<number | null>(null);
  const [code, setCode] = useState('');

  const create = useMutation({
    mutationFn: () =>
      createGroupCart({
        storeCode: store?.code ?? '',
        fulfillmentType: fulfillment as GroupFulfillment,
        hostName: name.trim().slice(0, 60),
        ...(budget ? { perPersonBudgetCap: budget } : {}),
      }),
    onSuccess: ({ groupCart }) => {
      haptics.success();
      joinSeat(groupCart.code, name.trim());
      router.replace({ pathname: '/group/[code]', params: { code: groupCart.code } });
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError && e.status === 404 ? t('grp.unavailable') : errText(e, t('grp.startFailed')), 'error');
    },
  });

  const start = () => {
    if (!authed) {
      router.push({ pathname: '/auth', params: { reason: 'group' } });
      return;
    }
    if (name.trim().length < 2 || !store) {
      haptics.warn();
      toast(t('grp.needName'), 'error');
      return;
    }
    create.mutate();
  };

  const join = () => {
    const ok = normaliseGroupCode(code);
    if (!ok) {
      haptics.warn();
      toast(t('grp.codeFormat'), 'error');
      return;
    }
    router.replace({ pathname: '/group/[code]', params: { code: ok } });
  };

  return (
    <ScrollView contentContainerStyle={styles.body} keyboardShouldPersistTaps="handled" testID="group-start">
      <Card style={{ gap: space.sm }}>
        <View style={styles.row}>
          <Users size={20} color={c.accent} />
          <Txt variant="subheading">{t('grp.start')}</Txt>
        </View>
        <Txt variant="caption" tone="muted">
          {t('grp.startBody')}
        </Txt>
        <TextField testID="host-name" placeholder={t('grp.yourName')} value={name} onChangeText={(v) => setName(v.slice(0, 60))} />
        <Txt variant="label" tone="muted">
          {t('grp.budget')}
        </Txt>
        <View style={styles.chips}>
          {BUDGETS.map((b) => (
            <Chip
              key={String(b)}
              testID={`budget-${b ?? 'none'}`}
              label={b ? formatINR(b) : t('grp.noLimit')}
              selected={budget === b}
              onPress={() => setBudget(b)}
            />
          ))}
        </View>
        <Button testID="start-group" label={t('grp.create')} loading={create.isPending} onPress={start} />
      </Card>
      <Card style={{ gap: space.sm }}>
        <Txt variant="subheading">{t('grp.haveCode')}</Txt>
        <TextField
          testID="join-code"
          placeholder={t('grp.codeHint')}
          autoCapitalize="characters"
          value={code}
          onChangeText={(v) => setCode(v.toUpperCase().slice(0, 12))}
        />
        <Button testID="go-join" label={t('grp.join')} variant="secondary" onPress={join} />
      </Card>
    </ScrollView>
  );
}

/** Joining needs no server call: you just pick the name your dishes go under. */
function JoinForm({ code, cart }: { code: string; cart: GroupCart }) {
  const t = useT();
  const customer = useSession((s) => s.customer);
  const joinSeat = useGroupSeat((s) => s.join);
  const [name, setName] = useState(customer?.name ?? '');
  const host = cart.participants[0]?.participantName ?? t('grp.aFriend');
  const taken = !!participantFor(cart, name) && name.trim().length > 0;
  return (
    <Card style={{ gap: space.sm }} testID="group-join">
      <Txt variant="subheading">{t('grp.joinHost', { host })}</Txt>
      {cart.perPersonBudgetCap ? (
        <Txt variant="caption" tone="muted" tabular>
          {t('grp.budgetEach', { amount: formatINR(cart.perPersonBudgetCap) })}
        </Txt>
      ) : null}
      <TextField testID="member-name" placeholder={t('grp.yourName')} value={name} onChangeText={(v) => setName(v.slice(0, 60))} />
      {taken ? (
        <Txt variant="caption" tone="amber" testID="name-taken">
          {t('grp.nameTaken', { name: name.trim() })}
        </Txt>
      ) : null}
      <Button
        testID="join-group"
        label={t('grp.join')}
        disabled={name.trim().length < 1}
        onPress={() => {
          haptics.success();
          joinSeat(code, name.trim());
        }}
      />
    </Card>
  );
}

/** Live `/ws/group/{code}` updates (no token): every change re-GETs the cart. */
function useGroupLive(code: string | null, open: boolean) {
  const qc = useQueryClient();
  const baseUrl = useServerConfig((s) => s.baseUrl);
  useEffect(() => {
    if (!code || !open) return;
    const socket = new GroupSocket({
      baseUrl,
      code,
      onUpdate: () => void qc.invalidateQueries({ queryKey: queryKeys.groupCart(code) }),
      onGone: () => void qc.invalidateQueries({ queryKey: queryKeys.groupCart(code) }),
    });
    socket.start();
    return () => socket.stop();
  }, [code, open, baseUrl, qc]);
}

export function GroupScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const qc = useQueryClient();
  const params = useLocalSearchParams<{ code: string }>();
  const raw = String(params.code ?? '');
  const isNew = raw.toLowerCase() === 'new';
  const code = isNew ? null : normaliseGroupCode(raw);
  const seat = useGroupSeat((s) => s.seat);
  const rememberKey = useGroupSeat((s) => s.rememberKey);
  const forgetKey = useGroupSeat((s) => s.forgetKey);
  const mine = seat && seat.code === code ? seat : null;
  const cartLines = useCart((s) => s.lines);
  const removeLine = useCart((s) => s.remove);
  const addresses = useAddresses();
  const fulfillment = usePrefs((s) => s.fulfillment);
  const tableNumber = usePrefs((s) => s.tableNumber);
  const [payOpen, setPayOpen] = useState(false);
  const [checkoutId] = useState(() => newClientOrderId());
  const [split, setSplit] = useState<{ token: string; orderId: number; shares: GroupSplitShare[] } | null>(null);

  const group = useQuery({
    queryKey: queryKeys.groupCart(code ?? ''),
    queryFn: () => fetchGroupCart(code ?? ''),
    enabled: !!code,
    // The socket pushes changes; a slow poll covers a dropped connection.
    refetchInterval: (q) => (q.state.data?.groupCart.status === 'OPEN' ? 30_000 : false),
  });
  const cart = group.data?.groupCart ?? null;
  useGroupLive(code, cart?.status === 'OPEN');

  const setCart = (res: GroupCartResponse) => qc.setQueryData(queryKeys.groupCart(code ?? ''), { groupCart: res.groupCart });

  const sync = useMutation({
    mutationFn: async () => {
      if (!mine || !code) throw new Error('not joined');
      const { bodies, skipped } = groupItemsFromCart(cartLines, mine.name);
      let added = 0;
      // One line per POST; each answer carries that line's edit key.
      for (const [i, body] of bodies.entries()) {
        const res = await addGroupItem(code, body);
        rememberKey(res.itemId, res.editKey);
        setCart(res);
        const line = cartLines.filter((l) => !l.isCombo)[i];
        if (line) removeLine(line.key);
        added += 1;
      }
      return { added, skipped };
    },
    onSuccess: ({ added, skipped }) => {
      haptics.success();
      toast(skipped ? t('grp.combosSkipped', { n: added }) : t('grp.picksIn'), skipped ? 'neutral' : 'success');
    },
    onError: (e) => {
      haptics.error();
      void qc.invalidateQueries({ queryKey: queryKeys.groupCart(code ?? '') });
      toast(errText(e, t('grp.addFailed')), 'error');
    },
  });

  const remove = useMutation({
    mutationFn: (itemId: number) => removeGroupItem(code ?? '', itemId, mine?.editKeys[itemId]),
    onSuccess: (res, itemId) => {
      haptics.tap();
      forgetKey(itemId);
      setCart(res);
    },
    onError: (e) => {
      haptics.error();
      toast(errText(e, t('grp.removeFailed')), 'error');
    },
  });

  const checkout = useMutation({
    mutationFn: (paymentMethod: PaymentMethod) => {
      if (!code || !cart) throw new Error('not host');
      const addr = (addresses.data ?? []).find((a) => a.isDefault) ?? addresses.data?.[0];
      return checkoutGroupCart(code, {
        clientOrderId: checkoutId,
        paymentMethod,
        addressId: cart.fulfillmentType === 'DELIVERY' ? addr?.id ?? null : null,
        tableNumber: cart.fulfillmentType === 'DINE_IN' ? tableNumber : null,
      });
    },
    onSuccess: (res) => {
      haptics.success();
      upsertOrderCache(qc, res.order);
      void qc.invalidateQueries({ queryKey: queryKeys.groupCart(code ?? '') });
      setPayOpen(false);
      setSplit({ token: formatToken(res.order.tokenNumber), orderId: res.order.id, shares: res.splitSummary });
    },
    onError: (e) => {
      haptics.error();
      toast(errText(e, t('grp.placeFailed')), 'error');
    },
  });

  if (isNew) {
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
        <ScreenHeader title={t('grp.title')} subtitle={t('grp.subtitle')} />
        <StartGroup />
      </View>
    );
  }

  const header = <ScreenHeader title={t('grp.title')} subtitle={code ? t('grp.codeSub', { code }) : undefined} />;

  if (!code || (group.isFetched && !cart)) {
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
        {header}
        <EmptyState
          icon={<Users size={28} color={c.accent} />}
          title={code ? t('grp.notFound') : t('grp.badCode')}
          body={t('grp.notFoundBody')}
          actionLabel={t('grp.startNew')}
          onAction={() => router.replace({ pathname: '/group/[code]', params: { code: 'new' } })}
        />
      </View>
    );
  }

  if (!cart) {
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
        {header}
        <View style={styles.body}>
          <Shimmer height={120} radius={radius.lg} />
          <Shimmer height={200} radius={radius.lg} />
        </View>
      </View>
    );
  }

  const host = cart.isHost;
  const me = mine ? participantFor(cart, mine.name) : null;
  const pendingTotal = cartPreviewTotal(cartLines);
  const totals = groupTotals(cart);
  const totalsError = groupTotalsError(cart);
  const groupTotal = totals?.grandTotal ?? cart.participants.reduce((n, p) => n + p.itemsTotal, 0);
  const hostName = cart.participants[0]?.participantName ?? '';
  const removable = removableLineIds(cart, mine?.editKeys ?? {});
  const within = checkBudget(cart.perPersonBudgetCap, me?.itemsTotal ?? 0, pendingTotal).ok;

  const share = () => {
    haptics.tap();
    void Share.share({ message: groupInviteMessage(cart.code, hostName, cart.perPersonBudgetCap) }).catch(() => undefined);
  };

  const paymentMethods: { method: PaymentMethod; label: string }[] =
    cart.fulfillmentType === 'DELIVERY'
      ? [
          { method: 'COD', label: t('pm.COD') },
          { method: 'ONLINE_UPI', label: 'UPI' },
        ]
      : [
          { method: 'PAY_AT_PICKUP', label: cart.fulfillmentType === 'DINE_IN' ? t('co.pay.table') : t('pm.PAY_AT_PICKUP') },
          { method: 'ONLINE_UPI', label: 'UPI' },
        ];

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
      {header}
      <ScrollView contentContainerStyle={styles.body}>
        <Card style={{ gap: space.sm }} testID="group-code-card">
          <Txt variant="micro" tone="muted">
            {t('grp.codeLabel')}
          </Txt>
          <View style={styles.row}>
            <Txt variant="display" tone="accent" tabular testID="group-code" style={{ flex: 1, letterSpacing: 2 }}>
              {cart.code}
            </Txt>
            <Button testID="share-group" label={t('rw.share')} size="md" variant="secondary" icon={<Share2 size={16} color={c.accent} />} onPress={share} />
          </View>
          <Txt variant="caption" tone="muted" tabular>
            {cart.participants.length === 1
              ? t('grp.peopleOne', { total: formatINR(groupTotal) })
              : t('grp.people', { n: cart.participants.length, total: formatINR(groupTotal) })}
            {cart.perPersonBudgetCap ? t('grp.each', { amount: formatINR(cart.perPersonBudgetCap) }) : ''}
          </Txt>
        </Card>

        {cart.status !== 'OPEN' ? (
          <Card testID="group-closed" style={{ gap: space.xs }}>
            <Txt variant="subheading">{cart.status === 'EXPIRED' ? t('grp.expired') : t('grp.ordered')}</Txt>
            {cart.orderId && host ? (
              <Button label={t('tracker.title')} size="md" onPress={() => router.replace({ pathname: '/tracker/[id]', params: { id: String(cart.orderId) } })} />
            ) : null}
          </Card>
        ) : !mine ? (
          <JoinForm code={cart.code} cart={cart} />
        ) : (
          <Card style={{ gap: space.sm }} testID="my-picks">
            <Txt variant="subheading">{t('grp.yourPicks', { name: mine.name })}</Txt>
            <BudgetBar budget={cart.perPersonBudgetCap} subtotal={(me?.itemsTotal ?? 0) + pendingTotal} />
            {cartLines.length ? (
              <Button
                testID="sync-picks"
                label={cartLines.length === 1 ? t('grp.addMyOne', { amount: formatINR(pendingTotal) }) : t('grp.addMy', { n: cartLines.length, amount: formatINR(pendingTotal) })}
                loading={sync.isPending}
                disabled={!within}
                onPress={() => sync.mutate()}
              />
            ) : (
              <Button
                testID="browse-menu"
                label={t('grp.pickMenu')}
                variant="secondary"
                size="md"
                icon={<ShoppingBag size={16} color={c.accent} />}
                onPress={() => router.push('/')}
              />
            )}
          </Card>
        )}

        {hasPicks(cart) ? (
          <Card style={{ gap: space.sm }} testID="group-picks">
            <Txt variant="subheading">{t('grp.everyone')}</Txt>
            {cart.participants
              .filter((p) => p.items.length)
              .map((p, i) => (
                <View key={p.participantName} style={{ gap: 4 }} testID={`participant-${i}`}>
                  {i > 0 ? <Divider /> : null}
                  <View style={styles.row}>
                    {i === 0 && p.participantName === hostName ? <Crown size={14} color={c.amber} /> : null}
                    <Txt variant="bodyStrong" style={{ flex: 1 }}>
                      {p.participantName}
                    </Txt>
                    <Txt variant="bodyStrong" tabular>
                      {formatINR(p.itemsTotal)}
                    </Txt>
                  </View>
                  {p.items.map((l) => (
                    <View key={l.id} style={styles.row}>
                      <Txt variant="caption" tone="muted" tabular style={{ flex: 1 }}>
                        {lineLabel(l)} · {formatINR(l.lineTotal)}
                        {l.note ? ` · ${l.note}` : ''}
                      </Txt>
                      {cart.status === 'OPEN' && removable.has(l.id) ? (
                        <Tap
                          testID={`remove-line-${l.id}`}
                          hitSlop={10}
                          accessibilityRole="button"
                          accessibilityLabel={t('grp.removeDish', { name: l.name ?? t('grp.dish') })}
                          onPress={() => remove.mutate(l.id)}
                        >
                          <X size={16} color={c.inkMuted} />
                        </Tap>
                      ) : null}
                    </View>
                  ))}
                </View>
              ))}
            {totalsError ? (
              <Txt variant="caption" tone="amber" testID="group-totals-error">
                {totalsError}
              </Txt>
            ) : null}
          </Card>
        ) : null}
      </ScrollView>

      {host && cart.status === 'OPEN' ? (
        <View style={[styles.footer, { backgroundColor: c.card, borderTopColor: c.hairline, paddingBottom: insets.bottom + space.sm }]}>
          <Button
            testID="group-checkout"
            label={t('grp.checkout', { amount: formatINR(groupTotal) })}
            disabled={!canCheckoutGroup(cart) || !!totalsError}
            onPress={() => setPayOpen(true)}
          />
        </View>
      ) : null}

      <Sheet visible={payOpen} onClose={() => setPayOpen(false)} title={t('grp.payTitle')} subtitle={t('grp.paySub')}>
        {paymentMethods.map((p) => (
          <Button
            key={p.method}
            testID={`group-pay-${p.method}`}
            label={p.label}
            variant="secondary"
            loading={checkout.isPending && checkout.variables === p.method}
            onPress={() => checkout.mutate(p.method)}
          />
        ))}
        {cart.fulfillmentType === 'DELIVERY' && fulfillment === 'DELIVERY' && !(addresses.data ?? []).length ? (
          <Txt variant="caption" tone="amber">
            {t('grp.needAddress')}
          </Txt>
        ) : null}
      </Sheet>

      <Sheet
        visible={!!split}
        onClose={() => {
          const id = split?.orderId;
          setSplit(null);
          if (id) router.replace({ pathname: '/tracker/[id]', params: { id: String(id) } });
        }}
        title={t('grp.split')}
        subtitle={split ? t('grp.splitSub', { token: split.token }) : undefined}
        testID="split-sheet"
      >
        {split?.shares.map((s, i) => (
          <View key={s.participantName} style={styles.row} testID={`split-${i}`}>
            <View style={{ flex: 1 }}>
              <Txt variant="bodyStrong">{s.participantName}</Txt>
              <Txt variant="caption" tone="muted" tabular>
                {t('grp.fees', { items: formatINR(s.itemsTotal), fees: formatINR(s.shareOfFeesAndTax) })}
              </Txt>
            </View>
            <Txt variant="bodyStrong" tabular>
              {formatINR(s.totalOwed)}
            </Txt>
          </View>
        ))}
        {split ? (
          <View style={{ gap: space.xs }}>
            <Button
              testID="split-whatsapp"
              label={t('grp.shareWa')}
              onPress={() =>
                void Linking.openURL(`${BrandConfig.support.whatsappShareBase}?text=${encodeURIComponent(splitShareMessage(split.token, split.shares))}`).catch(() =>
                  Share.share({ message: splitShareMessage(split.token, split.shares) }),
                )
              }
            />
            <Button
              testID="split-share"
              label={t('grp.shareOther')}
              variant="secondary"
              onPress={() => void Share.share({ message: splitShareMessage(split.token, split.shares) }).catch(() => undefined)}
            />
          </View>
        ) : null}
      </Sheet>
    </View>
  );
}

const styles = StyleSheet.create({
  body: { padding: space.md, gap: space.md, paddingBottom: space.xxl },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 32 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
  track: { height: 8, borderRadius: radius.pill, overflow: 'hidden' },
  footer: { paddingHorizontal: space.md, paddingTop: space.sm, borderTopWidth: 1 },
});
