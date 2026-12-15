import { useState, useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import { useQueryClient } from '@tanstack/react-query';
import { router } from 'expo-router';
import { Briefcase, Check, Clock, House, MapPin, Navigation, Plus, Store } from 'lucide-react-native';
import * as Location from 'expo-location';
import type { Address, FulfillmentType, ServiceabilityResult, StoreBranch } from '@/api/types';
import { ensureServiceable, isUnserviceable, useSwitchToPickup } from '@/hooks/useServiceability';
import { ServiceabilityNotice } from '@/components/kitchen/ServiceabilityNotice';
import { useAddresses, useIsAuthed } from '@/hooks/useAccount';
import { useActiveStoreCode, useStores } from '@/hooks/useCatalog';
import { kitchenPulse, liveEtaMins } from '@/domain/kitchen';
import { KitchenPulsePill } from '@/components/kitchen/KitchenPulsePill';
import { fetchStores } from '@/api/endpoints';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { usePrefs } from '@/store/prefs';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { ListSkeleton, Sheet, Tag, Tap, Txt } from '@/components/ui';
import { useT } from '@/i18n';
import { tEn, type Tr } from '@/i18n/translate';

export function addressIcon(label: Address['label'], color: string) {
  if (label === 'Home') return <House size={18} color={color} />;
  if (label === 'Work') return <Briefcase size={18} color={color} />;
  return <MapPin size={18} color={color} />;
}

export function storeFacts(s: StoreBranch, fulfillment: FulfillmentType, { withEta = true } = {}, tr: Tr = tEn): string {
  const eta = liveEtaMins(s, fulfillment);
  if (fulfillment === 'DINE_IN') return withEta ? tr('loc.tableFacts', { n: eta }) : tr('loc.tableFactsShort');
  if (fulfillment === 'SELF_PICKUP') return withEta ? tr('loc.pickupFacts', { n: eta }) : tr('loc.pickupFactsShort');
  const fee = s.deliveryFee > 0 ? tr('loc.deliveryFee', { amount: formatINR(s.deliveryFee) }) : tr('loc.freeDelivery');
  const free = s.freeDeliveryAbove > 0 ? tr('loc.freeAbove', { amount: formatINR(s.freeDeliveryAbove) }) : '';
  return withEta ? tr('loc.deliveryFacts', { n: eta, fee: `${fee}${free}` }) : `${fee}${free}`;
}

export function LocationSheet({ visible, onClose }: { visible: boolean; onClose: () => void }) {
  const c = useColors();
  const t = useT();
  const authed = useIsAuthed();
  const { data: stores, isLoading } = useStores();
  const activeCode = useActiveStoreCode();
  const { fulfillment, addressId, setStoreCode, setAddressId } = usePrefs();
  const cartStore = useCart((s) => s.storeCode);
  const cartCount = useCart((s) => s.lines.length);
  const { data: addresses } = useAddresses();
  const qc = useQueryClient();
  const switchToPickup = useSwitchToPickup();
  const [zoneIssue, setZoneIssue] = useState<{ addressId: number; result: ServiceabilityResult } | null>(null);
  const [geoStores, setGeoStores] = useState<StoreBranch[] | null>(null);
  const [locating, setLocating] = useState(false);

  // Silent location check on mount
  useEffect(() => {
    let unmounted = false;
    async function checkLocation() {
      try {
        const { status } = await Location.getForegroundPermissionsAsync();
        if (status === 'granted') {
          const loc = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
          if (!unmounted && loc) {
            const res = await fetchStores(loc.coords.latitude, loc.coords.longitude);
            if (!unmounted && res.stores) {
              setGeoStores(res.stores);
            }
          }
        }
      } catch {
        // Fallback silently if location fails or unavailable
      }
    }
    if (visible) void checkLocation();
    return () => {
      unmounted = true;
    };
  }, [visible]);

  const findNearest = async () => {
    try {
      setLocating(true);
      const { status } = await Location.requestForegroundPermissionsAsync();
      if (status === 'granted') {
        const loc = await Location.getCurrentPositionAsync({ accuracy: Location.Accuracy.Balanced });
        if (loc) {
          const res = await fetchStores(loc.coords.latitude, loc.coords.longitude);
          if (res.stores) {
            setGeoStores(res.stores);
            const nearest = res.stores[0];
            if (nearest && nearest.code !== activeCode) {
              setStoreCode(nearest.code);
            }
          }
        }
      }
    } catch {
      // Fallback gracefully
    } finally {
      setLocating(false);
    }
  };

  const activeStoresList = geoStores ?? stores ?? [];
  const currentStore = activeStoresList.find((s) => s.code === activeCode);
  const closerStore = activeStoresList.find(
    (s) =>
      s.code !== activeCode &&
      s.isAcceptingOnlineOrders &&
      s.distanceKm !== undefined &&
      s.distanceKm !== null &&
      currentStore?.distanceKm !== undefined &&
      currentStore?.distanceKm !== null &&
      s.distanceKm < currentStore.distanceKm
  );

  const pickAddress = async (a: Address) => {
    setAddressId(a.id);
    setZoneIssue(null);
    const result = activeCode ? await ensureServiceable(qc, activeCode, a) : null;
    if (isUnserviceable(result)) setZoneIssue({ addressId: a.id, result });
    else onClose();
  };

  return (
    <Sheet
      visible={visible}
      onClose={onClose}
      title={fulfillment === 'DELIVERY' ? t('loc.titleDelivery') : t('loc.titlePickup')}
      subtitle={t('loc.sub')}
      testID="location-sheet"
    >
      {closerStore ? (
        <View style={{ backgroundColor: c.accentTint, padding: space.sm, borderRadius: radius.md, marginBottom: space.xs, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' }}>
          <Txt variant="caption" color={c.accent}>
            {t('loc.closer', { name: closerStore.name, km: closerStore.distanceKm?.toFixed(1) ?? '' })}
          </Txt>
          <Tap
            onPress={() => {
              setStoreCode(closerStore.code);
              onClose();
            }}
          >
            <Txt variant="caption" tone="accent" style={{ fontWeight: 'bold' }}>
              {t('loc.switch')}
            </Txt>
          </Tap>
        </View>
      ) : null}

      {fulfillment === 'DELIVERY' && authed ? (
        <View style={{ gap: space.xs }}>
          <Txt variant="micro" tone="muted">
            {t('loc.deliverTo')}
          </Txt>
          {(addresses ?? []).map((a) => {
            const on = addressId ? a.id === addressId : a.isDefault;
            return (
              <View key={a.id} style={{ gap: space.xs }}>
                <Tap
                  testID={`address-${a.id}`}
                  onPress={() => void pickAddress(a)}
                  style={[styles.row, { backgroundColor: c.card, borderColor: on ? c.accent : c.hairline }]}
                >
                  {addressIcon(a.label, on ? c.accent : c.inkMuted)}
                  <View style={{ flex: 1 }}>
                    <Txt variant="bodyStrong">{a.label}</Txt>
                    <Txt variant="caption" tone="muted" numberOfLines={1}>
                      {a.addressLine1}, {a.city} {a.pincode}
                    </Txt>
                  </View>
                  {on ? <Check size={18} color={c.accent} /> : null}
                </Tap>
                {zoneIssue?.addressId === a.id ? (
                  <ServiceabilityNotice
                    result={zoneIssue.result}
                    pincode={a.pincode}
                    onSwitchToPickup={() => {
                      setZoneIssue(null);
                      switchToPickup();
                      onClose();
                    }}
                  />
                ) : null}
              </View>
            );
          })}
          <Tap
            onPress={() => {
              onClose();
              router.push('/addresses');
            }}
            style={[styles.row, { borderColor: c.hairline, borderStyle: 'dashed' }]}
          >
            <Plus size={18} color={c.accent} />
            <Txt variant="bodyStrong" tone="accent">
              {t('loc.manage')}
            </Txt>
          </Tap>
        </View>
      ) : null}

      <View style={{ gap: space.xs }}>
        <View style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' }}>
          <Txt variant="micro" tone="muted">
            {t('loc.kitchen')}
          </Txt>
          <Tap onPress={() => void findNearest()} disabled={locating} style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
            <Navigation size={12} color={c.accent} />
            <Txt variant="caption" tone="accent">
              {locating ? t('loc.locating') : t('loc.findNearest')}
            </Txt>
          </Tap>
        </View>

        {isLoading && !stores ? <ListSkeleton rows={2} height={72} /> : null}
        {activeStoresList.map((s) => {
          const on = s.code === activeCode;
          const unavailable =
            !s.isAcceptingOnlineOrders || (fulfillment === 'DELIVERY' ? !s.deliveryEnabled : !s.pickupEnabled);

          return (
            <Tap
              key={s.code}
              testID={`store-${s.code}`}
              disabled={unavailable}
              onPress={() => {
                setStoreCode(s.code);
                if (cartCount > 0 && cartStore !== s.code) useCart.getState().bindStore(s.code);
                onClose();
              }}
              style={[
                styles.row,
                { backgroundColor: c.card, borderColor: on ? c.accent : c.hairline, opacity: unavailable ? 0.5 : 1 },
              ]}
            >
              <Store size={18} color={on ? c.accent : c.inkMuted} />
              <View style={{ flex: 1, gap: 2 }}>
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                  <Txt variant="bodyStrong">{s.name}</Txt>
                  {s.distanceKm !== undefined && s.distanceKm !== null ? (
                    <Tag
                      label={t('loc.kmAway', { km: s.distanceKm.toFixed(1) })}
                      tone={s.isWithinDeliveryRadius ? 'accent' : 'muted'}
                    />
                  ) : null}
                </View>
                <Txt variant="caption" tone="muted" numberOfLines={1}>
                  {s.address}
                </Txt>
                {kitchenPulse(s, fulfillment) ? (
                  <View style={{ gap: 4 }}>
                    <KitchenPulsePill store={s} fulfillment={fulfillment} compact testID={`kitchen-pulse-${s.code}`} />
                    <Txt variant="caption" tone="muted" tabular numberOfLines={1}>
                      {storeFacts(s, fulfillment, { withEta: false }, t)}
                    </Txt>
                  </View>
                ) : (
                  <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
                    <Clock size={12} color={c.inkMuted} />
                    <Txt variant="caption" tone="muted" tabular>
                      {storeFacts(s, fulfillment, {}, t)}
                    </Txt>
                  </View>
                )}
                {unavailable ? <Tag label={t('loc.notTaking')} tone="muted" /> : null}
              </View>
              {on ? <Check size={18} color={c.accent} /> : null}
            </Tap>
          );
        })}
        {cartCount > 0 && cartStore ? (
          <Txt variant="caption" tone="amber">
            {t('loc.clearsCart')}
          </Txt>
        ) : null}
      </View>
    </Sheet>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: space.sm,
    padding: space.md,
    borderRadius: radius.lg,
    borderWidth: 1,
    minHeight: 56,
  },
});
