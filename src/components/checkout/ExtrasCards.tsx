import type { ReactNode } from 'react';
import { StyleSheet, Switch, View } from 'react-native';
import { BadgeCheck, Building2, Gift, Leaf, Minus, Plus, Ticket, UserRound, Wallet } from 'lucide-react-native';
import type { FulfillmentType, QuoteResponse } from '@/api/types';
import { MAX_EXTRA_DIPS, clampDips, GIFT_NOTE_MAX } from '@/domain/checkoutExtras';
import { isValidGstin } from '@/domain/passport';
import { useActivePlans, useWalletBalance } from '@/hooks/useFlagship';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { useCheckoutExtras } from '@/store/checkoutExtras';
import { usePassport } from '@/store/passport';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Card, Divider, Tap, TextField, Txt } from '@/components/ui';

function ToggleRow({
  testID,
  icon,
  title,
  hint,
  value,
  onChange,
  disabled,
}: {
  testID: string;
  icon?: ReactNode;
  title: string;
  hint?: string | null;
  value: boolean;
  onChange: (v: boolean) => void;
  disabled?: boolean;
}) {
  const c = useColors();
  return (
    <View style={styles.row}>
      {icon}
      <View style={{ flex: 1 }}>
        <Txt variant="bodyStrong">{title}</Txt>
        {hint ? (
          <Txt variant="caption" tone="muted" tabular>
            {hint}
          </Txt>
        ) : null}
      </View>
      <Switch
        testID={testID}
        accessibilityLabel={title}
        value={value}
        disabled={disabled}
        onValueChange={(v) => {
          haptics.select();
          onChange(v);
        }}
        trackColor={{ true: c.accent, false: c.hairline }}
        thumbColor={c.card}
      />
    </View>
  );
}

/** #8 Cutlery (off = eco default), sauces on the side, extra dips. */
export function KitchenExtrasCard({ quote }: { quote?: QuoteResponse }) {
  const c = useColors();
  const t = useT();
  const { cutlery, saucesOnSide, dips, patch } = useCheckoutExtras();
  const step = (d: number) => {
    const next = clampDips(dips + d);
    if (next !== dips) {
      haptics.tap();
      patch({ dips: next });
    }
  };
  return (
    <Card style={{ gap: space.sm }} testID="extras-card">
      <Txt variant="subheading">{t('checkout.extras')}</Txt>
      <ToggleRow
        testID="toggle-cutlery"
        icon={<Leaf size={18} color={cutlery ? c.inkMuted : c.veg} />}
        title={t('checkout.cutlery')}
        hint={cutlery ? null : t('checkout.cutleryHint')}
        value={cutlery}
        onChange={(v) => patch({ cutlery: v })}
      />
      <ToggleRow testID="toggle-sauces" title={t('checkout.saucesSide')} value={saucesOnSide} onChange={(v) => patch({ saucesOnSide: v })} />
      <View style={styles.row} testID="dips-stepper">
        <View style={{ flex: 1 }}>
          <Txt variant="bodyStrong">{t('checkout.dips')}</Txt>
          {quote?.extraDipsFee ? (
            <Txt variant="caption" tone="muted" tabular>
              {formatINR(quote.extraDipsFee)}
            </Txt>
          ) : null}
        </View>
        <View style={[styles.stepper, { borderColor: c.hairline }]}>
          <Tap testID="dips-minus" accessibilityLabel="Fewer dips" disabled={dips <= 0} onPress={() => step(-1)} style={styles.stepBtn}>
            <Minus size={16} color={dips <= 0 ? c.inkSubtle : c.accent} />
          </Tap>
          <Txt variant="bodyStrong" tabular testID="dips-count" style={{ minWidth: 20, textAlign: 'center' }}>
            {dips}
          </Txt>
          <Tap
            testID="dips-plus"
            accessibilityLabel="More dips"
            disabled={dips >= MAX_EXTRA_DIPS}
            onPress={() => step(1)}
            style={styles.stepBtn}
          >
            <Plus size={16} color={dips >= MAX_EXTRA_DIPS ? c.inkSubtle : c.accent} />
          </Tap>
        </View>
      </View>
    </Card>
  );
}

