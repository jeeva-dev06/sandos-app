import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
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
import { Bike, ChevronDown, CloudOff, Gift, Layers, Search, Store, Users, UtensilsCrossed, Zap } from 'lucide-react-native';
import { DIETARY_TAGS, type DietaryTag, type FulfillmentType, type Offer, type SavedCreation } from '@/api/types';
import { availabilityOf, isOrderable } from '@/domain/availability';
import { FILTERS, matchesFilters, type FilterKey } from '@/domain/filters';
import { formatHour, isWithinHours } from '@/domain/time';
import { kitchenState, resolveDaypart, shortcutCategoryId } from '@/domain/daypart';
import { resolveCreation } from '@/domain/creations';
import { matchesDietFilters, menuHasDietData } from '@/domain/passport';
import { isSecretDish, tierProgressFromMe } from '@/domain/tiers';
import { useLocalised, useT } from '@/i18n';
import { useLoyaltyTier, useSavedCreations } from '@/hooks/useFlagship';
import { usePassport } from '@/store/passport';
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
import { FlashDropBanner } from '@/components/home/FlashDropBanner';
import { KitchenClosedBanner } from '@/components/home/KitchenClosedBanner';
import { SnoozeBanner } from '@/components/SnoozeBanner';
import { LanguagePill } from '@/components/home/LanguagePill';
import { MyUsualStrip } from '@/components/home/MyUsualStrip';
import { SecretMenuStrip } from '@/components/home/SecretMenuStrip';
import { TableSheet } from '@/components/dinein/TableSheet';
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
  const { fulfillment, setFulfillment, addressId, tableNumber, setTableNumber } = usePrefs();
  const t = useT();
  const L = useLocalised();
  const creations = useSavedCreations();
  const tier = useLoyaltyTier();
  const passportTags = usePassport((s) => s.dietaryPrefs);
  const cartCount = useCart((s) => s.lines.length);
  const offerCode = useCart((s) => s.offerCode);
  const setOfferCode = useCart((s) => s.setOfferCode);
  const { add, addMany } = useCartActions();
  const h = useMenuHandlers();

  const [filters, setFilters] = useState<Set<FilterKey>>(new Set());
  const [diet, setDiet] = useState<Set<DietaryTag>>(() => new Set(passportTags));
  const [tableOpen, setTableOpen] = useState(false);
  // Diet chips are seeded from the passport whenever it changes (editable in Profile).
  useEffect(() => setDiet(new Set(passportTags)), [passportTags]);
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

  const showDiet = useMemo(() => menuHasDietData(menu.items), [menu.items]);
  const activeDiet = useMemo(() => (showDiet ? [...diet] : []), [showDiet, diet]);
  // Secret-menu dishes live in their own strip, never in the open sections.
  const secretItems = useMemo(() => menu.items.filter(isSecretDish), [menu.items]);
  const visibleSections = useMemo(
    () =>
      menu.sections
        .map((s) => ({
          ...s,
          items: s.items.filter((i) => !isSecretDish(i) && matchesFilters(i, filters) && matchesDietFilters(i, activeDiet)),
        }))
        .filter((s) => s.items.length > 0),
    [menu.sections, filters, activeDiet],
  );

  const liveStore = useActiveStore();
  const store = liveStore ?? menu.store;
  const pulse = kitchenPulse(store, fulfillment);
  const kitchen = kitchenState(menu.data, store);
  const daypart = resolveDaypart(menu.data?.daypartContext, istHour);
  const shortcutId = shortcutCategoryId(
    daypart.daypart,
    visibleSections.map((s) => s.category),
  );
  const daypartLabel = t(`home.daypart.${daypart.daypart}`);
  // The v4 store payload carries no dine-in flag: every branch offers tables.
  const dineInOffered = true;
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

  const salutation = daypart.greeting ?? t(`home.greeting.${daypart.daypart}`);
  const greeting = customer?.name ? `${salutation}, ${customer.name.split(' ')[0]}` : salutation;

  const onMode = (mode: FulfillmentType) => {
    if (mode === 'DINE_IN' && !tableNumber) {
      setTableOpen(true);
      return;
    }
    setFulfillment(mode);
  };

  const toggleDiet = (tag: DietaryTag) =>
    setDiet((prev) => {
      const next = new Set(prev);
      if (next.has(tag)) next.delete(tag);
      else next.add(tag);
      return next;
    });

  const onAddCreation = (cr: SavedCreation) => {
    const ready = resolveCreation(cr, menu.itemsById);
    if (!ready.ok) {
      if (ready.item) h.setCustomizing(ready.item);
      else toast('That creation is off the menu right now');
      return;
    }
    if (add(draftFor(ready.item, ready.modifiers, ready.tag)).ok) {
      haptics.success();
      toast(`${cr.label || L.name(ready.item)} added`, 'success');
    }
  };
  const locationTitle =
    fulfillment === 'DELIVERY'
      ? selectedAddress
        ? `${selectedAddress.label} · ${selectedAddress.addressLine1}`
        : store
          ? `Delivering from ${store.name}`
          : 'Choose your kitchen'
      : fulfillment === 'DINE_IN' && store
        ? `${t('checkout.table', { n: tableNumber ?? '–' })} · ${store.name}`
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
                {fulfillment === 'DELIVERY' ? (
                  <Bike size={18} color={c.accent} />
                ) : fulfillment === 'DINE_IN' ? (
                  <UtensilsCrossed size={18} color={c.accent} />
                ) : (
                  <Store size={18} color={c.accent} />
                )}
              </View>
              <View style={{ flex: 1 }}>
                <Txt variant="caption" tone="muted" testID="home-greeting">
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
            <View style={styles.actionsRow}>
              <LanguagePill />
              {authed ? (
                <>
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
                </>
              ) : null}
            </View>
          </View>
          <Segmented<FulfillmentType>
            testID="fulfillment-toggle"
            value={fulfillment}
            onChange={onMode}
            options={[
              { value: 'DELIVERY', label: t('mode.delivery'), icon: (a) => <Bike size={16} color={a ? c.accent : c.inkMuted} /> },
              { value: 'SELF_PICKUP', label: t('mode.pickup'), icon: (a) => <Store size={16} color={a ? c.accent : c.inkMuted} /> },
              ...(dineInOffered
                ? [{ value: 'DINE_IN' as const, label: t('mode.dineIn'), icon: (a: boolean) => <UtensilsCrossed size={16} color={a ? c.accent : c.inkMuted} /> }]
                : []),
            ]}
          />
          {fulfillment === 'DINE_IN' ? (
            <Tap testID="table-chip" onPress={() => setTableOpen(true)} style={[styles.tableRow, { backgroundColor: c.vegTint }]}>
              <Txt variant="caption" tone="veg" tabular>
                {t('checkout.table', { n: tableNumber ?? '–' })} · {t('checkout.dineInFree')}
              </Txt>
              <Txt variant="label" tone="accent" style={{ fontSize: 12 }}>
                Change
              </Txt>
            </Tap>
          ) : (
            <DirectAdvantageStrip />
          )}
          <SnoozeBanner
            onlineOrdersPausedUntil={liveStore?.onlineOrdersPausedUntil}
            onlinePauseReason={liveStore?.onlinePauseReason}
            onExpire={() => menu.refetch()}
            onSchedule={() => {
              usePrefs.getState().setFulfillment('DELIVERY');
              router.push('/checkout');
            }}
          />
          <KitchenClosedBanner state={kitchen} hasCart={cartCount > 0} />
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
              {t('home.searchPlaceholder')}
            </Txt>
          </Tap>
          <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chips}>
            {shortcutId !== null ? (
              <Chip
                testID="daypart-shortcut"
                label={daypartLabel}
                icon={<Zap size={14} color={c.accent} />}
                onPress={() => scrollToCategory(shortcutId)}
              />
            ) : null}
            {showDiet
              ? DIETARY_TAGS.map((tag) => (
                  <Chip key={tag} testID={`diet-${tag}`} label={t(`diet.${tag}`)} selected={diet.has(tag)} onPress={() => toggleDiet(tag)} />
                ))
              : null}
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
            <Chip
              testID="group-order-chip"
              label={t('home.groupOrder')}
              icon={<Users size={14} color={c.accent} />}
              onPress={() => router.push('/group/new')}
            />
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
                      {L.name(s.category)}
                    </Txt>
                  </Tap>
                );
              })}
            </ScrollView>
          ) : null}
          <Animated.View style={[styles.stickyEdge, { backgroundColor: c.hairline }, elevation(c, 1), stickyShadow]} />
        </View>

        {/* 2+ · Content */}
        {menu.data?.activeFlashDrops?.length ? (
          <View style={styles.block}>
            <FlashDropBanner drops={menu.data.activeFlashDrops} itemsById={menu.itemsById} />
          </View>
        ) : null}

        {authed && (orders.data?.yourUsual?.length || creations.data?.creations.length) ? (
          <View style={styles.block}>
            <MyUsualStrip
              creations={creations.data?.creations ?? []}
              usual={orders.data?.yourUsual ?? []}
              itemsById={menu.itemsById}
              onAddCreation={onAddCreation}
              onReorder={(item) => {
                if (item.modifierGroups.length) h.setCustomizing(item);
                else if (add(draftFor(item)).ok) {
                  haptics.success();
                  toast(`${L.name(item)} added`, 'success');
                }
              }}
            />
          </View>
        ) : null}

        {secretItems.length ? (
          <View style={styles.block}>
            <SecretMenuStrip
              items={secretItems}
              tier={tier}
              progress={tierProgressFromMe(customer)}
              onAdd={(item) => {
                if (item.modifierGroups.length) h.setCustomizing(item);
                else if (add(draftFor(item)).ok) haptics.success();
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
            onAction={() => {
              setFilters(new Set());
              setDiet(new Set());
            }}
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
                <Txt variant="title">{L.name(s.category)}</Txt>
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
          <View style={{ marginTop: space.xl, paddingHorizontal: space.xl, gap: space.sm }}>
            <Txt variant="caption" tone="subtle" center>
              Prices are live from the Sandos kitchen and include no platform fee. GST applies at checkout.
            </Txt>
            {stores.data?.find(s => s.code === liveStore?.code)?.fssaiLicense && (
              <Txt variant="caption" tone="muted" center style={{ fontSize: 10 }}>
                FSSAI License: {stores.data.find(s => s.code === liveStore?.code)?.fssaiLicense}
              </Txt>
            )}
          </View>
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
      <TableSheet
        visible={tableOpen}
        onClose={() => setTableOpen(false)}
        storeCode={store?.code ?? null}
        onConfirmed={(table) => {
          setTableNumber(table);
          setFulfillment('DINE_IN');
          setTableOpen(false);
        }}
      />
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
  tableRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    minHeight: 40,
    borderRadius: radius.md,
    paddingHorizontal: space.sm,
  },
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
