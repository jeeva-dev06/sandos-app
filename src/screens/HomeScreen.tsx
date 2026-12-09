import { useCallback, useMemo, useRef, useState } from 'react';
import {
  RefreshControl,
  ScrollView,
  StyleSheet,
  View,
  type LayoutChangeEvent,
  type NativeScrollEvent,
  type NativeSyntheticEvent,
  type ScrollViewInstance,
} from 'react-native';
import Animated, { Extrapolation, interpolate, useAnimatedStyle, useSharedValue } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { Bike, ChevronDown, CloudOff, Gift, Layers, Search, Store, UtensilsCrossed } from 'lucide-react-native';
import type { Offer } from '@/api/types';
import { availabilityOf, isOrderable } from '@/domain/availability';
import { FILTERS, matchesFilters, type FilterKey } from '@/domain/filters';
import { formatHour, isWithinHours } from '@/domain/time';
import { useAddresses, useIsAuthed, useOrders } from '@/hooks/useAccount';
import { useTabScreenBottomPadding } from '@/hooks/useBottomInset';
import { useActiveStore, useMenu, usePersistActiveStore, useStores } from '@/hooks/useCatalog';
import { kitchenPulse } from '@/domain/kitchen';
import { draftFor, useCartActions } from '@/hooks/useCartActions';
import { useIstHour } from '@/hooks/useIstHour';
import { useMenuHandlers } from '@/hooks/useMenuHandlers';
import { haptics } from '@/lib/haptics';
import { useCart } from '@/store/cart';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { elevation, radius, space } from '@/theme/tokens';
import { ComboBuilderSheet } from '@/components/menu/ComboBuilderSheet';
import { CustomizeSheet } from '@/components/menu/CustomizeSheet';
import { DirectAdvantageStrip } from '@/components/menu/DirectAdvantageStrip';
import { DishCard } from '@/components/menu/DishCard';
import { LocationSheet, storeFacts } from '@/components/menu/LocationSheet';
import { OfferCarousel } from '@/components/menu/OfferCarousel';
import { YourUsualStrip } from '@/components/menu/YourUsualStrip';
import { KitchenPulsePill } from '@/components/kitchen/KitchenPulsePill';
import { NotificationBell } from '@/components/notifications/NotificationBell';
import { Chip, EmptyState, HomeSkeleton, Segmented, Tap, Txt } from '@/components/ui';