/** #9 Sandos Wallet split + Pass free delivery + Lunch Pack credit — all confirmed by /quote. */
export function WalletPlanCard({ quote, fulfillment }: { quote?: QuoteResponse; fulfillment: FulfillmentType }) {
  const c = useColors();
  const t = useT();
  const balance = useWalletBalance();
  const { pass, pack } = useActivePlans();
  const { useWallet, useMealPack, patch } = useCheckoutExtras();
  const showWallet = typeof balance === 'number' && balance > 0;
  const showPass = !!pass && fulfillment === 'DELIVERY';
  if (!showWallet && !showPass && !pack) return null;

  const walletHint =
    useWallet && quote?.walletApplied
      ? `${formatINR(quote.walletApplied)} applied · ${formatINR(Math.max(0, (balance ?? 0) - quote.walletApplied))} left`
      : t('checkout.walletBalance', { amount: formatINR(balance ?? 0) });
  const packLeft = quote?.mealsRemaining ?? pack?.mealsRemaining ?? 0;

  return (
    <Card style={{ gap: space.sm }} testID="wallet-plan-card">
      {showWallet ? (
        <ToggleRow
          testID="toggle-wallet"
          icon={<Wallet size={18} color={c.accent} />}
          title={t('checkout.wallet')}
          hint={walletHint}
          value={useWallet}
          onChange={(v) => patch({ useWallet: v })}
        />
      ) : null}
      {showWallet && (showPass || pack) ? <Divider /> : null}
      {showPass ? (
        <View style={[styles.badge, { backgroundColor: c.vegTint, borderColor: c.veg }]} testID="pass-badge">
          <BadgeCheck size={16} color={c.veg} />
          <Txt variant="caption" color={c.veg} style={{ flex: 1, fontWeight: '700' }}>
            {quote?.passFreeDelivery ? t('checkout.passFree') : 'Sandos Pass · checking free delivery…'}
          </Txt>
        </View>
      ) : null}
      {pack ? (
        <ToggleRow
          testID="toggle-mealpack"
          icon={<Ticket size={18} color={c.accent} />}
          title={t('checkout.mealPack')}
          hint={
            useMealPack && quote && quote.mealPackCreditApplied === false
              ? 'Not valid for this cart'
              : t('checkout.mealPackLeft', { n: String(packLeft) })
          }
          value={useMealPack}
          onChange={(v) => patch({ useMealPack: v })}
        />
      ) : null}
    </Card>
  );
}

/** #10 Order for someone else, #13 gift mode, #23 corporate GST invoice. */
export function RecipientGiftGstCard({ problems }: { problems: { field: string; message: string }[] }) {
  const c = useColors();
  const t = useT();
  const x = useCheckoutExtras();
  const passport = usePassport();
  const err = (f: string) => problems.find((p) => p.field === f)?.message;

  return (
    <Card style={{ gap: space.sm }} testID="recipient-card">
      <ToggleRow
        testID="toggle-someone-else"
        icon={<UserRound size={18} color={c.accent} />}
        title={t('checkout.someoneElse')}
        hint={x.forSomeoneElse ? 'The rider calls them, not you' : null}
        value={x.forSomeoneElse}
        onChange={(v) => x.patch({ forSomeoneElse: v })}
      />
      {x.forSomeoneElse ? (
        <View style={{ gap: space.xs }}>
          <TextField
            testID="recipient-name"
            placeholder="Recipient name"
            value={x.recipientName}
            onChangeText={(v) => x.patch({ recipientName: v.slice(0, 80) })}
            autoComplete="off"
          />
          <TextField
            testID="recipient-phone"
            placeholder="10-digit mobile"
            prefix={
              <Txt variant="bodyStrong" tone="muted">
                +91
              </Txt>
            }
            keyboardType="phone-pad"
            value={x.recipientPhone}
            onChangeText={(v) => x.patch({ recipientPhone: v.replace(/\D/g, '').slice(0, 10) })}
            maxLength={10}
            error={x.recipientName || x.recipientPhone ? err('recipient') : undefined}
          />
        </View>
      ) : null}
      <Divider />
      <ToggleRow
        testID="toggle-gift"
        icon={<Gift size={18} color={c.accent} />}
        title={t('checkout.gift')}
        value={x.gift}
        onChange={(v) => x.patch({ gift: v })}
      />
      {x.gift ? (
        <View style={{ gap: space.xs }}>
          <ToggleRow testID="toggle-hide-prices" title={t('checkout.giftHide')} value={x.hidePrices} onChange={(v) => x.patch({ hidePrices: v })} />
          <TextField
            testID="gift-note"
            placeholder={t('checkout.giftNote')}
            value={x.giftNote}
            onChangeText={(v) => x.patch({ giftNote: v.slice(0, GIFT_NOTE_MAX) })}
            maxLength={GIFT_NOTE_MAX}
            multiline
          />
        </View>
      ) : null}
      <Divider />
      <ToggleRow
        testID="toggle-gst"
        icon={<Building2 size={18} color={c.accent} />}
        title={t('checkout.gst')}
        value={x.gstInvoice}
        onChange={(v) =>
          // Pre-fill from the GST passport the first time it is switched on.
          x.patch(
            v && !x.companyName && !x.gstin
              ? { gstInvoice: true, companyName: passport.companyName, gstin: passport.gstin }
              : { gstInvoice: v },
          )
        }
      />
      {x.gstInvoice ? (
        <View style={{ gap: space.xs }}>
          <TextField
            testID="gst-company"
            placeholder={t('checkout.company')}
            value={x.companyName}
            onChangeText={(v) => x.patch({ companyName: v.slice(0, 120) })}
          />
          <TextField
            testID="gst-gstin"
            placeholder={`${t('checkout.gstin')} (15 characters)`}
            autoCapitalize="characters"
            value={x.gstin}
            onChangeText={(v) => x.patch({ gstin: v.toUpperCase().replace(/[^0-9A-Z]/g, '').slice(0, 15) })}
            maxLength={15}
            error={x.gstin.length === 15 && !isValidGstin(x.gstin) ? 'This GSTIN does not look right' : undefined}
          />
        </View>
      ) : null}
    </Card>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 48 },
  stepper: { flexDirection: 'row', alignItems: 'center', borderWidth: 1, borderRadius: radius.pill, gap: 2 },
  stepBtn: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  badge: { flexDirection: 'row', alignItems: 'center', gap: space.xs, padding: space.sm, borderRadius: radius.md, borderWidth: 1 },
});
