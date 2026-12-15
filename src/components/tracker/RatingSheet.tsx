import { useEffect, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { Camera, Star, ThumbsDown, ThumbsUp } from 'lucide-react-native';
import { uploadCustomerPhoto } from '@/api/endpoints';
import type { DishFeedbackInput, FulfillmentType, OrderLineSummary, ReviewBody } from '@/api/types';
import { DISH_FEEDBACK_TAGS } from '@/domain/orderExtras';
import { pickPhoto } from '@/lib/photos';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Button, Chip, DishImage, Sheet, Tap, TextField, Txt } from '@/components/ui';
import { useT } from '@/i18n';

export const REVIEW_TAGS = ['Hot & Fresh', 'Fast Delivery', 'Great Packaging', 'Generous Portions', 'Value for Money'] as const;

function Stars({ value, onChange, name, label }: { value: number; onChange: (n: number) => void; name: string; label: string }) {
  const c = useColors();
  const t = useT();
  return (
    <View style={{ gap: space.xs }}>
      <Txt variant="subheading">{label}</Txt>
      <View style={styles.stars} accessibilityRole="adjustable" accessibilityLabel={t('rate.starsA11y', { label, n: value })}>
        {[1, 2, 3, 4, 5].map((n) => (
          <Tap
            key={n}
            testID={`${name}-star-${n}`}
            accessibilityLabel={t(n > 1 ? 'rate.starsA11yN' : 'rate.starA11y', { n })}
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

/**
 * v4.0 `dishFeedback`: only dishes the customer voted on, keyed by the
 * line's numeric `menuItemId` (lines without one — combos — are skipped),
 * one entry per dish, ≤ 6 tags each, ≤ 30 entries.
 */
export function dishFeedbackBody(
  votes: Record<string, DishVote>,
  lines: readonly Pick<OrderLineSummary, 'id' | 'menuItemId'>[],
): DishFeedbackInput[] {
  const out: DishFeedbackInput[] = [];
  const seen = new Set<number>();
  for (const [lineId, v] of Object.entries(votes)) {
    const menuItemId = lines.find((l) => l.id === lineId)?.menuItemId;
    if (typeof menuItemId !== 'number' || seen.has(menuItemId)) continue;
    seen.add(menuItemId);
    out.push({ menuItemId, isPositive: v.thumbsUp, tags: v.tags.slice(0, 6) });
  }
  return out.slice(0, 30);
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
  const t = useT();
  const thumb = (up: boolean) => onChange(vote?.thumbsUp === up ? undefined : { thumbsUp: up, tags: vote?.tags ?? [] });
  return (
    <View style={{ gap: space.xs }} testID={`dish-feedback-${line.id}`}>
      <View style={styles.dishRow}>
        <Txt variant="bodyStrong" numberOfLines={1} style={{ flex: 1 }}>
          {line.name}
        </Txt>
        <Tap testID={`dish-up-${line.id}`} accessibilityLabel={t('rate.liked', { name: line.name })} haptic="select" onPress={() => thumb(true)} style={styles.thumb}>
          <ThumbsUp size={20} color={vote?.thumbsUp === true ? c.veg : c.inkSubtle} fill={vote?.thumbsUp === true ? c.vegTint : 'transparent'} />
        </Tap>
        <Tap testID={`dish-down-${line.id}`} accessibilityLabel={t('rate.disliked', { name: line.name })} haptic="select" onPress={() => thumb(false)} style={styles.thumb}>
          <ThumbsDown size={20} color={vote?.thumbsUp === false ? c.danger : c.inkSubtle} fill={vote?.thumbsUp === false ? c.dangerTint : 'transparent'} />
        </Tap>
      </View>
      {vote ? (
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
          {DISH_FEEDBACK_TAGS.map((tg) => (
            <Chip
              key={tg}
              testID={`dish-tag-${line.id}-${tg.replace(/\W+/g, '-').toLowerCase()}`}
              label={t(`tag.${tg}`)}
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
  const tr = useT();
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
      const up = await uploadCustomerPhoto(picked.photo);
      if (up) setPhotoUrl(up.url);
      else toast(tr('rate.photoUnavailable'), 'error');
    } catch {
      toast(tr('common.photoFailed'), 'error');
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
      title={tr('rate.title')}
      subtitle={tr('rate.sub')}
      testID="rating-sheet"
      footer={
        <Button
          testID="submit-review"
          label={tr('rate.submit')}
          disabled={food === 0}
          loading={busy}
          loadingLabel={tr('common.sending')}
          onPress={() =>
            onSubmit({
              foodRating: food,
              deliveryRating: fulfillment === 'DELIVERY' && delivery > 0 ? delivery : null,
              tags,
              comment: comment.trim() || null,
              // v4.0 keys only when used — a v3.x server sees the same body as before.
              ...(Object.keys(votes).length ? { dishFeedback: dishFeedbackBody(votes, lines) } : {}),
              ...(photoUrl ? { photos: [photoUrl] } : {}),
            })
          }
        />
      }
    >
      <Stars name="Food" label={tr('rate.food')} value={food} onChange={setFood} />
      {fulfillment === 'DELIVERY' ? <Stars name="Delivery" label={tr('rate.delivery')} value={delivery} onChange={setDelivery} /> : null}
      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
        {chips.map((t) => (
          <Chip
            key={t}
            label={tr(`tag.${t}`)}
            selected={tags.includes(t)}
            onPress={() => setTags((prev) => (prev.includes(t) ? prev.filter((x) => x !== t) : [...prev, t]))}
          />
        ))}
      </View>
      {lines.some((l) => typeof l.menuItemId === 'number') ? (
        <View style={{ gap: space.sm }} testID="dish-feedback">
          <Txt variant="subheading">{tr('rate.eachDish')}</Txt>
          {lines.filter((l) => typeof l.menuItemId === 'number').map((l) => (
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
      <TextField placeholder={tr('common.anythingElse')} value={comment} onChangeText={setComment} maxLength={280} multiline />
      {photoUrl ? (
        <View style={styles.dishRow} testID="review-photo-preview">
          <DishImage uri={photoUrl} size={56} />
          <Txt variant="caption" tone="veg" style={{ flex: 1 }}>
            {tr('common.photoAttached')}
          </Txt>
        </View>
      ) : (
        <Button testID="review-photo" label={tr('rate.addPhoto')} variant="ghost" size="md" loading={uploading} icon={<CameraIcon />} onPress={() => void attach()} />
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
