import { StyleSheet, View } from 'react-native';
import { haptics } from '@/lib/haptics';
import { usePrefs, type Locale } from '@/store/prefs';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Tap, Txt } from '@/components/ui';

const OPTIONS: { value: Locale; label: string; a11y: string }[] = [
  { value: 'en', label: 'EN', a11y: 'English' },
  { value: 'ta', label: 'த', a11y: 'தமிழ் (Tamil)' },
];

/** Compact `EN | த` switch for the Home header. */
export function LanguagePill() {
  const c = useColors();
  const locale = usePrefs((s) => s.locale);
  const setLocale = usePrefs((s) => s.setLocale);
  return (
    <View testID="language-pill" accessibilityRole="radiogroup" style={[styles.track, { borderColor: c.hairline, backgroundColor: c.card }]}>
      {OPTIONS.map((o, i) => {
        const on = locale === o.value;
        return (
          <View key={o.value} style={styles.row}>
            {i > 0 ? <View style={[styles.sep, { backgroundColor: c.hairline }]} /> : null}
            <Tap
              testID={`lang-${o.value}`}
              haptic={false}
              hitSlop={{ top: 4, bottom: 4 }}
              accessibilityRole="radio"
              accessibilityState={{ selected: on }}
              accessibilityLabel={o.a11y}
              onPress={() => {
                if (on) return;
                haptics.select();
                setLocale(o.value);
              }}
              style={[styles.opt, on && { backgroundColor: c.accentTint }]}
            >
              <Txt variant="label" color={on ? c.accent : c.inkMuted} style={{ fontSize: 13 }}>
                {o.label}
              </Txt>
            </Tap>
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  track: { flexDirection: 'row', alignItems: 'center', height: 44, borderRadius: 22, borderWidth: 1, padding: 3 },
  row: { flexDirection: 'row', alignItems: 'center' },
  sep: { width: 1, height: 16 },
  opt: { minWidth: 34, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center', paddingHorizontal: space.xs },
});
