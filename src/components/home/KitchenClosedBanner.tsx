import { StyleSheet, View } from 'react-native';
import { router } from 'expo-router';
import { CalendarClock, PauseCircle } from 'lucide-react-native';
import { preorderSlot, type KitchenState } from '@/domain/daypart';
import { formatIstTime, parseIst } from '@/domain/time';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { usePrefs } from '@/store/prefs';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Txt } from '@/components/ui';

/**
 * Never blocks browsing: when the kitchen is closed (or paused) the banner
 * explains when it opens and pre-selects the first pre-order slot.
 */
export function KitchenClosedBanner({ state, hasCart }: { state: KitchenState; hasCart: boolean }) {
  const c = useColors();
  const t = useT();
  const preorderAt = usePrefs((s) => s.preorderAt);
  const setPreorderAt = usePrefs((s) => s.setPreorderAt);
  if (state.kind === 'open') return null;

  const closed = state.kind === 'closed';
  const title = closed
    ? state.opensAtLabel
      ? t('home.closed.title', { time: state.opensAtLabel })
      : t('home.paused.title')
    : t('home.paused.title');
  const body = closed ? t('home.closed.body') : t('home.paused.body');
  const canPreorder = closed && !!state.opensAt;
  const picked = parseIst(preorderAt);

  const onPreorder = () => {
    if (!closed || !state.opensAt) return;
    const slot = preorderSlot(state.opensAt);
    setPreorderAt(slot);
    haptics.success();
    const at = parseIst(slot);
    toast(at ? t('preorder.setFor', { time: formatIstTime(at) }) : t('home.closed.cta'), 'success');
    if (hasCart) router.push('/checkout');
  };

  return (
    <View testID="preorder-banner" style={[styles.box, { backgroundColor: c.card, borderColor: c.hairline }]}>
      <View style={styles.row}>
        <View style={[styles.icon, { backgroundColor: c.amberTint }]}>
          {closed ? <CalendarClock size={18} color={c.amber} /> : <PauseCircle size={18} color={c.amber} />}
        </View>
        <View style={{ flex: 1, gap: 2 }}>
          <Txt variant="subheading" testID="preorder-title">
            {title}
          </Txt>
          <Txt variant="caption" tone="muted">
            {body}
          </Txt>
        </View>
      </View>
      {canPreorder ? (
        <Button
          testID="preorder-cta"
          size="sm"
          variant={picked ? 'secondary' : 'primary'}
          label={picked ? t('preorder.chip', { time: formatIstTime(picked) }) : t('home.closed.cta')}
          onPress={onPreorder}
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderRadius: radius.lg, borderWidth: 1, padding: space.md, gap: space.sm },
  row: { flexDirection: 'row', gap: space.sm, alignItems: 'flex-start' },
  icon: { width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center' },
});
