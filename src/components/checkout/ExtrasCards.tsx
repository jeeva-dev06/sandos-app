import type { ReactNode } from 'react';
import { StyleSheet, Switch, View } from 'react-native';
import { BadgeCheck, Building2, Gift, Leaf, Ticket, UserRound, Wallet } from 'lucide-react-native';
import type { FulfillmentType, QuoteResponse } from '@/api/types';
import { COMPANY_NAME_MAX, DIP_OPTIONS, GIFT_NOTE_MAX, MAX_DIPS, RECIPIENT_NAME_MAX, dipLabel, toggleDip } from '@/domain/checkoutExtras';
import { isValidGstin } from '@/domain/passport';
import { useActivePlans, useWalletBalance } from '@/hooks/useFlagship';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { useCheckoutExtras } from '@/store/checkoutExtras';
import { usePassport } from '@/store/passport';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Card, Chip, Divider, TextField, Txt } from '@/components/ui';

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

/** #8 Cutlery (off = eco default), sauce on the side, dips by name (`dipSelections`, ≤ 5). */
export function KitchenExtrasCard() {
  const c = useColors();
  const t = useT();
  const { cutlery, sauceOnSide, dips, patch } = useCheckoutExtras();
  const pick = (name: string) => {
    const next = toggleDip(dips, name);
    if (next.length !== dips.length) {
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
      <ToggleRow testID="toggle-sauces" title={t('checkout.saucesSide')} value={sauceOnSide} onChange={(v) => patch({ sauceOnSide: v })} />
      <View style={{ gap: space.xs }} testID="dips-picker">
        <View style={styles.inline}>
          <Txt variant="bodyStrong" style={{ flex: 1 }}>
            {t('checkout.dips')}
          </Txt>
          <Txt variant="caption" tone="muted" tabular testID="dips-count">
            {dips.length}/{MAX_DIPS}
          </Txt>
        </View>
        <View style={styles.chips}>
          {DIP_OPTIONS.map((d) => {
            const on = dips.includes(d);
            return (
              <Chip
                key={d}
                testID={`dip-${d.replace(/\W+/g, '-').toLowerCase()}`}
                label={dipLabel(d, t)}
                selected={on}
                onPress={() => pick(d)}
              />
            );
          })}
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

  const used = quote?.walletAmountUsed ?? 0;
  const walletHint =
    useWallet && used > 0
      ? t('extras.walletApplied', { used: formatINR(used), left: formatINR(Math.max(0, (quote?.walletBalance ?? balance ?? 0) - used)) })
      : t('checkout.walletBalance', { amount: formatINR(balance ?? 0) });
  const packLeft = pack?.remainingMeals ?? 0;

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
            {quote?.deliveryFeeWaivedByPass ? t('checkout.passFree') : t('extras.passChecking')}
          </Txt>
        </View>
      ) : null}
      {pack ? (
        <ToggleRow
          testID="toggle-mealpack"
          icon={<Ticket size={18} color={c.accent} />}
          title={t('checkout.mealPack')}
          hint={
            useMealPack && quote && typeof quote.mealPackDiscount === 'number' && quote.mealPackDiscount <= 0
              ? t('extras.packInvalid')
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
        hint={x.forSomeoneElse ? t('extras.riderCallsThem') : null}
        value={x.forSomeoneElse}
        onChange={(v) => x.patch({ forSomeoneElse: v })}
      />
      {x.forSomeoneElse ? (
        <View style={{ gap: space.xs }}>
          <TextField
            testID="recipient-name"
            placeholder={t('extras.recipientName')}
            value={x.recipientName}
            onChangeText={(v) => x.patch({ recipientName: v.slice(0, RECIPIENT_NAME_MAX) })}
            autoComplete="off"
          />
          <TextField
            testID="recipient-phone"
            placeholder={t('extras.mobile10')}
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
            onChangeText={(v) => x.patch({ companyName: v.slice(0, COMPANY_NAME_MAX) })}
          />
          <TextField
            testID="gst-gstin"
            placeholder={t('extras.gstinChars', { label: t('checkout.gstin') })}
            autoCapitalize="characters"
            value={x.gstin}
            onChangeText={(v) => x.patch({ gstin: v.toUpperCase().replace(/[^0-9A-Z]/g, '').slice(0, 15) })}
            maxLength={15}
            error={x.gstin.length === 15 && !isValidGstin(x.gstin) ? t('extras.gstinBad') : undefined}
          />
        </View>
      ) : null}
    </Card>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 48 },
  inline: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
  badge: { flexDirection: 'row', alignItems: 'center', gap: space.xs, padding: space.sm, borderRadius: radius.md, borderWidth: 1 },
});
