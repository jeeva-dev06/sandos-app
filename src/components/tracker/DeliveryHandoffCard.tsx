import { Linking, Platform, StyleSheet, View } from 'react-native';
import { Bike, Phone, ShieldCheck } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { pinDigits, riderName, riderTelUrl } from '@/domain/handoff';
import { toast } from '@/store/toast';
import { usePrefs } from '@/store/prefs';
import { translate } from '@/i18n';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius, space } from '@/theme/tokens';
import { Tap, Txt } from '@/components/ui';
import { useT } from '@/i18n';

/** Tabular monospace for the PIN so every digit sits in an identical cell. */
const MONO = Platform.select({ ios: 'Menlo', android: 'monospace', default: 'monospace' });

export async function callRider(phone: string | null | undefined): Promise<boolean> {
  const url = riderTelUrl(phone);
  if (!url) return false;
  try {
    await Linking.openURL(url);
    return true;
  } catch {
    toast(translate(usePrefs.getState().locale, 'tracker.callFailed'), 'error');
    return false;
  }
}

/** Rider identity + 1-tap call + the 4-digit handoff PIN (shown only while OUT_FOR_DELIVERY). */
export function DeliveryHandoffCard({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const name = riderName(order);
  const tel = riderTelUrl(order.deliveryPartnerPhone);
  const digits = pinDigits(order.deliveryPin);
  return (
    <View style={{ gap: space.sm }} testID="delivery-handoff">
      <View testID="rider-card" style={[styles.card, { backgroundColor: c.card, borderColor: c.hairline }, elevation(c, 2)]}>
        <View style={[styles.avatar, { backgroundColor: c.accentTint }]}>
          <Bike size={22} color={c.accent} />
        </View>
        <View style={{ flex: 1, gap: 2 }}>
          <Txt variant="micro" tone="muted">
            {t('handoff.onTheWayWith')}
          </Txt>
          <Txt variant="subheading" numberOfLines={1} testID="rider-name">
            {name}
          </Txt>
        </View>
        {tel ? (
          <Tap
            testID="call-rider"
            haptic="firm"
            accessibilityRole="button"
            accessibilityLabel={t('handoff.callA11y', { name })}
            onPress={() => void callRider(order.deliveryPartnerPhone)}
            style={[styles.call, { backgroundColor: c.accent }]}
          >
            <Phone size={16} color={c.onAccent} />
            <Txt variant="label" tone="onAccent" style={{ fontSize: 13 }}>
              {t('handoff.call')}
            </Txt>
          </Tap>
        ) : null}
      </View>

      {digits ? (
        <View
          testID="handoff-pin"
          accessible
          accessibilityRole="text"
          accessibilityLabel={t('handoff.sharePinA11y', { digits: digits.join(' ') })}
          style={[styles.pin, { backgroundColor: c.ink }]}
        >
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
            <ShieldCheck size={14} color={c.inverseInk} />
            <Txt variant="micro" tone="inverse">
              {t('handoff.sharePin')}
            </Txt>
          </View>
          <View style={styles.digits}>
            {digits.map((d, i) => (
              <View key={i} style={[styles.cell, { backgroundColor: c.accent }]}>
                <Txt
                  variant="display"
                  tone="onAccent"
                  tabular
                  style={{ fontFamily: MONO, fontWeight: '700', fontSize: 26, lineHeight: 32, letterSpacing: 0 }}
                  testID={`pin-digit-${i}`}
                >
                  {d}
                </Txt>
              </View>
            ))}
          </View>
          <Txt variant="caption" tone="inverse" style={{ opacity: 0.75 }} center>
            {t('handoff.readBack')}
          </Txt>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { flexDirection: 'row', alignItems: 'center', gap: space.sm, padding: space.md, borderRadius: radius.lg, borderWidth: 1 },
  avatar: { width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center' },
  call: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: space.md,
    minHeight: 40,
    borderRadius: radius.pill,
  },
  pin: { borderRadius: radius.lg, padding: space.md, gap: space.sm, alignItems: 'center' },
  digits: { flexDirection: 'row', gap: space.xs },
  cell: { width: 48, height: 56, borderRadius: radius.md, alignItems: 'center', justifyContent: 'center' },
});
