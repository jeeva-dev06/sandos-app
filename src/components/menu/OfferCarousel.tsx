import { ScrollView, StyleSheet, View } from 'react-native';
import { BadgePercent, Check } from 'lucide-react-native';
import type { Offer } from '@/api/types';
import { offerBadge, offerCondition, offerHeadline, visibleOffers } from '@/domain/offers';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius, space } from '@/theme/tokens';
import { Tag, Tap, Txt } from '@/components/ui';

export function OfferCarousel({
  offers,
  appliedCode,
  onApply,
}: {
  offers: Offer[];
  appliedCode: string | null;
  onApply: (offer: Offer) => void;
}) {
  const c = useColors();
  const list = visibleOffers(offers);
  if (list.length === 0) return null;
  return (
    <View style={{ gap: space.sm }}>
      <Txt variant="heading" style={{ paddingHorizontal: space.md }}>
        Offers for you
      </Txt>
      <ScrollView
        horizontal
        showsHorizontalScrollIndicator={false}
        contentContainerStyle={{ paddingHorizontal: space.md, gap: space.sm }}
        snapToInterval={280 + space.sm}
        decelerationRate="fast"
      >
        {list.map((o) => {
          const badge = offerBadge(o);
          const applied = appliedCode === o.code.toUpperCase();
          return (
            <View
              key={o.id}
              testID={`offer-${o.code}`}
              style={[styles.card, { backgroundColor: c.card, borderColor: badge ? c.accent : c.hairline }, elevation(c, 1)]}
            >
              <View style={styles.top}>
                <View style={[styles.icon, { backgroundColor: c.accentTint }]}>
                  <BadgePercent size={18} color={c.accent} />
                </View>
                {badge ? <Tag label={badge} tone="accent" solid /> : null}
              </View>
              <Txt variant="heading" numberOfLines={1} tabular>
                {offerHeadline(o)}
              </Txt>
              <Txt variant="caption" tone="muted" numberOfLines={2}>
                {o.title}
                {offerCondition(o) ? ` · ${offerCondition(o)}` : ''}
              </Txt>
              <View style={styles.bottom}>
                <View style={[styles.code, { borderColor: c.hairline }]}>
                  <Txt variant="micro" tone="muted" style={{ letterSpacing: 1.2 }}>
                    {o.code}
                  </Txt>
                </View>
                <Tap
                  testID={`apply-${o.code}`}
                  onPress={() => onApply(o)}
                  accessibilityLabel={applied ? `${o.code} applied` : `Apply ${o.code}`}
                  style={[styles.apply, { backgroundColor: applied ? c.vegTint : c.accentTint }]}
                >
                  {applied ? <Check size={14} color={c.veg} strokeWidth={3} /> : null}
                  <Txt variant="label" color={applied ? c.veg : c.accent} style={{ fontSize: 13 }}>
                    {applied ? 'APPLIED' : 'APPLY'}
                  </Txt>
                </Tap>
              </View>
            </View>
          );
        })}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  card: { width: 280, borderRadius: radius.xl, borderWidth: 1, padding: space.md, gap: 6 },
  top: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginBottom: 2 },
  icon: { width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center' },
  bottom: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', marginTop: 4 },
  code: { borderWidth: 1, borderStyle: 'dashed', borderRadius: 6, paddingHorizontal: space.xs, paddingVertical: 4 },
  apply: { flexDirection: 'row', alignItems: 'center', gap: 4, minHeight: 36, paddingHorizontal: space.sm, borderRadius: radius.md },
});
