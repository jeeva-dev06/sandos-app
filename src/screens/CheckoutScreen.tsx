import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ScrollView, StyleSheet, Switch, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Banknote,
  Bike,
  ChevronRight,
  CreditCard,
  Gift,
  MapPin,
  Pencil,
  Plus,
  ShoppingBag,
  Smartphone,
  Store,
  Tag as TagIcon,
  TicketPercent,
  Users,
  UtensilsCrossed,
  X,
} from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { placeOrder } from '@/api/endpoints';
import { DELIVERY_PRESETS, type PaymentMethod, type PlaceOrderBody } from '@/api/types';
import { remainingFor, toOrderLines, type CartLine } from '@/domain/cart';
import {
  INSTRUCTIONS_MAX,
  PRESET_LABEL,
  amountPayable,
  buildOrderExtras,
  buildQuoteExtras,
  dineInFees,
  extrasProblems,
  togglePreset,
} from '@/domain/checkoutExtras';
import { buildBillRows, freeDeliveryProgress } from '@/domain/quote';
import { slotInWindow } from '@/domain/scheduling';
import { SCHEDULE_CHOICES, scheduleLabel, scheduledForValue, type ScheduleChoice } from '@/domain/schedule';
import { upsertOrderCache, useAddresses, useIsAuthed, useSaveAddress } from '@/hooks/useAccount';
import { useMenu } from '@/hooks/useCatalog';
import { useCartActions } from '@/hooks/useCartActions';
import { useQuote } from '@/hooks/useQuote';
import { ensureServiceable, isUnserviceable, useServiceability, useSwitchToPickup } from '@/hooks/useServiceability';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { formatINR, formatToken } from '@/lib/format';
import { formatIstTime, parseIst } from '@/domain/time';
import { usePayment } from '@/store/payment';
import { cashMethodFor, isOnlineMethod, onlinePaymentAvailable } from '@/domain/payment';
import { PaymentInterruptedSheet, PaymentProgressLine, RazorpayGatewayHost, TestModeBadge } from '@/components/payment/PaymentUI';
import type { CustomerOrder } from '@/api/types';
import { activeFlashDropId, useCart } from '@/store/cart';
import { extrasSnapshot, useCheckoutExtras } from '@/store/checkoutExtras';
import { useGroupSeat } from '@/store/group';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { BillBreakdown } from '@/components/cart/BillBreakdown';
import { CouponWalletSheet } from '@/components/cart/CouponWalletSheet';
import { FreeDeliveryBar } from '@/components/cart/FreeDeliveryBar';
import { SavingsCard } from '@/components/cart/SavingsCard';
import { UpsellRail } from '@/components/cart/UpsellRail';
import { KitchenExtrasCard, RecipientGiftGstCard, WalletPlanCard } from '@/components/checkout/ExtrasCards';
import { TableSheet } from '@/components/dinein/TableSheet';
import { ServiceabilityNotice } from '@/components/kitchen/ServiceabilityNotice';
import { SnoozeBanner } from '@/components/SnoozeBanner';
import { addressIcon } from '@/components/menu/LocationSheet';
import { KOT_PRESETS } from '@/components/menu/CustomizeSheet';
import {
  Button,
  Card,
  Chip,
  Divider,
  EmptyState,
  ScreenHeader,
  Segmented,
  Sheet,
  Shimmer,
  Stepper,
  Tap,
  TextField,
  Txt,
  VegMark,
} from '@/components/ui';

const PAYMENTS: { method: PaymentMethod; label: string; hint: string; icon: typeof Banknote }[] = [
  { method: 'COD', label: 'Cash on Delivery', hint: 'Pay the rider in cash or UPI', icon: Banknote },
  { method: 'PAY_AT_PICKUP', label: 'Pay at Pickup', hint: 'Pay at the counter when you collect', icon: Store },
  { method: 'ONLINE_UPI', label: 'UPI', hint: 'GPay, PhonePe, Paytm & more · cards too', icon: Smartphone },
];

