import { useEffect, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { Star } from 'lucide-react-native';
import type { FulfillmentType, ReviewBody } from '@/api/types';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Button, Chip, Sheet, Tap, TextField, Txt } from '@/components/ui';

export const REVIEW_TAGS = ['Hot & Fresh', 'Fast Delivery', 'Great Packaging', 'Generous Portions', 'Value for Money'] as const;

function Stars({ value, onChange, label }: { value: number; onChange: (n: number) => void; label: string }) {
  const c = useColors();
  return (
    <View style={{ gap: space.xs }}>
      <Txt variant="subheading">{label}</Txt>
      <View style={styles.stars} accessibilityRole="adjustable" accessibilityLabel={`${label}: ${value} of 5`}>
        {[1, 2, 3, 4, 5].map((n) => (
          <Tap
            key={n}
            testID={`${label}-star-${n}`}
            accessibilityLabel={`${n} star${n > 1 ? 's' : ''}`}
            haptic="select"
            onPress={() => onChange(n)}
            style={styles.star}
          >
            <Star size={32} color={n <= value ? c.amber : c.hairline} fill={n <= value ? c.amber : 'transparent'} />
          </Tap>
        ))}
      </View>
    </View>
  );
}

export function RatingSheet({
  visible,
  onClose,
  fulfillment,
  onSubmit,
  busy,
}: {
  visible: boolean;
  onClose: () => void;
  fulfillment: FulfillmentType;
  onSubmit: (body: ReviewBody) => void;
  busy?: boolean;
}) {
  const [food, setFood] = useState(0);
  const [delivery, setDelivery] = useState(0);
  const [tags, setTags] = useState<string[]>([]);
  const [comment, setComment] = useState('');

  useEffect(() => {
    if (!visible) {
      setFood(0);
      setDelivery(0);
      setTags([]);
      setComment('');
    }
  }, [visible]);

  const chips = fulfillment === 'DELIVERY' ? REVIEW_TAGS : REVIEW_TAGS.filter((t) => t !== 'Fast Delivery');
  return (
    <Sheet
      visible={visible}
      onClose={onClose}
      title="How was your meal?"
      subtitle="Your rating goes straight to the kitchen team"
      testID="rating-sheet"
      footer={
        <Button
          testID="submit-review"
          label="Submit rating"
          disabled={food === 0}
          loading={busy}
          loadingLabel="Sending…"
          onPress={() =>
            onSubmit({
              foodRating: food,
              deliveryRating: fulfillment === 'DELIVERY' && delivery > 0 ? delivery : null,
              tags,
              comment: comment.trim() || null,
            })
          }
        />
      }
    >
      <Stars label="Food" value={food} onChange={setFood} />
      {fulfillment === 'DELIVERY' ? <Stars label="Delivery" value={delivery} onChange={setDelivery} /> : null}
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
        {chips.map((t) => (
          <Chip
            key={t}
            label={t}
            selected={tags.includes(t)}
            onPress={() => setTags((prev) => (prev.includes(t) ? prev.filter((x) => x !== t) : [...prev, t]))}
          />
        ))}
      </View>
      <TextField placeholder="Anything else? (optional)" value={comment} onChangeText={setComment} maxLength={280} multiline />
    </Sheet>
  );
}

const styles = StyleSheet.create({
  stars: { flexDirection: 'row', gap: space.xxs },
  star: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
});
