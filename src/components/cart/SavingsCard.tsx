import { StyleSheet, View } from 'react-native';
import { HandCoins } from 'lucide-react-native';
import type { QuoteResponse } from '@/api/types';
import { directSavingsMessage, totalSavings } from '@/domain/quote';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Txt } from '@/components/ui';
import { useT } from '@/i18n';

export function SavingsCard({ quote }: { quote: QuoteResponse }) {
  const c = useColors();
  const t = useT();
  const msg = directSavingsMessage(quote);
  const discounts = totalSavings(quote);
  if (!msg && discounts <= 0) return null;
  return (
    <View testID="savings-card" style={[styles.card, { backgroundColor: c.vegTint, borderColor: c.hairline }]}>
      <View style={[styles.icon, { backgroundColor: c.card }]}>
        <HandCoins size={20} color={c.veg} />
      </View>
      <View style={{ flex: 1, gap: 2 }}>
        {msg ? (
          <Txt variant="bodyStrong" color={c.veg} testID="direct-savings">
            {msg}
          </Txt>
        ) : null}
        {discounts > 0 ? (
          <Txt variant="caption" color={c.veg} tabular>
            Plus {formatINR(discounts)} in combo, promo & rewards savings on this order
          </Txt>
        ) : null}
        <Txt variant="caption" color={c.veg} testID="direct-savings-note">
          {t('direct.savingsNote')}
        </Txt>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { flexDirection: 'row', gap: space.sm, alignItems: 'center', borderRadius: radius.lg, padding: space.md, borderWidth: 1 },
  icon: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
});