function CartLineRow({
  line,
  canIncrement,
  onIncrement,
  onDecrement,
  onEditTag,
}: {
  line: CartLine;
  canIncrement: boolean;
  onIncrement: () => void;
  onDecrement: () => void;
  onEditTag: () => void;
}) {
  const c = useColors();
  return (
    <View style={styles.line} testID={`line-${line.key}`}>
      <View style={{ paddingTop: 3 }}>
        <VegMark isVeg={line.isVeg} size={12} />
      </View>
      <View style={{ flex: 1, gap: 2 }}>
        <Txt variant="bodyStrong" numberOfLines={2}>
          {line.name}
        </Txt>
        {line.modifierLabels.length ? (
          <Txt variant="caption" tone="muted" numberOfLines={2}>
            {line.modifierLabels.join(' · ')}
          </Txt>
        ) : null}
        <Tap onPress={onEditTag} haptic="select" style={styles.tagBtn} testID={`tag-${line.key}`}>
          <TagIcon size={12} color={c.accent} />
          <Txt variant="caption" tone="accent">
            {line.itemTag ? `“${line.itemTag}”` : 'Tag for kitchen'}
          </Txt>
        </Tap>
      </View>
      <View style={{ alignItems: 'flex-end', gap: space.xs }}>
        <Stepper
          compact
          name={line.name}
          quantity={line.quantity}
          canIncrement={canIncrement}
          onAdd={onIncrement}
          onIncrement={onIncrement}
          onDecrement={onDecrement}
        />
        <Txt variant="bodyStrong" tabular>
          {formatINR(line.unitPrice * line.quantity)}
        </Txt>
      </View>
    </View>
  );
}

