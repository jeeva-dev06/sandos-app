import { ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { Heart } from 'lucide-react-native';
import { useFavorites, useIsAuthed } from '@/hooks/useAccount';
import { useTabScreenBottomPadding } from '@/hooks/useBottomInset';
import { useMenu } from '@/hooks/useCatalog';
import { useIstHour } from '@/hooks/useIstHour';
import { useMenuHandlers } from '@/hooks/useMenuHandlers';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { CustomizeSheet } from '@/components/menu/CustomizeSheet';
import { DishCard } from '@/components/menu/DishCard';
import { SignInPrompt } from '@/components/SignInPrompt';
import { EmptyState, ListSkeleton, Txt } from '@/components/ui';

export function FavoritesScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const bottomPad = useTabScreenBottomPadding();
  const authed = useIsAuthed();
  const favorites = useFavorites();
  const menu = useMenu();
  const istHour = useIstHour();
  const h = useMenuHandlers();
  const items = (favorites.data?.menuItemIds ?? [])
    .map((id) => menu.itemsById.get(id))
    .filter((x): x is NonNullable<typeof x> => !!x);

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas, paddingTop: insets.top }} testID="favorites-screen">
      <View style={styles.header}>
        <Txt variant="display">Favourites</Txt>
        {authed && items.length ? (
          <Txt variant="caption" tone="muted">
            Synced across your devices · live kitchen stock
          </Txt>
        ) : null}
      </View>
      {!authed ? (
        <SignInPrompt
          icon={<Heart size={28} color={c.accent} />}
          title="Save the dishes you love"
          body="Sign in to heart dishes and add them in one tap next time."
          reason="favorites"
        />
      ) : favorites.isLoading ? (
        <ListSkeleton rows={3} height={140} />
      ) : items.length === 0 ? (
        <EmptyState
          icon={<Heart size={28} color={c.accent} />}
          title="No favourites yet"
          body="Tap the heart on any dish to keep it here."
          actionLabel="Explore the menu"
          onAction={() => router.navigate('/')}
        />
      ) : (
        <ScrollView contentContainerStyle={{ paddingHorizontal: space.md, paddingBottom: bottomPad }}>
          {items.map((item) => (
            <DishCard
              key={item.id}
              item={item}
              category={menu.categoriesById.get(item.categoryId)}
              istHour={istHour}
              isFavorite
              onToggleFavorite={h.onToggleFavorite}
              onQuickAdd={h.onQuickAdd}
              onCustomize={h.onCustomize}
              onIncrementLine={h.onIncrementLine}
              onDecrementLine={h.onDecrementLine}
            />
          ))}
        </ScrollView>
      )}
      <CustomizeSheet item={h.customizing} onClose={() => h.setCustomizing(null)} onConfirm={h.onConfirmCustomize} />
    </View>
  );
}

const styles = StyleSheet.create({
  header: { paddingHorizontal: space.md, paddingTop: space.sm, paddingBottom: space.xs, gap: 2 },
});
