import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { BadgePercent, Lock } from 'lucide-react-native';
import type { Offer, OfferEligibility } from '@/api/types';
import { buildWallet, offerCondition, offerHeadline } from '@/domain/offers';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Sheet, Tag, Tap, TextField, Txt } from '@/components/ui';
import { useT } from '@/i18n';

export function CouponWalletSheet({
  visible,
  onClose,
  offers,
  eligibility,
  appliedCode,
  onApply,
  onRemove,
}: {
  visible: boolean;
  onClose: () => void;
  offers: Offer[];
  eligibility: OfferEligibility[] | undefined;
  appliedCode: string | null;
  onApply: (code: string) => void;
  onRemove: () => void;
}) {
  const c = useColors();
  const t = useT();
  const [code, setCode] = useState('');
  const wallet = buildWallet(offers, eligibility, t);

  return (
    <Sheet visible={visible} onClose={onClose} title={t('coupon.title')} subtitle={t('coupon.sub')} testID="coupon-wallet">
      <View style={styles.manual}>
        <View style={{ flex: 1 }}>
          <TextField
            testID="coupon-input"
            placeholder={t('coupon.placeholder')}
            autoCapitalize="characters"
            autoCorrect={false}
            value={code}
            onChangeText={(v) => setCode(v.replace(/\s/g, '').toUpperCase().slice(0, 20))}
          />
        </View>
        <Button
          testID="coupon-apply-manual"
          label={t('coupon.apply')}
          size="md"
          variant="secondary"
          disabled={code.length < 3}
          onPress={() => {
            onApply(code);
            setCode('');
          }}
          style={{ minWidth: 88 }}
        />
      </View>

      {wallet.length === 0 ? (
        <Txt variant="body" tone="muted" center>
          {t('coupon.none')}
        </Txt>
      ) : null}

      {wallet.map((w) => {
        const applied = appliedCode === w.offer.code.toUpperCase();
        return (
          <View
            key={w.offer.id}
            testID={`wallet-${w.offer.code}`}
            style={[
              styles.card,
              { backgroundColor: c.card, borderColor: applied ? c.veg : c.hairline, opacity: w.eligible ? 1 : 0.85 },
            ]}
          >
            <View style={styles.head}>
              <View style={[styles.icon, { backgroundColor: w.eligible ? c.accentTint : c.cardSunken }]}>
                {w.eligible ? <BadgePercent size={18} color={c.accent} /> : <Lock size={16} color={c.inkMuted} />}
              </View>
              <View style={{ flex: 1, gap: 2 }}>
                <View style={{ flexDirection: 'row', gap: space.xs, alignItems: 'center', flexWrap: 'wrap' }}>
                  <Txt variant="bodyStrong" style={{ letterSpacing: 1 }}>
                    {w.offer.code}
                  </Txt>
                  {w.badge ? <Tag label={t('offer.appExclusive')} tone="accent" solid /> : null}
                </View>
                <Txt variant="subheading" tabular>
                  {offerHeadline(w.offer, t)}
                </Txt>
              </View>
              {w.eligible ? (
                <Tap
                  testID={`wallet-apply-${w.offer.code}`}
                  onPress={() => (applied ? onRemove() : onApply(w.offer.code))}
                  style={[styles.apply, { backgroundColor: applied ? c.vegTint : c.accentTint }]}
                >
                  <Txt variant="label" color={applied ? c.veg : c.accent} style={{ fontSize: 13 }}>
                    {applied ? t('coupon.removeCaps') : t('coupon.applyCaps')}
                  </Txt>
                </Tap>
              ) : null}
            </View>
            <Txt variant="caption" tone="muted">
              {w.offer.description || w.offer.title}
              {offerCondition(w.offer, t) ? ` · ${offerCondition(w.offer, t)}` : ''}
            </Txt>
            {w.eligible && w.eligibility?.estimatedDiscount ? (
              <Txt variant="caption" tone="veg" tabular>
                {t('coupon.youSave', { amount: formatINR(w.eligibility.estimatedDiscount) })}
              </Txt>
            ) : null}
            {!w.eligible && w.lockedReason ? (
              <Txt variant="caption" tone="amber" testID={`locked-${w.offer.code}`}>
                {w.lockedReason}
              </Txt>
            ) : null}
          </View>
        );
      })}
    </Sheet>
  );
}

const styles = StyleSheet.create({
  manual: { flexDirection: 'row', gap: space.sm, alignItems: 'flex-start' },
  card: { borderWidth: 1, borderRadius: radius.lg, padding: space.md, gap: 6 },
  head: { flexDirection: 'row', gap: space.sm, alignItems: 'center' },
  icon: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
  apply: { minHeight: 40, paddingHorizontal: space.sm, borderRadius: radius.md, justifyContent: 'center' },
});