export function CheckoutScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const qc = useQueryClient();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const menu = useMenu();
  const { capOf, increment } = useCartActions();
  const cart = useCart();
  const t = useT();
  const { fulfillment, setFulfillment, addressId, setAddressId, tableNumber, setTableNumber, preorderAt, setPreorderAt } = usePrefs();
  const extras = useCheckoutExtras();
  const groupSeat = useGroupSeat((s) => s.seat);
  const quote = useQuote();
  const addresses = useAddresses();
  const saveAddress = useSaveAddress();

  const [walletOpen, setWalletOpen] = useState(false);
  const [addressOpen, setAddressOpen] = useState(false);
  const [tagKey, setTagKey] = useState<string | null>(null);
  const [tagDraft, setTagDraft] = useState('');
  const [schedule, setSchedule] = useState<ScheduleChoice>('ASAP');
  const [instructions, setInstructions] = useState('');
  const [payment, setPayment] = useState<PaymentMethod | null>(null);
  const [tableOpen, setTableOpen] = useState(false);
  const submitting = useRef(false);

  const store = menu.store;
  const q = quote.data;
  const selectedAddress = useMemo(() => {
    const list = addresses.data ?? [];
    return list.find((a) => a.id === addressId) ?? list.find((a) => a.isDefault) ?? list[0];
  }, [addresses.data, addressId]);

  const zone = useServiceability(store?.code, selectedAddress, fulfillment === 'DELIVERY' && authed);
  const unserviceable = fulfillment === 'DELIVERY' && isUnserviceable(zone.data);
  const switchToPickup = useSwitchToPickup();

  // Dine-in pays like pickup (counter or table), never cash-on-delivery.
  const payConfig = usePayment((s) => s.config);
  const payStep = usePayment((s) => s.step);
  const resumeUpi = usePayment((s) => s.resumeAfterSignIn);
  const payBusy = payStep.kind === 'placing' || payStep.kind === 'creating' || payStep.kind === 'awaiting' || payStep.kind === 'verifying';
  useEffect(() => {
    void usePayment.getState().loadConfig();
  }, []);

  const paymentOptions = PAYMENTS.filter((p) =>
    fulfillment === 'DELIVERY' ? p.method !== 'PAY_AT_PICKUP' : p.method !== 'COD',
  )
    .filter((p) => !isOnlineMethod(p.method) || onlinePaymentAvailable(payConfig))
    .map((p) =>
    fulfillment === 'DINE_IN' && p.method === 'PAY_AT_PICKUP'
      ? { ...p, label: 'Pay at Table', hint: 'Pay by cash or UPI when you’re done' }
      : p,
  );
  const paymentMethod: PaymentMethod =
    payment && paymentOptions.some((p) => p.method === payment) ? payment : fulfillment === 'DELIVERY' ? 'COD' : 'PAY_AT_PICKUP';

  /** The order is confirmed (cash placed, or online verified by the server): only now is the cart cleared. */
  const afterPlaced = useCallback(
    (placed: CustomerOrder) => {
      haptics.success();
      upsertOrderCache(qc, placed);
      void qc.invalidateQueries({ queryKey: ['orders'] });
      void useSession.getState().refreshProfile();
      cart.clear();
      useCheckoutExtras.getState().reset();
      setPreorderAt(null);
      usePayment.getState().reset();
      toast(`Order ${formatToken(placed.tokenNumber)} sent to the kitchen`, 'success');
      router.replace({ pathname: '/tracker/[id]', params: { id: String(placed.id) } });
    },
    [qc, cart, setPreorderAt],
  );

  /** Set each render once checkout can resume UPI; the effect below fires it after the sign-in. */
  const resumeRef = useRef<(() => void) | null>(null);
  useEffect(() => {
    if (resumeUpi && authed) resumeRef.current?.();
  });

  const order = useMutation({
    mutationFn: (body: PlaceOrderBody) => placeOrder(body),
    onSuccess: ({ order: placed }) => afterPlaced(placed),
    onError: (e, body) => {
      haptics.error();
      if (body.fulfillmentType === 'DINE_IN' && e instanceof ApiError && e.status === 422) {
        // A kitchen without dine-in (v3.x) rejects the type — offer the closest option.
        toast('Dine-in isn’t enabled at this kitchen yet — switched to Self-Pickup', 'error');
        setFulfillment('SELF_PICKUP');
        return;
      }
      toast(e instanceof ApiError ? e.detail : 'Could not place your order', 'error');
    },
    onSettled: () => {
      submitting.current = false;
    },
  });

  if (cart.lines.length === 0) {
    resumeRef.current = null;
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }}>
        <ScreenHeader title="Your cart" />
        <EmptyState
          icon={<ShoppingBag size={28} color={c.accent} />}
          title="Your cart is empty"
          body="Fresh from the Sandos kitchen — add something delicious."
          actionLabel="Browse the menu"
          onAction={() => router.replace('/')}
        />
      </View>
    );
  }

  const progress = q ? freeDeliveryProgress(q, store) : null;
  const priced = q ? dineInFees(q, fulfillment) : null;
  const bill = priced ? buildBillRows(priced, fulfillment, store) : null;
  const payable = priced ? amountPayable(priced) : 0;
  const problems = extrasProblems(extras, fulfillment, tableNumber);
  const preorderLabel = preorderAt ? formatIstTime(parseIst(preorderAt) ?? new Date()) : null;
  // v4.0 accepts DINE_IN everywhere; a v3.x kitchen answers 422 and the order falls back to pickup.
  const dineInOn = true;
  const points = customer?.loyaltyPoints ?? 0;
  const belowMin = fulfillment === 'DELIVERY' && !!store && !!q && q.subtotal < store.minDeliveryOrder;
  const needsAddress = fulfillment === 'DELIVERY' && authed && !selectedAddress;
  const closed = !!store && !store.isAcceptingOnlineOrders;

  let blocker: string | null = null;
  if (closed) blocker = t('checkout.blocked.closed');
  else if (belowMin && store) blocker = t('checkout.blocked.minimum', { amount: formatINR(store.minDeliveryOrder) });
  else if (needsAddress) blocker = t('checkout.blocked.address');
  else if (unserviceable) blocker = t('checkout.blocked.zone');
  else if (fulfillment !== 'DINE_IN' && !slotInWindow(preorderAt)) blocker = t('checkout.slotPassed');
  else if (problems[0]) blocker = problems[0].message;
  else if (!q) blocker = quote.isError ? t('checkout.blocked.price') : t('checkout.calculating');

  const payingOnline = isOnlineMethod(paymentMethod);

  /** Guests who chose UPI sign in with OTP and come straight back here; the cart is untouched. */
  const goSignIn = () => {
    if (payingOnline) usePayment.getState().requestSignIn();
    router.push({ pathname: '/auth', params: { reason: payingOnline ? 'upi' : 'checkout' } });
  };

  const submit = async (method: PaymentMethod = paymentMethod) => {
    if (!authed) {
      goSignIn();
      return;
    }
    if (submitting.current || order.isPending || payBusy || blocker || !store) return;
    submitting.current = true;
    if (fulfillment === 'DELIVERY' && selectedAddress) {
      // Re-validate the delivery zone right before the order leaves the phone.
      const result = await ensureServiceable(qc, store.code, selectedAddress);
      if (isUnserviceable(result)) {
        submitting.current = false;
        haptics.warn();
        toast('This address is outside the delivery zone — switch to Self-Pickup?', 'error');
        return;
      }
    }
    const body = buildBody(method);
    if (!body) {
      submitting.current = false;
      return;
    }
    if (isOnlineMethod(method)) {
      try {
        await usePayment.getState().start(body, authed, afterPlaced);
      } finally {
        submitting.current = false;
      }
      return;
    }
    order.mutate(body);
  };

  const buildBody = (method: PaymentMethod): PlaceOrderBody | null => {
    if (!store) return null;
    // Same id is reused on retries until the cart changes => idempotent placement.
    const clientOrderId = cart.ensureClientOrderId();
    return {
      clientOrderId,
      storeCode: store.code,
      fulfillmentType: fulfillment,
      paymentMethod: method,
      items: toOrderLines(cart.lines),
      offerCode: q?.appliedOfferCode ?? cart.offerCode,
      redeemPoints: cart.redeemPoints ? points : 0,
      addressId: fulfillment === 'DELIVERY' ? selectedAddress?.id ?? null : null,
      scheduledFor: fulfillment === 'DINE_IN' ? null : preorderAt ?? scheduledForValue(schedule),
      deliveryInstructions: fulfillment === 'DELIVERY' && instructions.trim() ? instructions.trim() : null,
      ...buildQuoteExtras(extrasSnapshot(extras), {
        fulfillment,
        tableNumber,
        flashDropId: activeFlashDropId(cart.flashDrop, cart.lines),
        signedIn: true,
      }),
      ...buildOrderExtras(extrasSnapshot(extras)),
    };
  };

  /** "Pay by cash instead": the unpaid online order is cancelled first, then a fresh cash order is placed. */
  const switchToCash = async () => {
    const released = await usePayment.getState().abandonPending();
    if (!released) {
      toast(t('razorpay.unverified'), 'error');
      return;
    }
    const cash = cashMethodFor(fulfillment);
    cart.resetClientOrderId();
    setPayment(cash);
    await submit(cash);
  };

  // Back from the OTP sign-in with UPI still chosen: carry on where it stopped, cart intact.
  resumeRef.current =
    authed && !blocker && !!store && !!q
      ? () => {
          const body = buildBody('ONLINE_UPI');
          if (body) void usePayment.getState().resume(body, true, afterPlaced);
        }
      : null;

  const appliedEligibility = q?.offerEligibility.find((e) => e.code.toUpperCase() === (q.appliedOfferCode ?? '').toUpperCase());
  const requestedButRejected =
    !!cart.offerCode && !!q && (q.appliedOfferCode ?? '').toUpperCase() !== cart.offerCode.toUpperCase();
  const rejectionReason = requestedButRejected
    ? q?.offerEligibility.find((e) => e.code.toUpperCase() === cart.offerCode)?.reason ?? 'This code is not valid for this cart'
    : null;

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="checkout-screen">
      <ScreenHeader title="Your cart" subtitle={store ? `${store.name} · direct from the kitchen` : undefined} />
      <ScrollView contentContainerStyle={styles.body} keyboardShouldPersistTaps="handled">
        <SnoozeBanner
          onlineOrdersPausedUntil={store?.onlineOrdersPausedUntil}
          onlinePauseReason={store?.onlinePauseReason}
          onSchedule={(timeIso) => {
            setPreorderAt(timeIso);
            toast('Order scheduled for when kitchen reopens!');
          }}
        />
        <Segmented
          testID="checkout-fulfillment"
          value={fulfillment}
          onChange={(f) => {
            setFulfillment(f);
            if (f === 'DINE_IN' && !tableNumber) setTableOpen(true);
          }}
          options={[
            { value: 'DELIVERY', label: t('mode.delivery'), icon: (a) => <Bike size={16} color={a ? c.accent : c.inkMuted} /> },
            { value: 'SELF_PICKUP', label: t('mode.pickup'), icon: (a) => <Store size={16} color={a ? c.accent : c.inkMuted} /> },
            ...(dineInOn
              ? [{ value: 'DINE_IN' as const, label: t('mode.dineIn'), icon: (a: boolean) => <UtensilsCrossed size={16} color={a ? c.accent : c.inkMuted} /> }]
              : []),
          ]}
        />

        {fulfillment === 'DELIVERY' && progress ? <FreeDeliveryBar progress={progress} /> : null}

        {authed ? (
          <Tap
            testID="cart-group-entry"
            onPress={() => router.push({ pathname: '/group/[code]', params: { code: groupSeat?.code ?? 'new' } })}
            scaleTo={0.99}
            style={[styles.groupPill, { backgroundColor: c.accentTint, borderColor: c.accent }]}
          >
            <Users size={16} color={c.accent} />
            <Txt variant="bodyStrong" tone="accent" style={{ flex: 1 }}>
              {groupSeat ? `Add these to group ${groupSeat.code}` : 'Ordering for a group? Split it by person'}
            </Txt>
            <ChevronRight size={16} color={c.accent} />
          </Tap>
        ) : null}

        <UpsellRail />

        <Card style={{ gap: space.md }}>
          {cart.lines.map((l, i) => (
            <View key={l.key} style={{ gap: space.md }}>
              {i > 0 ? <Divider /> : null}
              <CartLineRow
                line={l}
                canIncrement={remainingFor(cart.lines, l, capOf) > 0}
                onIncrement={() => increment(l.key, l.name)}
                onDecrement={() => cart.decrement(l.key)}
                onEditTag={() => {
                  setTagKey(l.key);
                  setTagDraft(l.itemTag ?? '');
                }}
              />
            </View>
          ))}
          <Divider dashed />
          <Tap onPress={() => router.back()} style={styles.addMore} haptic="tap">
            <Plus size={16} color={c.accent} />
            <Txt variant="bodyStrong" tone="accent">
              Add more items
            </Txt>
          </Tap>
        </Card>

        {q ? <SavingsCard quote={q} /> : <Shimmer height={64} radius={radius.lg} />}

        <Tap testID="open-wallet" onPress={() => setWalletOpen(true)} scaleTo={0.99} style={[styles.rowCard, { backgroundColor: c.card, borderColor: c.hairline }]}>
          <TicketPercent size={20} color={c.accent} />
          <View style={{ flex: 1 }}>
            {q?.appliedOfferCode ? (
              <>
                <Txt variant="bodyStrong" testID="applied-offer">
                  {q.appliedOfferCode} applied
                </Txt>
                <Txt variant="caption" tone="veg" tabular>
                  You save {formatINR(q.offerDiscount || appliedEligibility?.estimatedDiscount || 0)}
                </Txt>
              </>
            ) : (
              <>
                <Txt variant="bodyStrong">Apply coupon</Txt>
                <Txt variant="caption" tone={rejectionReason ? 'amber' : 'muted'}>
                  {rejectionReason ?? 'App-exclusive offers & promo codes'}
                </Txt>
              </>
            )}
          </View>
          {cart.offerCode ? (
            <Tap accessibilityLabel="Remove coupon" onPress={() => cart.setOfferCode(null)} style={styles.iconBtn}>
              <X size={18} color={c.inkMuted} />
            </Tap>
          ) : (
            <ChevronRight size={18} color={c.inkSubtle} />
          )}
        </Tap>

        {authed && points > 0 ? (
          <View style={[styles.rowCard, { backgroundColor: c.card, borderColor: c.hairline }]}>
            <Gift size={20} color={c.amber} />
            <View style={{ flex: 1 }}>
              <Txt variant="bodyStrong">Use Sandos Rewards</Txt>
              <Txt variant="caption" tone="muted" tabular>
                {points} points available
                {q?.loyaltyDiscount ? ` · saving ${formatINR(q.loyaltyDiscount)}` : ''}
              </Txt>
            </View>
            <Switch
              testID="redeem-toggle"
              value={cart.redeemPoints}
              onValueChange={(v) => {
                haptics.select();
                cart.setRedeemPoints(v);
              }}
              trackColor={{ true: c.accent, false: c.hairline }}
              thumbColor={c.card}
            />
          </View>
        ) : null}

        {fulfillment === 'DELIVERY' ? (
          <Card style={{ gap: space.sm }}>
            <Txt variant="subheading">Deliver to</Txt>
            {!authed ? (
              <Txt variant="caption" tone="muted">
                Sign in at the next step to pick a saved address.
              </Txt>
            ) : selectedAddress ? (
              <Tap testID="change-address" onPress={() => setAddressOpen(true)} style={styles.addr} scaleTo={0.99}>
                {addressIcon(selectedAddress.label, c.accent)}
                <View style={{ flex: 1 }}>
                  <Txt variant="bodyStrong">
                    {selectedAddress.label} · {selectedAddress.recipientName}
                  </Txt>
                  <Txt variant="caption" tone="muted" numberOfLines={2}>
                    {[selectedAddress.addressLine1, selectedAddress.addressLine2, selectedAddress.landmark, selectedAddress.city, selectedAddress.pincode]
                      .filter(Boolean)
                      .join(', ')}
                  </Txt>
                </View>
                <Txt variant="label" tone="accent" style={{ fontSize: 13 }}>
                  CHANGE
                </Txt>
              </Tap>
            ) : (
              <Button label="Add delivery address" variant="secondary" size="md" icon={<MapPin size={16} color={c.accent} />} onPress={() => router.push('/addresses')} />
            )}
            {unserviceable && zone.data ? <ServiceabilityNotice result={zone.data} pincode={selectedAddress?.pincode} pickupAvailable={!!store?.pickupEnabled} onSwitchToPickup={switchToPickup} /> : null}
            {selectedAddress ? (
              // Saved on the address (v4.0 `deliveryPresets`), so the rider sees them on this and every later order.
              <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
                {DELIVERY_PRESETS.map((p) => (
                  <Chip
                    key={p}
                    testID={`preset-${p}`}
                    label={PRESET_LABEL[p]}
                    selected={(selectedAddress.deliveryPresets ?? []).includes(p)}
                    onPress={() =>
                      saveAddress.mutate(
                        { id: selectedAddress.id, input: { deliveryPresets: togglePreset(selectedAddress.deliveryPresets, p) } },
                        { onError: (e) => toast(e instanceof ApiError ? e.detail : 'Could not save that preset', 'error') },
                      )
                    }
                  />
                ))}
              </View>
            ) : null}
            <TextField
              placeholder="Delivery instructions (gate code, landmark…)"
              value={instructions}
              onChangeText={setInstructions}
              maxLength={INSTRUCTIONS_MAX}
              testID="instructions"
            />
          </Card>
        ) : fulfillment === 'DINE_IN' ? (
          <Card style={{ gap: space.xs }} testID="dinein-preview">
            <Txt variant="subheading">{tableNumber ? t('checkout.table', { n: tableNumber }) : 'Pick your table'}</Txt>
            <Txt variant="caption" tone="veg">
              {t('checkout.dineInFree')}
            </Txt>
            <Button
              testID="change-table"
              label={tableNumber ? 'Change table' : 'Scan table QR or enter number'}
              variant="secondary"
              size="md"
              icon={<UtensilsCrossed size={16} color={c.accent} />}
              onPress={() => setTableOpen(true)}
            />
          </Card>
        ) : (
          <Card style={{ gap: space.xs }} testID="pickup-preview">
            <Txt variant="subheading">Pickup at the counter</Txt>
            <Txt variant="caption" tone="muted">
              {store ? `${store.name} · ${store.address}` : 'Your Sandos kitchen'}
            </Txt>
            <View style={[styles.tokenPreview, { backgroundColor: c.accentTint, borderColor: c.accent }]}>
              <Txt variant="micro" tone="accent">
                YOUR TOKEN
              </Txt>
              <Txt variant="display" tone="accent" tabular>
                #S-···
              </Txt>
              <Txt variant="caption" tone="muted" center>
                Issued the moment you place the order — show it at the counter.
              </Txt>
            </View>
          </Card>
        )}

        {fulfillment !== 'DINE_IN' ? (
          <Card style={{ gap: space.sm }}>
            <Txt variant="subheading">{fulfillment === 'DELIVERY' ? 'Deliver' : 'Ready'} by</Txt>
            <View style={{ flexDirection: 'row', gap: space.xs, flexWrap: 'wrap' }}>
              {preorderLabel ? (
                <Chip testID="schedule-preorder" label={t('preorder.chip', { time: preorderLabel })} selected onPress={() => setPreorderAt(null)} />
              ) : null}
              {SCHEDULE_CHOICES.map((s) => (
                <Chip
                  key={s}
                  testID={`schedule-${s}`}
                  label={s === 'ASAP' ? 'ASAP' : `${s}m · ${scheduleLabel(s)}`}
                  selected={!preorderLabel && schedule === s}
                  onPress={() => {
                    setPreorderAt(null);
                    setSchedule(s);
                  }}
                />
              ))}
            </View>
          </Card>
        ) : null}

        <KitchenExtrasCard />
        {authed ? <WalletPlanCard quote={q} fulfillment={fulfillment} /> : null}
        <RecipientGiftGstCard problems={problems} />

        <Card style={{ gap: space.xs }}>
          <Txt variant="subheading">Payment</Txt>
          {paymentOptions.map((p) => {
            const on = paymentMethod === p.method;
            const Icon = p.icon;
            return (
              <Tap
                key={p.method}
                testID={`pay-${p.method}`}
                accessibilityRole="radio"
                accessibilityState={{ checked: on }}
                onPress={() => setPayment(p.method)}
                haptic="select"
                scaleTo={0.99}
                style={[styles.pay, { borderColor: on ? c.accent : c.hairline, backgroundColor: on ? c.accentTint : c.card }]}
              >
                <Icon size={20} color={on ? c.accent : c.inkMuted} />
                <View style={{ flex: 1 }}>
                  <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
                    <Txt variant="bodyStrong">{p.label}</Txt>
                    {isOnlineMethod(p.method) ? <TestModeBadge /> : null}
                  </View>
                  <Txt variant="caption" tone="muted">
                    {p.hint}
                  </Txt>
                </View>
                <View style={[styles.radio, { borderColor: on ? c.accent : c.inkSubtle }]}>
                  {on ? <View style={[styles.radioDot, { backgroundColor: c.accent }]} /> : null}
                </View>
              </Tap>
            );
          })}
        </Card>

        {bill ? <BillBreakdown rows={bill} taxBreakdown={q?.taxBreakdown} stale={quote.isFetching} /> : <Shimmer height={240} radius={radius.lg} />}

        <Txt variant="caption" tone="subtle" center>
          Totals are calculated live by the Sandos kitchen server · ₹0 platform fee
        </Txt>
      </ScrollView>

      <View style={[styles.footer, { backgroundColor: c.card, borderTopColor: c.hairline, paddingBottom: insets.bottom + space.sm }]}>
        {authed && blocker && q ? (
          <Txt variant="caption" tone="amber" center testID="checkout-blocker">
            {blocker}
          </Txt>
        ) : null}
        <Button
          testID="place-order"
          label={
            !authed
              ? payingOnline
                ? t('razorpay.signInToPay')
                : `${t('checkout.signInToPlace')}${q ? ` · ${formatINR(q.grandTotal)}` : ''}`
              : q
                ? t('checkout.placeCta', { total: formatINR(payable) })
                : t('checkout.calculating')
          }
          loading={order.isPending || payBusy}
          loadingLabel={payBusy ? t('razorpay.opening') : t('checkout.sending')}
          disabled={authed && !!blocker}
          onPress={() => void submit()}
        />
        <PaymentProgressLine />
      </View>

      <PaymentInterruptedSheet
        onRetry={() => void usePayment.getState().retry()}
        onSwitchCash={() => void switchToCash()}
        onSignIn={goSignIn}
        cashAtCounter={fulfillment !== 'DELIVERY'}
      />
      <RazorpayGatewayHost />

      <TableSheet
        visible={tableOpen}
        onClose={() => setTableOpen(false)}
        storeCode={store?.code ?? null}
        onConfirmed={(tbl) => {
          setTableNumber(tbl);
          setTableOpen(false);
        }}
      />

      <CouponWalletSheet
        visible={walletOpen}
        onClose={() => setWalletOpen(false)}
        offers={menu.data?.offers ?? []}
        eligibility={q?.offerEligibility}
        appliedCode={q?.appliedOfferCode?.toUpperCase() ?? null}
        onApply={(code) => {
          cart.setOfferCode(code);
          haptics.success();
          setWalletOpen(false);
        }}
        onRemove={() => {
          cart.setOfferCode(null);
          setWalletOpen(false);
        }}
      />

      <Sheet visible={addressOpen} onClose={() => setAddressOpen(false)} title="Deliver to">
        {(addresses.data ?? []).map((a) => {
          const on = selectedAddress?.id === a.id;
          return (
            <Tap
              key={a.id}
              onPress={() => {
                setAddressId(a.id);
                setAddressOpen(false);
              }}
              style={[styles.pay, { borderColor: on ? c.accent : c.hairline, backgroundColor: c.card }]}
            >
              {addressIcon(a.label, on ? c.accent : c.inkMuted)}
              <View style={{ flex: 1 }}>
                <Txt variant="bodyStrong">{a.label}</Txt>
                <Txt variant="caption" tone="muted" numberOfLines={2}>
                  {a.addressLine1}, {a.city} {a.pincode}
                </Txt>
              </View>
            </Tap>
          );
        })}
        <Button
          label="Manage addresses"
          variant="ghost"
          size="md"
          icon={<Pencil size={16} color={c.accent} />}
          onPress={() => {
            setAddressOpen(false);
            router.push('/addresses');
          }}
        />
      </Sheet>

      <Sheet
        visible={tagKey !== null}
        onClose={() => setTagKey(null)}
        title="Tag for the kitchen"
        subtitle="Printed on the KOT so the right plate reaches the right person"
        footer={
          <Button
            testID="save-tag"
            label="Save tag"
            onPress={() => {
              if (tagKey) cart.setTag(tagKey, tagDraft);
              setTagKey(null);
            }}
          />
        }
      >
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
          {KOT_PRESETS.map((p) => (
            <Chip key={p} label={p} selected={tagDraft === p} onPress={() => setTagDraft(tagDraft === p ? '' : p)} />
          ))}
        </View>
        <TextField placeholder="Custom tag" value={tagDraft} onChangeText={(t) => setTagDraft(t.slice(0, 40))} maxLength={40} />
      </Sheet>
    </View>
  );
}

