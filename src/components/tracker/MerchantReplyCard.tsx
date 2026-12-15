import { StyleSheet, View } from 'react-native';
import { MessageSquareQuote, Star } from 'lucide-react-native';
import type { OrderReview } from '@/api/types';
import { formatIstStamp } from '@/domain/time';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Txt } from '@/components/ui';
import { useT } from '@/i18n';

/** The customer's own rating, and — when the branch has answered — a quiet "Reply from Sandos" note. */
export function MerchantReplyCard({ review }: { review: OrderReview }) {
  const c = useColors();
  const t = useT();
  const reply = (review.merchantReply ?? '').trim();
  return (
    <View testID="your-review" style={[styles.card, { backgroundColor: c.card, borderColor: c.hairline }]}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
        <Txt variant="micro" tone="muted">
          {t('review.yours')}
        </Txt>
        <View style={{ flexDirection: 'row', gap: 2 }} accessibilityLabel={t('review.outOf5', { n: review.foodRating })}>
          {[1, 2, 3, 4, 5].map((n) => (
            <Star key={n} size={13} color={c.amber} fill={n <= review.foodRating ? c.amber : 'transparent'} />
          ))}
        </View>
      </View>
      {review.comment ? (
        <Txt variant="body" tone="muted">
          “{review.comment}”
        </Txt>
      ) : null}
      {reply ? (
        <View testID="merchant-reply" style={[styles.reply, { backgroundColor: c.accentTint, borderLeftColor: c.accent }]}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
            <MessageSquareQuote size={14} color={c.accent} />
            <Txt variant="micro" tone="accent">
              {t('review.reply')}
            </Txt>
            {review.repliedAtIst ? (
              <Txt variant="caption" tone="subtle" tabular>
                · {formatIstStamp(review.repliedAtIst)}
              </Txt>
            ) : null}
          </View>
          <Txt variant="body">{reply}</Txt>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderRadius: radius.lg, borderWidth: 1, padding: space.md, gap: space.sm },
  reply: { borderRadius: radius.md, borderLeftWidth: 3, padding: space.sm, gap: 4 },
});
