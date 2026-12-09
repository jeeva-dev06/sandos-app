import { useMemo, useState } from 'react';
import { ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { ArrowLeft, Search, SearchX, X } from 'lucide-react-native';
import { searchItems } from '@/domain/filters';
import { useMenu } from '@/hooks/useCatalog';
import { useIstHour } from '@/hooks/useIstHour';
import { useMenuHandlers } from '@/hooks/useMenuHandlers';
import { useColors } from '@/theme/ThemeProvider';
import { fonts, radius, space } from '@/theme/tokens';
import { CustomizeSheet } from '@/components/menu/CustomizeSheet';
import { DishCard } from '@/components/menu/DishCard';
import { CartPillBar } from '@/components/cart/CartPillBar';
import { Chip, EmptyState, goBack, Tap, Txt } from '@/components/ui';

export function SearchScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const menu = useMenu();
  const istHour = useIstHour();
  const h = useMenuHandlers();
  const [query, setQuery] = useState('');
  const results = useMemo(() => searchItems(menu.items, query), [menu.items, query]);
  const suggestions = menu.items.filter((i) => i.isBestseller).slice(0, 6);

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas, paddingTop: insets.top }} testID="search-screen">
      <View style={styles.bar}>
        <Tap onPress={goBack} accessibilityLabel="Go back" style={styles.back}>
          <ArrowLeft size={22} color={c.ink} />
        </Tap>
        <View style={[styles.field, { backgroundColor: c.card, borderColor: c.accent }]}>
          <Search size={18} color={c.inkMuted} />
          <TextInput
            testID="search-input"
            autoFocus
            value={query}
            onChangeText={setQuery}
            placeholder="Search dishes, drinks, combos"
            placeholderTextColor={c.inkSubtle}
            selectionColor={c.accent}
            returnKeyType="search"
            style={[styles.input, { color: c.ink }]}
          />
          {query ? (
            <Tap onPress={() => setQuery('')} accessibilityLabel="Clear search" style={styles.clear}>
              <X size={16} color={c.inkMuted} />
            </Tap>
          ) : null}
        </View>
      </View>
      <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{ paddingHorizontal: space.md, paddingBottom: 140 }}>
        {!query ? (
          <View style={{ gap: space.sm, paddingTop: space.md }}>
            <Txt variant="micro" tone="muted">
              POPULAR RIGHT NOW
            </Txt>
            <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.xs }}>
              {suggestions.map((s) => (
                <Chip key={s.id} label={s.name} onPress={() => setQuery(s.name)} />
              ))}
              {menu.categories.map((cat) => (
                <Chip key={`c-${cat.id}`} label={cat.name} onPress={() => setQuery(cat.name)} />
              ))}
            </View>
          </View>
        ) : results.length === 0 ? (
          <EmptyState icon={<SearchX size={28} color={c.accent} />} title={`No matches for “${query}”`} body="Try a shorter word or a category name." />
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
  pill: { position: 'absolute', left: 0, right: 0, bottom: 0 },
});