export function HomeScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const bottomPad = useTabScreenBottomPadding();
  const menu = useMenu();
  const stores = useStores();
  usePersistActiveStore();
  const istHour = useIstHour();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const orders = useOrders();
  const addresses = useAddresses();
  const { fulfillment, setFulfillment, addressId } = usePrefs();
  const offerCode = useCart((s) => s.offerCode);
  const setOfferCode = useCart((s) => s.setOfferCode);
  const { add, addMany } = useCartActions();
  const h = useMenuHandlers();

  const [filters, setFilters] = useState<Set<FilterKey>>(new Set());
  const [comboOpen, setComboOpen] = useState(false);
  const [locationOpen, setLocationOpen] = useState(false);
  const [activeCat, setActiveCat] = useState<number | null>(null);
  const [refreshing, setRefreshing] = useState(false);

  const scrollRef = useRef<ScrollViewInstance>(null);
  const sectionY = useRef(new Map<number, number>());
  const stickyH = useRef(0);
  const headerH = useSharedValue(0);
  const scrollY = useSharedValue(0);
  const catStripRef = useRef<ScrollViewInstance>(null);

  const visibleSections = useMemo(
    () =>
      menu.sections
        .map((s) => ({ ...s, items: s.items.filter((i) => matchesFilters(i, filters)) }))
        .filter((s) => s.items.length > 0),
    [menu.sections, filters],
  );

  const liveStore = useActiveStore();
  const store = liveStore ?? menu.store;
  const pulse = kitchenPulse(store, fulfillment);
  const selectedAddress =
    addresses.data?.find((a) => a.id === addressId) ?? addresses.data?.find((a) => a.isDefault) ?? addresses.data?.[0];

  const onScroll = useCallback(
    (e: NativeSyntheticEvent<NativeScrollEvent>) => {
      const y = e.nativeEvent.contentOffset.y;
      scrollY.value = y;
      let current: number | null = null;
      for (const s of visibleSections) {
        const top = sectionY.current.get(s.category.id);
        if (top !== undefined && top - stickyH.current - 8 <= y) current = s.category.id;
      }
      if (current !== activeCat) setActiveCat(current);
    },
    [visibleSections, activeCat, scrollY],
  );

  const headerStyle = useAnimatedStyle(() => ({
    opacity: interpolate(scrollY.value, [0, 120], [1, 0], Extrapolation.CLAMP),
    transform: [{ translateY: interpolate(scrollY.value, [0, 120], [0, 24], Extrapolation.CLAMP) }],
  }));
  const stickyShadow = useAnimatedStyle(() => ({
    opacity: interpolate(scrollY.value, [headerH.value - 10, headerH.value + 10], [0, 1], Extrapolation.CLAMP),
  }));

  const toggleFilter = (key: FilterKey | 'combos') => {
    if (key === 'combos') {
      setComboOpen(true);
      return;
    }
    setFilters((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  const scrollToCategory = (id: number) => {
    const y = sectionY.current.get(id);
    if (y === undefined) return;
    haptics.select();
    scrollRef.current?.scrollTo({ y: Math.max(0, y - stickyH.current + 2), animated: true });
  };

  const onApplyOffer = (o: Offer) => {
    if (offerCode === o.code.toUpperCase()) {
      setOfferCode(null);
      toast(`${o.code} removed`);
      return;
    }
    setOfferCode(o.code);
    haptics.success();
    toast(`${o.code} will be applied at checkout`, 'success');
  };

  const onRefresh = async () => {
    setRefreshing(true);
    await Promise.allSettled([stores.refetch(), menu.refetch(), authed ? orders.refetch() : Promise.resolve()]);
    setRefreshing(false);
  };

  const greeting = customer?.name ? `Hi ${customer.name.split(' ')[0]}` : 'Order direct';
  const locationTitle =
    fulfillment === 'DELIVERY'
      ? selectedAddress
        ? `${selectedAddress.label} · ${selectedAddress.addressLine1}`
        : store
          ? `Delivering from ${store.name}`
          : 'Choose your kitchen'
      : store
        ? `Pickup · ${store.name}`
        : 'Choose your kitchen';

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="home-screen">
      <View style={{ height: insets.top, backgroundColor: c.canvas }} />
      <ScrollView
        ref={scrollRef}
        stickyHeaderIndices={[1]}
        onScroll={onScroll}
        scrollEventThrottle={16}
        showsVerticalScrollIndicator={false}
        contentContainerStyle={{ paddingBottom: bottomPad }}
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor={c.accent} colors={[c.accent]} />}
      >
        {/* 0 · Collapsing header */}
        <Animated.View
          style={[styles.header, headerStyle]}
          onLayout={(e: LayoutChangeEvent) => {
            headerH.value = e.nativeEvent.layout.height;
          }}
        >
          <View style={styles.topRow}>
            <Tap testID="location-button" onPress={() => setLocationOpen(true)} style={styles.locRow} scaleTo={0.99}>
              <View style={[styles.locIcon, { backgroundColor: c.accentTint }]}>
                {fulfillment === 'DELIVERY' ? <Bike size={18} color={c.accent} /> : <Store size={18} color={c.accent} />}
              </View>
              <View style={{ flex: 1 }}>
                <Txt variant="caption" tone="muted">
                  {greeting}
                </Txt>
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
                  <Txt variant="heading" numberOfLines={1} style={{ flexShrink: 1 }}>
                    {locationTitle}
                  </Txt>
                  <ChevronDown size={18} color={c.ink} />
                </View>
                {store && pulse ? (
                  <View style={styles.pulseRow}>
                    <KitchenPulsePill store={store} fulfillment={fulfillment} compact />
                    <Txt variant="caption" tone="muted" numberOfLines={1} tabular style={{ flexShrink: 1 }}>
                      {storeFacts(store, fulfillment, { withEta: false })}
                    </Txt>
                  </View>
                ) : store ? (
                  <Txt variant="caption" tone="muted" numberOfLines={1} tabular>
                    {storeFacts(store, fulfillment)}
                  </Txt>
                ) : null}
              </View>
            </Tap>
            {authed ? (
              <View style={styles.actionsRow}>
                <Tap
                  testID="loyalty-chip"
                  onPress={() => router.push('/rewards')}
                  accessibilityRole="button"
                  accessibilityLabel={`Sandos Rewards, ${customer?.loyaltyPoints ?? 0} points`}
                  style={[styles.loyalty, { backgroundColor: c.card, borderColor: c.hairline }]}
                >
                  <Gift size={14} color={c.accent} />
                  <Txt variant="label" tabular style={{ fontSize: 13 }}>
                    {customer?.loyaltyPoints ?? 0}
                  </Txt>
                </Tap>
                <NotificationBell />
              </View>
            ) : null}
          </View>
          <Segmented
            testID="fulfillment-toggle"
            value={fulfillment}
            onChange={setFulfillment}
            options={[
              { value: 'DELIVERY', label: 'Delivery', icon: (a) => <Bike size={16} color={a ? c.accent : c.inkMuted} /> },
              { value: 'SELF_PICKUP', label: 'Self-Pickup', icon: (a) => <Store size={16} color={a ? c.accent : c.inkMuted} /> },
            ]}
          />
          <DirectAdvantageStrip />
          {store && !store.isAcceptingOnlineOrders ? (
            <View style={[styles.closed, { backgroundColor: c.amberTint }]}>
              <Txt variant="caption" tone="amber">
                {store.name} isn’t taking online orders right now. Browse the menu — we’ll be back shortly.
              </Txt>
            </View>
          ) : null}
        </Animated.View>

        {/* 1 · Sticky search + filters + categories */}
        <View
          style={[styles.sticky, { backgroundColor: c.canvas }]}
          onLayout={(e) => {
            stickyH.current = e.nativeEvent.layout.height;
          }}
        >
          <Tap
            testID="search-bar"
            accessibilityRole="search"
            accessibilityLabel="Search dishes"
            onPress={() => router.push('/search')}
            scaleTo={0.99}
            style={[styles.search, { backgroundColor: c.card, borderColor: c.hairline }]}
          >
            <Search size={18} color={c.inkMuted} />
            <Txt variant="body" tone="subtle">
              Search “paneer sando”, “cold coffee”…
            </Txt>
          </Tap>
          <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chips}>
            {FILTERS.map((f) => (
              <Chip
                key={f.key}
                testID={`filter-${f.key}`}
                label={f.label}
                selected={f.key !== 'combos' && filters.has(f.key)}
                onPress={() => toggleFilter(f.key)}
                icon={f.key === 'combos' ? <Layers size={14} color={c.accent} /> : undefined}
              />
            ))}
          </ScrollView>
          {visibleSections.length > 1 ? (
            <ScrollView ref={catStripRef} horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.cats}>
              {visibleSections.map((s) => {
                const on = (activeCat ?? visibleSections[0]?.category.id) === s.category.id;
                return (
                  <Tap
                    key={s.category.id}
                    testID={`cat-${s.category.id}`}
                    onPress={() => scrollToCategory(s.category.id)}
                    haptic={false}
                    scaleTo={0.96}
                    style={[styles.cat, { borderBottomColor: on ? c.accent : 'transparent' }]}
                  >
                    <Txt variant="bodyStrong" color={on ? c.accent : c.inkMuted}>
                      {s.category.name}
                    </Txt>
                  </Tap>
                );
              })}
            </ScrollView>
          ) : null}
          <Animated.View style={[styles.stickyEdge, { backgroundColor: c.hairline }, elevation(c, 1), stickyShadow]} />
        </View>

        {/* 2+ · Content */}
        {authed && orders.data?.yourUsual?.length ? (
          <View style={styles.block}>
            <YourUsualStrip
              usual={orders.data.yourUsual}
              itemsById={menu.itemsById}
              onReorder={(item) => {
                if (item.modifierGroups.length) h.setCustomizing(item);
                else if (add(draftFor(item)).ok) {
                  haptics.success();
                  toast(`${item.name} added`, 'success');
                }
              }}
            />
          </View>
        ) : null}

        {menu.data ? (
          <View style={styles.block}>
            <OfferCarousel offers={menu.data.offers} appliedCode={offerCode} onApply={onApplyOffer} />
          </View>
        ) : null}

        {menu.data && menu.categories.length >= 3 ? (
          <Tap
            testID="combo-banner"
            onPress={() => setComboOpen(true)}
            scaleTo={0.98}
            style={[styles.combo, { backgroundColor: c.accentTint, borderColor: c.hairline }]}
          >
            <View style={[styles.comboIcon, { backgroundColor: c.card }]}>
              <Layers size={22} color={c.accent} />
            </View>
            <View style={{ flex: 1 }}>
              <Txt variant="subheading">Build a Smart Combo</Txt>
              <Txt variant="caption" tone="muted">
                Main + Side + Beverage · save up to ₹65
              </Txt>
            </View>
            <Txt variant="label" tone="accent">
              BUILD
            </Txt>
          </Tap>
        ) : null}

        {menu.isLoading && !menu.data ? (
          <HomeSkeleton />
        ) : menu.isError ? (
          <EmptyState
            icon={<CloudOff size={28} color={c.accent} />}
            title="Can’t reach the kitchen"
            body="Check your connection and pull to refresh."
            actionLabel="Try again"
            onAction={menu.refetch}
          />
        ) : visibleSections.length === 0 && menu.data ? (
          <EmptyState
            icon={<UtensilsCrossed size={28} color={c.accent} />}
            title="No dishes match"
            body="Try removing a filter to see more of the menu."
            actionLabel="Clear filters"
            onAction={() => setFilters(new Set())}
          />
        ) : null}

        {visibleSections.map((s) => {
          const windowNote =
            !isWithinHours(s.category.availableFromHour, s.category.availableToHour, istHour) && s.category.availableFromHour != null
              ? `Available from ${formatHour(s.category.availableFromHour)}`
              : null;
          const orderableCount = s.items.filter((i) => isOrderable(availabilityOf(i, s.category, istHour))).length;
          return (
            <View
              key={s.category.id}
              testID={`section-${s.category.id}`}
              style={styles.section}
              onLayout={(e) => sectionY.current.set(s.category.id, e.nativeEvent.layout.y)}
            >
              <View style={styles.sectionHead}>
                <Txt variant="title">{s.category.name}</Txt>
                <Txt variant="caption" tone="muted" tabular>
                  {windowNote ?? `${orderableCount} available`}
                </Txt>
              </View>
              {s.items.map((item) => (
                <DishCard
                  key={item.id}
                  item={item}
                  category={s.category}
                  istHour={istHour}
                  isFavorite={h.favIds.has(item.id)}
                  onToggleFavorite={h.onToggleFavorite}
                  onQuickAdd={h.onQuickAdd}
                  onCustomize={h.onCustomize}
                  onIncrementLine={h.onIncrementLine}
                  onDecrementLine={h.onDecrementLine}
                />
              ))}
            </View>
          );
        })}

        {menu.data ? (
          <Txt variant="caption" tone="subtle" center style={{ marginTop: space.xl, paddingHorizontal: space.xl }}>
            Prices are live from the Sandos kitchen and include no platform fee. GST applies at checkout.
          </Txt>
        ) : null}
      </ScrollView>

      <CustomizeSheet item={h.customizing} onClose={() => h.setCustomizing(null)} onConfirm={h.onConfirmCustomize} />
      <ComboBuilderSheet
        visible={comboOpen}
        onClose={() => setComboOpen(false)}
        categories={menu.categories}
        items={menu.items}
        istHour={istHour}
        onAdd={(draft) => {
          const added = addMany([draft]);
          if (added > 0) {
            haptics.success();
            toast('Combo added — savings applied at checkout', 'success');
            setComboOpen(false);
          } else {
            haptics.warn();
            toast('One of those dishes just ran out', 'error');
          }
        }}
      />
      <LocationSheet visible={locationOpen} onClose={() => setLocationOpen(false)} />
    </View>
  );
}

