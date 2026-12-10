import { useState } from 'react';
import { Linking, ScrollView, Share, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router, useLocalSearchParams } from 'expo-router';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Crown, Share2, ShoppingBag, Users } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { checkoutGroupCart, createGroupCart, fetchGroupCart, joinGroupCart, putGroupItems } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import type { GroupCart, GroupMembership, GroupSplitShare, PaymentMethod } from '@/api/types';
import { cartPreviewTotal, toOrderLines } from '@/domain/cart';
import {
  budgetFraction,
  canCheckoutGroup,
  checkBudget,
  groupInviteMessage,
  groupTag,
  isHostMember,
  membersWithPicks,
  normaliseGroupCode,
  roundedSplit,
  splitShareMessage,
} from '@/domain/group';
import { upsertOrderCache, useAddresses, useIsAuthed } from '@/hooks/useAccount';
import { useMenu } from '@/hooks/useCatalog';
import { haptics } from '@/lib/haptics';
import { formatINR, formatToken } from '@/lib/format';
import { useCart } from '@/store/cart';
import { useGroupSeat } from '@/store/group';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, Chip, Divider, EmptyState, ScreenHeader, Sheet, Shimmer, TextField, Txt } from '@/components/ui';

const BUDGETS = [null, 150, 250, 400] as const;

const errText = (e: unknown, fallback: string) => (e instanceof ApiError ? e.detail : fallback);

/** Live budget bar for one member. */
function BudgetBar({ budget, subtotal }: { budget: number | null; subtotal: number }) {
  const c = useColors();
  if (!budget) return null;
  const check = checkBudget(budget, subtotal);
  const fill = budgetFraction(budget, subtotal);
  return (
    <View style={{ gap: 4 }} testID="budget-bar">
      <View style={[styles.track, { backgroundColor: c.cardSunken }]}>
        <View style={{ width: `${fill * 100}%`, height: '100%', borderRadius: radius.pill, backgroundColor: check.ok ? c.accent : c.danger }} />
      </View>
      <Txt variant="caption" tone={check.ok ? 'muted' : 'amber'} tabular testID="budget-left">
        {check.ok ? `${formatINR(check.left ?? 0)} left of ${formatINR(budget)}` : `${formatINR(check.over)} over the ${formatINR(budget)} budget`}
      </Txt>
    </View>
  );
}

function StartGroup() {
  const c = useColors();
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
        fulfillmentType: fulfillment === 'DINE_IN' ? 'DINE_IN' : fulfillment,
        hostName: name.trim(),
        budgetPerPerson: budget,
      }),
    onSuccess: (m: GroupMembership) => {
      haptics.success();
      joinSeat({ code: m.cart.code, memberId: m.memberId, memberSecret: m.memberSecret, name: name.trim() });
      router.replace({ pathname: '/group/[code]', params: { code: m.cart.code } });
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError && e.status === 404 ? 'Group orders aren’t available at this kitchen yet' : errText(e, 'Could not start the group'), 'error');
    },
  });

  const start = () => {
    if (!authed) {
      router.push({ pathname: '/auth', params: { reason: 'group' } });
      return;
    }
    if (name.trim().length < 2 || !store) {
      haptics.warn();
      toast('Add your name so friends know whose group it is', 'error');
      return;
    }
    create.mutate();
  };

  const join = () => {
    const ok = normaliseGroupCode(code);
    if (!ok) {
      haptics.warn();
      toast('Group codes are 6 letters or numbers', 'error');
      return;
    }
    router.replace({ pathname: '/group/[code]', params: { code: ok } });
  };

  return (
    <ScrollView contentContainerStyle={styles.body} keyboardShouldPersistTaps="handled" testID="group-start">
      <Card style={{ gap: space.sm }}>
        <View style={styles.row}>
          <Users size={20} color={c.accent} />
          <Txt variant="subheading">Start a group order</Txt>
        </View>
        <Txt variant="caption" tone="muted">
          Everyone picks on their own phone. You check out once — each plate gets a name tag on the kitchen ticket.
        </Txt>
        <TextField testID="host-name" placeholder="Your name" value={name} onChangeText={(v) => setName(v.slice(0, 40))} />
        <Txt variant="label" tone="muted">
          Budget per person (optional)
        </Txt>
        <View style={styles.chips}>
          {BUDGETS.map((b) => (
            <Chip
              key={String(b)}
              testID={`budget-${b ?? 'none'}`}
              label={b ? formatINR(b) : 'No limit'}
              selected={budget === b}
              onPress={() => setBudget(b)}
            />
          ))}
        </View>
        <Button testID="start-group" label="Create group & get code" loading={create.isPending} onPress={start} />
      </Card>
      <Card style={{ gap: space.sm }}>
        <Txt variant="subheading">Have a code?</Txt>
        <TextField
          testID="join-code"
          placeholder="6-character code, e.g. K7Q2XM"
          autoCapitalize="characters"
          value={code}
          onChangeText={(v) => setCode(v.toUpperCase().slice(0, 8))}
        />
        <Button testID="go-join" label="Join group" variant="secondary" onPress={join} />
      </Card>
    </ScrollView>
  );
}

