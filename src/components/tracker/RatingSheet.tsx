import { useEffect, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { Camera, Star, ThumbsDown, ThumbsUp } from 'lucide-react-native';
import { uploadCustomerPhoto } from '@/api/endpoints';
import type { DishRatingInput, FulfillmentType, OrderLineSummary, ReviewBody } from '@/api/types';
import { DISH_FEEDBACK_TAGS } from '@/domain/orderExtras';
import { pickPhoto } from '@/lib/photos';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Button, Chip, DishImage, Sheet, Tap, TextField, Txt } from '@/components/ui';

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

type DishVote = { thumbsUp: boolean; tags: string[] };

/** Only dishes the customer actually voted on are sent (private to the kitchen). */
export function dishRatingsBody(votes: Record<string, DishVote>): DishRatingInput[] {
  return Object.entries(votes).map(([orderLineId, v]) => ({ orderLineId, thumbsUp: v.thumbsUp, tags: v.tags }));
}

function DishFeedback({
  line,
  vote,
  onChange,
}: {
  line: OrderLineSummary;
  vote: DishVote | undefined;
  onChange: (v: DishVote | undefined) => void;
}) {
  const c = useColors();
  const thumb = (up: boolean) => onChange(vote?.thumbsUp === up ? undefined : { thumbsUp: up, tags: vote?.tags ?? [] });
  return (
    <View style={{ gap: space.xs }} testID={`dish-feedback-${line.id}`}>
      <View style={styles.dishRow}>
        <Txt variant="bodyStrong" numberOfLines={1} style={{ flex: 1 }}>
          {line.name}
        </Txt>
        <Tap testID={`dish-up-${line.id}`} accessibilityLabel={`Liked ${line.name}`} haptic="select" onPress={() => thumb(true)} style={styles.thumb}>
          <ThumbsUp size={20} color={vote?.thumbsUp === true ? c.veg : c.inkSubtle} fill={vote?.thumbsUp === true ? c.vegTint : 'transparent'} />
        </Tap>
        <Tap testID={`dish-down-${line.id}`} accessibilityLabel={`Didn’t like ${line.name}`} haptic="select" onPress={() => thumb(false)} style={styles.thumb}>
          <ThumbsDown size={20} color={vote?.thumbsUp === false ? c.danger : c.inkSubtle} fill={vote?.thumbsUp === false ? c.dangerTint : 'transparent'} />
        </Tap>
      </View>
      {vote ? (
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
          {DISH_FEEDBACK_TAGS.map((tg) => (
            <Chip
              key={tg}
              testID={`dish-tag-${line.id}-${tg.replace(/\W+/g, '-').toLowerCase()}`}
              label={tg}
              selected={vote.tags.includes(tg)}
              onPress={() => onChange({ ...vote, tags: vote.tags.includes(tg) ? vote.tags.filter((x) => x !== tg) : [...vote.tags, tg] })}
            />
          ))}
        </View>
      ) : null}
    </View>
  );
}

export function RatingSheet({
  visible,
  onClose,
  fulfillment,
  onSubmit,
  busy,
  lines = [],
}: {
  visible: boolean;
  onClose: () => void;
  fulfillment: FulfillmentType;
  lines?: OrderLineSummary[];
  onSubmit: (body: ReviewBody) => void;
  busy?: boolean;
}) {
  const [food, setFood] = useState(0);
  const [delivery, setDelivery] = useState(0);
  const [tags, setTags] = useState<string[]>([]);
  const [comment, setComment] = useState('');
  const [votes, setVotes] = useState<Record<string, DishVote>>({});
  const [photoUrl, setPhotoUrl] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);

  const attach = async () => {
    setUploading(true);
    try {
      const picked = await pickPhoto('library');
      if (!picked.ok) {
        if (!picked.cancelled && picked.message) toast(picked.message, 'error');
        return;
      }
      const up = await uploadCustomerPhoto(picked.photo, 'REVIEW');
      if (up) setPhotoUrl(up.url);
      else toast('Photo reviews aren’t available at this kitchen yet', 'error');
    } catch {
      toast('Could not upload the photo', 'error');
    } finally {
      setUploading(false);
    }
  };

  useEffect(() => {
    if (!visible) {
      setFood(0);
      setDelivery(0);
      setTags([]);
      setComment('');
      setVotes({});
      setPhotoUrl(null);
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
              // v4.0 keys only when used — a v3.x server sees the same body as before.
              ...(Object.keys(votes).length ? { dishRatings: dishRatingsBody(votes) } : {}),
              ...(photoUrl ? { photoUrl } : {}),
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
      {lines.length ? (
        <View style={{ gap: space.sm }} testID="dish-feedback">
          <Txt variant="subheading">Each dish (private to the kitchen)</Txt>
          {lines.map((l) => (
            <DishFeedback
              key={l.id}
              line={l}
              vote={votes[l.id]}
              onChange={(v) =>
                setVotes((prev) => {
                  const next = { ...prev };
                  if (v) next[l.id] = v;
                  else delete next[l.id];
                  return next;
                })
              }
            />
          ))}
        </View>
      ) : null}
      <TextField placeholder="Anything else? (optional)" value={comment} onChangeText={setComment} maxLength={280} multiline />
      {photoUrl ? (
        <View style={styles.dishRow} testID="review-photo-preview">
          <DishImage uri={photoUrl} size={56} />
          <Txt variant="caption" tone="veg" style={{ flex: 1 }}>
            Photo attached
          </Txt>
        </View>
      ) : (
        <Button testID="review-photo" label="Add a photo" variant="ghost" size="md" loading={uploading} icon={<CameraIcon />} onPress={() => void attach()} />
      )}
    </Sheet>
  );
}

function CameraIcon() {
  const c = useColors();
  return <Camera size={16} color={c.accent} />;
}

const styles = StyleSheet.create({
  dishRow: { flexDirection: 'row', alignItems: 'center', gap: space.xs, minHeight: 48 },
  thumb: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  stars: { flexDirection: 'row', gap: space.xxs },
  star: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
});