const styles = StyleSheet.create({
  header: { paddingHorizontal: space.md, paddingTop: space.xs, paddingBottom: space.sm, gap: space.sm },
  topRow: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  locRow: { flex: 1, flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 56 },
  pulseRow: { flexDirection: 'row', alignItems: 'center', gap: space.xs, marginTop: 2 },
  actionsRow: { flexDirection: 'row', alignItems: 'center', gap: space.xs },
  loyalty: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    height: 44,
    paddingHorizontal: space.sm,
    borderRadius: 22,
    borderWidth: 1,
  },
  locIcon: { width: 44, height: 44, borderRadius: 22, alignItems: 'center', justifyContent: 'center' },
  closed: { borderRadius: radius.md, padding: space.sm },
  sticky: { paddingTop: space.xs },
  search: {
    marginHorizontal: space.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.xs,
    minHeight: 48,
    paddingHorizontal: space.md,
    borderRadius: radius.lg,
    borderWidth: 1,
  },
  chips: { paddingHorizontal: space.md, paddingVertical: space.sm, gap: space.xs },
  cats: { paddingHorizontal: space.md, gap: space.lg },
  cat: { minHeight: 40, justifyContent: 'center', borderBottomWidth: 2.5 },
  stickyEdge: { height: 1 },
  block: { marginTop: space.lg },
  combo: {
    marginTop: space.lg,
    marginHorizontal: space.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.sm,
    padding: space.md,
    borderRadius: radius.xl,
    borderWidth: 1,
  },
  comboIcon: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
  section: { paddingHorizontal: space.md, marginTop: space.xl },
  sectionHead: { flexDirection: 'row', alignItems: 'baseline', justifyContent: 'space-between' },
});