function JoinForm({ code, cart }: { code: string; cart: GroupCart }) {
  const customer = useSession((s) => s.customer);
  const joinSeat = useGroupSeat((s) => s.join);
  const qc = useQueryClient();
  const [name, setName] = useState(customer?.name ?? '');
  const join = useMutation({
    mutationFn: () => joinGroupCart(code, name.trim()),
    onSuccess: (m) => {
      haptics.success();
      joinSeat({ code, memberId: m.memberId, memberSecret: m.memberSecret, name: name.trim() });
      qc.setQueryData(queryKeys.groupCart(code), { cart: m.cart });
    },
    onError: (e) => {
      haptics.error();
      toast(errText(e, 'Could not join this group'), 'error');
    },
  });
  const host = cart.members.find((m) => m.isHost)?.name ?? 'A friend';
  return (
    <Card style={{ gap: space.sm }} testID="group-join">
      <Txt variant="subheading">Join {host}’s group</Txt>
      {cart.budgetPerPerson ? (
        <Txt variant="caption" tone="muted" tabular>
          Budget {formatINR(cart.budgetPerPerson)} per person
        </Txt>
      ) : null}
      <TextField testID="member-name" placeholder="Your name" value={name} onChangeText={(v) => setName(v.slice(0, 40))} />
      <Button
        testID="join-group"
        label="Join group"
        loading={join.isPending}
        disabled={name.trim().length < 2}
        onPress={() => join.mutate()}
      />
    </Card>
  );
}

