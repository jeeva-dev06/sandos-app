import { useEffect, useMemo, useRef, useState } from 'react';
import { useLocalSearchParams } from 'expo-router';
import { ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { ArrowLeft, Mic, MicOff, Search, SearchX, X } from 'lucide-react-native';
import { searchItems } from '@/domain/filters';
import { useMenu } from '@/hooks/useCatalog';
import { useIstHour } from '@/hooks/useIstHour';
import { useMenuHandlers } from '@/hooks/useMenuHandlers';
import { useLocale, useLocalised } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { startVoiceSearch, voiceSupport } from '@/lib/voice';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { fonts, radius, space } from '@/theme/tokens';
import { CustomizeSheet } from '@/components/menu/CustomizeSheet';
import { DishCard } from '@/components/menu/DishCard';
import { CartPillBar } from '@/components/cart/CartPillBar';
import { Chip, EmptyState, goBack, Tap, Txt } from '@/components/ui';
import { useT } from '@/i18n';

export function SearchScreen() {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const menu = useMenu();
  const istHour = useIstHour();
  const h = useMenuHandlers();
  const [query, setQuery] = useState('');
  const [listening, setListening] = useState(false);
  const [voiceHint, setVoiceHint] = useState<string | null>(null);
  const stopRef = useRef<(() => void) | null>(null);
  const locale = useLocale();
  const L = useLocalised();
  useEffect(() => () => stopRef.current?.(), []);

  const onMic = async () => {
    if (listening) {
      stopRef.current?.();
      setListening(false);
      return;
    }
    const support = voiceSupport();
    if (!support.ok) {
      haptics.warn();
      setVoiceHint(support.message);
      toast(support.message);
      return;
    }
    haptics.firm();
    setVoiceHint(null);
    setListening(true);
    stopRef.current = await startVoiceSearch(locale, {
      onPartial: setQuery,
      onFinal: (text) => {
        setQuery(text);
        setListening(false);
      },
      onEnd: () => setListening(false),
      onError: (message) => {
        setListening(false);
        setVoiceHint(message);
      },
    });
  };

  // Opened from the Home mic: start listening straight away (once).
  const { voice } = useLocalSearchParams<{ voice?: string }>();
  const autoVoice = useRef(voice === '1');
  useEffect(() => {
    if (!autoVoice.current) return;
    autoVoice.current = false;
    void onMic();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  const results = useMemo(() => searchItems(menu.items, query), [menu.items, query]);
  const suggestions = menu.items.filter((i) => i.isBestseller).slice(0, 6);

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas, paddingTop: insets.top }} testID="search-screen">
      <View style={styles.bar}>
        <Tap onPress={goBack} accessibilityLabel={t('common.goBack')} style={styles.back}>
          <ArrowLeft size={22} color={c.ink} />
        </Tap>
        <View style={[styles.field, { backgroundColor: c.card, borderColor: c.accent }]}>
          <Search size={18} color={c.inkMuted} />
          <TextInput
            testID="search-input"
            autoFocus
            value={query}
            onChangeText={setQuery}
            placeholder={t('search.placeholder')}
            placeholderTextColor={c.inkSubtle}
            selectionColor={c.accent}
            returnKeyType="search"
            style={[styles.input, { color: c.ink }]}
          />
          {query ? (
            <Tap onPress={() => setQuery('')} accessibilityLabel={t('search.clear')} style={styles.clear}>
              <X size={16} color={c.inkMuted} />
            </Tap>
          ) : null}
          <Tap
            testID="voice-search"
            haptic={false}
            hitSlop={6}
            onPress={() => void onMic()}
            accessibilityRole="button"
            accessibilityLabel={listening ? t('search.voiceStop') : t('search.voiceStart')}
            accessibilityState={{ busy: listening }}
            style={[styles.mic, { backgroundColor: listening ? c.accent : c.accentTint }]}
          >
            {listening ? <MicOff size={16} color={c.onAccent} /> : <Mic size={16} color={c.accent} />}
          </Tap>
        </View>
      </View>
      {listening || voiceHint ? (
        <Txt variant="caption" tone={listening ? 'accent' : 'muted'} style={styles.voiceNote} testID="voice-hint">
          {listening ? t('search.listening') : voiceHint}
        </Txt>
      ) : null}
      <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{ paddingHorizontal: space.md, paddingBottom: 140 }}>
        {!query ? (
          <View style={{ gap: space.sm, paddingTop: space.md }}>
            <Txt variant="micro" tone="muted">
              {t('search.popular')}
            </Txt>
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
              {suggestions.map((s) => (
                <Chip key={s.id} label={L.name(s)} onPress={() => setQuery(L.name(s))} />
              ))}
              {menu.categories.map((cat) => (
                <Chip key={`c-${cat.id}`} label={L.name(cat)} onPress={() => setQuery(L.name(cat))} />
              ))}
            </View>
          </View>
        ) : results.length === 0 ? (
          <EmptyState icon={<SearchX size={28} color={c.accent} />} title={t('search.noMatch', { query })} body={t('search.noMatchBody')} />
        ) : (
          results.map((item) => (
            <DishCard
              key={item.id}
              item={item}
              category={menu.categoriesById.get(item.categoryId)}
              istHour={istHour}
              isFavorite={h.favIds.has(item.id)}
              onToggleFavorite={h.onToggleFavorite}
              onQuickAdd={h.onQuickAdd}
              onCustomize={h.onCustomize}
              onIncrementLine={h.onIncrementLine}
              onDecrementLine={h.onDecrementLine}
            />
          ))
        )}
      </ScrollView>
      <View style={[styles.pill, { paddingBottom: insets.bottom }]} pointerEvents="box-none">
        <CartPillBar />
      </View>
      <CustomizeSheet item={h.customizing} onClose={() => h.setCustomizing(null)} onConfirm={h.onConfirmCustomize} />
    </View>
  );
}

const styles = StyleSheet.create({
  bar: { flexDirection: 'row', alignItems: 'center', gap: space.xs, paddingHorizontal: space.xs, paddingVertical: space.xs },
  back: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  field: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.xs,
    minHeight: 48,
    borderRadius: radius.lg,
    borderWidth: 1.5,
    paddingHorizontal: space.sm,
    marginRight: space.xs,
  },
  input: { flex: 1, fontFamily: fonts.medium, fontSize: 15, paddingVertical: space.sm },
  clear: { width: 32, height: 32, alignItems: 'center', justifyContent: 'center' },
  mic: { width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center' },
  voiceNote: { paddingHorizontal: space.lg, paddingBottom: space.xs },
  pill: { position: 'absolute', left: 0, right: 0, bottom: 0 },
});