const styles = StyleSheet.create({
  body: { padding: space.md, gap: space.md, paddingBottom: space.xxl },
  line: { flexDirection: 'row', gap: space.sm, alignItems: 'flex-start' },
  tagBtn: { flexDirection: 'row', alignItems: 'center', gap: 4, alignSelf: 'flex-start', minHeight: 28 },
  addMore: { flexDirection: 'row', alignItems: 'center', gap: space.xs, minHeight: 40 },
  rowCard: { flexDirection: 'row', alignItems: 'center', gap: space.sm, padding: space.md, borderRadius: radius.lg, borderWidth: 1, minHeight: 64 },
  iconBtn: { width: 40, height: 40, alignItems: 'center', justifyContent: 'center' },
  addr: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 48 },
  tokenPreview: { marginTop: space.xs, borderRadius: radius.lg, borderWidth: 1, borderStyle: 'dashed', padding: space.md, alignItems: 'center', gap: 2 },
  pay: { flexDirection: 'row', alignItems: 'center', gap: space.sm, padding: space.sm, borderRadius: radius.md, borderWidth: 1, minHeight: 56 },
  radio: { width: 20, height: 20, borderRadius: 10, borderWidth: 2, alignItems: 'center', justifyContent: 'center' },
  radioDot: { width: 10, height: 10, borderRadius: 5 },
  groupPill: { flexDirection: 'row', alignItems: 'center', gap: space.xs, paddingHorizontal: space.md, minHeight: 48, borderRadius: radius.pill, borderWidth: 1 },
  footer: { paddingHorizontal: space.md, paddingTop: space.sm, borderTopWidth: 1, gap: space.xs },
});