export function GroupScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const qc = useQueryClient();
  const params = useLocalSearchParams<{ code: string }>();
  const raw = String(params.code ?? '');
  const isNew = raw.toLowerCase() === 'new';
  const code = isNew ? null : normaliseGroupCode(raw);
  const seat = useGroupSeat((s) => s.seat);
  const mine = seat && seat.code === code ? seat : null;
  const cartLines = useCart((s) => s.lines);
  const clearCart = useCart((s) => s.clear);
  const addresses = useAddresses();
  const fulfillment = usePrefs((s) => s.fulfillment);
  const [payOpen, setPayOpen] = useState(false);
  const [split, setSplit] = useState<{ token: string; orderId: number; shares: GroupSplitShare[] } | null>(null);

  const group = useQuery({
    queryKey: queryKeys.groupCart(code ?? ''),
    queryFn: () => fetchGroupCart(code ?? ''),
    enabled: !!code,
    // Live picks from everyone at the table.
    refetchInterval: (q) => (q.state.data?.cart.status === 'OPEN' ? 5_000 : false),
  });
  const cart = group.data?.cart ?? null;

  const sync = useMutation({
    mutationFn: () => {
      if (!mine || !code) throw new Error('not joined');
      const tagged = cartLines.map((l) => ({ ...l, itemTag: groupTag(mine.name) }));
      return putGroupItems(code, mine.memberId, mine.memberSecret, toOrderLines(tagged));
    },
    onSuccess: (res) => {
      haptics.success();
      qc.setQueryData(queryKeys.groupCart(code ?? ''), res);
      clearCart();
      toast('Your picks are in the group', 'success');
    },
    onError: (e) => {
      haptics.error();
      toast(errText(e, 'Could not add your picks'), 'error');
    },
  });

  const checkout = useMutation({
    mutationFn: (paymentMethod: PaymentMethod) => {
      if (!mine || !code || !cart) throw new Error('not host');
      const addr = (addresses.data ?? []).find((a) => a.isDefault) ?? addresses.data?.[0];
      return checkoutGroupCart(code, {
        memberSecret: mine.memberSecret,
        paymentMethod,
        addressId: cart.fulfillmentType === 'DELIVERY' ? addr?.id ?? null : null,
      });
    },
    onSuccess: (res) => {
      haptics.success();
      upsertOrderCache(qc, res.order);
      void qc.invalidateQueries({ queryKey: queryKeys.groupCart(code ?? '') });
      setPayOpen(false);
      setSplit({ token: formatToken(res.order.tokenNumber), orderId: res.order.id, shares: roundedSplit(res.split, res.order.grandTotal) });
    },
    onError: (e) => {
      haptics.error();
      toast(errText(e, 'Could not place the group order'), 'error');
    },
  });

  if (isNew) {
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
        <ScreenHeader title="Group order" subtitle="One order, everyone’s picks" />
        <StartGroup />
      </View>
    );
  }

  const header = <ScreenHeader title="Group order" subtitle={code ? `Code ${code}` : undefined} />;

  if (!code || (group.isFetched && !cart)) {
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
        {header}
        <EmptyState
          icon={<Users size={28} color={c.accent} />}
          title={code ? 'Group not found' : 'That code doesn’t look right'}
          body="Group orders need a 6-character code from the host. This kitchen may not offer group orders yet."
          actionLabel="Start a new group"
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

  const host = isHostMember(cart, mine?.memberId);
  const me = cart.members.find((m) => m.id === mine?.memberId);
  const pendingTotal = cartPreviewTotal(cartLines);
  const picks = membersWithPicks(cart);
  const groupTotal = picks.reduce((n, m) => n + m.subtotal, 0);
  const hostName = cart.members.find((m) => m.isHost)?.name ?? '';

  const share = () => {
    haptics.tap();
    void Share.share({ message: groupInviteMessage(cart.code, hostName, cart.budgetPerPerson) }).catch(() => undefined);
  };

  const paymentMethods: { method: PaymentMethod; label: string }[] =
    cart.fulfillmentType === 'DELIVERY'
      ? [
          { method: 'COD', label: 'Cash on Delivery' },
          { method: 'ONLINE_UPI', label: 'UPI' },
        ]
      : [
          { method: 'PAY_AT_PICKUP', label: cart.fulfillmentType === 'DINE_IN' ? 'Pay at Table' : 'Pay at Pickup' },
          { method: 'ONLINE_UPI', label: 'UPI' },
        ];

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="group-screen">
      {header}
      <ScrollView contentContainerStyle={styles.body}>
        <Card style={{ gap: space.sm }} testID="group-code-card">
          <Txt variant="micro" tone="muted">
            GROUP CODE
          </Txt>
          <View style={styles.row}>
            <Txt variant="display" tone="accent" tabular testID="group-code" style={{ flex: 1, letterSpacing: 4 }}>
              {cart.code}
            </Txt>
            <Button testID="share-group" label="Share" size="md" variant="secondary" icon={<Share2 size={16} color={c.accent} />} onPress={share} />
          </View>
          <Txt variant="caption" tone="muted" tabular>
            {cart.members.length} {cart.members.length === 1 ? 'person' : 'people'} · {formatINR(groupTotal)} so far
            {cart.budgetPerPerson ? ` · ${formatINR(cart.budgetPerPerson)} each` : ''}
          </Txt>
        </Card>

        {cart.status !== 'OPEN' ? (
          <Card testID="group-closed" style={{ gap: space.xs }}>
            <Txt variant="subheading">This group has been ordered</Txt>
            {cart.orderId && host ? (
              <Button label="Track order" size="md" onPress={() => router.replace({ pathname: '/tracker/[id]', params: { id: String(cart.orderId) } })} />
            ) : null}
          </Card>
        ) : !mine ? (
          <JoinForm code={cart.code} cart={cart} />
        ) : (
          <Card style={{ gap: space.sm }} testID="my-picks">
            <Txt variant="subheading">Your picks · {mine.name}</Txt>
            <BudgetBar budget={cart.budgetPerPerson} subtotal={(me?.subtotal ?? 0) + pendingTotal} />
            {cartLines.length ? (
              <Button
                testID="sync-picks"
                label={`Add my ${cartLines.length} ${cartLines.length === 1 ? 'pick' : 'picks'} · ${formatINR(pendingTotal)}`}
                loading={sync.isPending}
                disabled={!checkBudget(cart.budgetPerPerson, (me?.subtotal ?? 0) + pendingTotal).ok}
                onPress={() => sync.mutate()}
              />
            ) : (
              <Button
                testID="browse-menu"
                label="Pick from the menu"
                variant="secondary"
                size="md"
                icon={<ShoppingBag size={16} color={c.accent} />}
                onPress={() => router.push('/')}
              />
            )}
          </Card>
        )}

        {picks.length ? (
          <Card style={{ gap: space.sm }} testID="group-picks">
            <Txt variant="subheading">Everyone’s picks</Txt>
            {picks.map((m, i) => (
              <View key={m.id} style={{ gap: 4 }} testID={`member-${m.id}`}>
                {i > 0 ? <Divider /> : null}
                <View style={styles.row}>
                  {m.isHost ? <Crown size={14} color={c.amber} /> : null}
                  <Txt variant="bodyStrong" style={{ flex: 1 }}>
                    {m.name}
                  </Txt>
                  <Txt variant="bodyStrong" tabular>
                    {formatINR(m.subtotal)}
                  </Txt>
                </View>
                {m.items.map((l, j) => (
                  <Txt key={`${l.menuItemId}-${j}`} variant="caption" tone="muted" tabular>
                    {l.quantity} × {l.name} · {formatINR(l.lineTotal)}
                  </Txt>
                ))}
              </View>
            ))}
          </Card>
        ) : null}
      </ScrollView>

      {host && cart.status === 'OPEN' ? (
        <View style={[styles.footer, { backgroundColor: c.card, borderTopColor: c.hairline, paddingBottom: insets.bottom + space.sm }]}>
          <Button
            testID="group-checkout"
            label={`Checkout Group Order · ${formatINR(groupTotal)}`}
            disabled={!canCheckoutGroup(cart, mine?.memberId)}
            onPress={() => setPayOpen(true)}
          />
        </View>
      ) : null}

      <Sheet visible={payOpen} onClose={() => setPayOpen(false)} title="Pay for the group" subtitle="Each plate is tagged with its owner’s name on the KOT">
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
            Add a delivery address first.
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
        title="Split the bill"
        subtitle={split ? `Order ${split.token} is with the kitchen` : undefined}
        testID="split-sheet"
      >
        {split?.shares.map((s) => (
          <View key={s.memberId} style={styles.row} testID={`split-${s.memberId}`}>
            <Txt variant="bodyStrong" style={{ flex: 1 }}>
              {s.name}
            </Txt>
            <Txt variant="bodyStrong" tabular>
              {formatINR(s.amount)}
            </Txt>
          </View>
        ))}
        {split ? (
          <View style={{ gap: space.xs }}>
            <Button
              testID="split-whatsapp"
              label="Share on WhatsApp"
              onPress={() =>
                void Linking.openURL(`whatsapp://send?text=${encodeURIComponent(splitShareMessage(split.token, split.shares))}`).catch(() =>
                  Share.share({ message: splitShareMessage(split.token, split.shares) }),
                )
              }
            />
            <Button
              testID="split-share"
              label="Share via UPI / other apps"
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
