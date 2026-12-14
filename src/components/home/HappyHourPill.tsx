import { useEffect, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import AsyncStorage from '@react-native-async-storage/async-storage';
import { useQuery } from '@tanstack/react-query';
import { Sparkles, X } from 'lucide-react-native';
import { fetchStoreLive } from '@/api/v33';
import { Tap, Txt } from '@/components/ui';
import { happyHourCode, istDate, isPromoApplied, showPromoPill } from '@/domain/homeFilters';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { useCart } from '@/store/cart';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';

const DISMISS_KEY = 'sandos:promo-dismissed';

/**
 * The dismissible HAPPY15 pill: shown only while the branch's Happy Hour is live (GET /app/store-live).
 * One tap puts the code on the cart, so Checkout's quote applies it; dismissing hides it for the IST day.
 */
export function HappyHourPill({ storeCode }: { storeCode: string | null | undefined }) {
  const c = useColors();
  const t = useT();
  const offerCode = useCart((s) => s.offerCode);
  const setOfferCode = useCart((s) => s.setOfferCode);
  const [dismissed, setDismissed] = useState<string | null>(null);
  const live = useQuery({
    queryKey: ['store-live', storeCode],
    queryFn: () => fetchStoreLive(storeCode ?? undefined),
    enabled: !!storeCode,
    staleTime: 60_000,
    refetchInterval: 5 * 60_000,
  });

  useEffect(() => {
    void AsyncStorage.getItem(DISMISS_KEY).then(setDismissed).catch(() => undefined);
  }, []);

  const info = live.data?.happy_hour;
  const code = happyHourCode(info);
  const today = istDate();
  if (!code || !showPromoPill(code, dismissed, today)) return null;
  const applied = isPromoApplied(offerCode, null, code);

  const apply = () => {
    if (applied) return;
    setOfferCode(code);
    haptics.success();
    toast(t('promo.applied', { code, percent: info?.discount_percent ?? 15 }), 'success');
  };

  const dismiss = () => {
    const key = `${code}:${today}`;
    setDismissed(key);
    void AsyncStorage.setItem(DISMISS_KEY, key);
  };

  return (
    <View style={[styles.pill, { backgroundColor: c.accentTint, borderColor: c.hairline }]} testID="happy-hour-pill">
      <Tap testID="happy-hour-apply" onPress={apply} style={styles.main} scaleTo={0.98} accessibilityRole="button">
        <Sparkles size={16} color={c.accent} />
        <Txt variant="label" tone="accent" numberOfLines={1} style={{ flexShrink: 1 }}>
          {applied ? t('promo.appliedCode', { code }) : t('promo.apply', { code })}
        </Txt>
        {applied ? (
          <Txt variant="caption" tone="muted">
            {t('promo.inCart')}
          </Txt>
        ) : null}
      </Tap>
      <Tap testID="happy-hour-dismiss" onPress={dismiss} accessibilityLabel={t('promo.dismiss')} hitSlop={10} style={styles.close}>
        <X size={16} color={c.inkMuted} />
      </Tap>
    </View>
  );
}

const styles = StyleSheet.create({
  pill: { flexDirection: 'row', alignItems: 'center', borderRadius: radius.pill, borderWidth: 1, paddingLeft: space.md, minHeight: 44 },
  main: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: space.xs, minHeight: 44 },
  close: { width: 44, height: 44, alignItems: 'center', justifyContent: 'center' },
});
