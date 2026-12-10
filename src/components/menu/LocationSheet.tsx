import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { useQueryClient } from '@tanstack/react-query';
import { router } from 'expo-router';
import { Briefcase, Check, Clock, House, MapPin, Plus, Store } from 'lucide-react-native';
import type { Address, FulfillmentType, ServiceabilityResult, StoreBranch } from '@/api/types';
import { ensureServiceable, isUnserviceable, useSwitchToPickup } from '@/hooks/useServiceability';
import { ServiceabilityNotice } from '@/components/kitchen/ServiceabilityNotice';
import { useAddresses, useIsAuthed } from '@/hooks/useAccount';
import { useActiveStoreCode, useStores } from '@/hooks/useCatalog';
import { kitchenPulse, liveEtaMins } from '@/domain/kitchen';
import { KitchenPulsePill } from '@/components/kitchen/KitchenPulsePill';
import { formatINR } from '@/lib/format';
import { useCart } from '@/store/cart';
import { usePrefs } from '@/store/prefs';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { ListSkeleton, Sheet, Tag, Tap, Txt } from '@/components/ui';

export function addressIcon(label: Address['label'], color: string) {
  if (label === 'Home') return <House size={18} color={color} />;
  if (label === 'Work') return <Briefcase size={18} color={color} />;
  return <MapPin size={18} color={color} />;
}

/** "26 min · ₹30 delivery · FREE above ₹299". With `withEta: false` the ETA is left to the live pulse pill. */
export function storeFacts(s: StoreBranch, fulfillment: FulfillmentType, { withEta = true } = {}): string {
  const eta = liveEtaMins(s, fulfillment);
  if (fulfillment === 'DINE_IN') return withEta ? `Served at your table in ~${eta} min · No fees` : 'Served at your table · No fees';
  if (fulfillment === 'SELF_PICKUP') return withEta ? `Ready in ~${eta} min · Pickup at counter` : 'Pickup at counter';
  const fee = s.deliveryFee > 0 ? `${formatINR(s.deliveryFee)} delivery` : 'Free delivery';
  const free = s.freeDeliveryAbove > 0 ? ` · FREE above ${formatINR(s.freeDeliveryAbove)}` : '';
  return withEta ? `${eta} min · ${fee}${free}` : `${fee}${free}`;
}

export function LocationSheet({ visible, onClose }: { visible: boolean; onClose: () => void }) {
  const c = useColors();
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
      title={fulfillment === 'DELIVERY' ? 'Delivery details' : 'Pick up from'}
      subtitle="Prices, stock and offers are live for the branch you choose"
      testID="location-sheet"
    >
      {fulfillment === 'DELIVERY' && authed ? (
        <View style={{ gap: space.xs }}>
          <Txt variant="micro" tone="muted">
            DELIVER TO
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
              Add or manage addresses
            </Txt>
          </Tap>
        </View>
      ) : null}

      <View style={{ gap: space.xs }}>
        <Txt variant="micro" tone="muted">
          SANDOS KITCHEN
        </Txt>
        {isLoading && !stores ? <ListSkeleton rows={2} height={72} /> : null}
        {(stores ?? []).map((s) => {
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
                // Menu ids, stock and prices are per kitchen — never carry a cart across.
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
                <Txt variant="bodyStrong">{s.name}</Txt>
                <Txt variant="caption" tone="muted" numberOfLines={1}>
                  {s.address}
                </Txt>
                {kitchenPulse(s, fulfillment) ? (
                  <View style={{ gap: 4 }}>
                    <KitchenPulsePill store={s} fulfillment={fulfillment} compact testID={`kitchen-pulse-${s.code}`} />
                    <Txt variant="caption" tone="muted" tabular numberOfLines={1}>
                      {storeFacts(s, fulfillment, { withEta: false })}
                    </Txt>
                  </View>
                ) : (
                  <View style={{ flexDirection: 'row', alignItems: 'center', gap: 4 }}>
                    <Clock size={12} color={c.inkMuted} />
                    <Txt variant="caption" tone="muted" tabular>
                      {storeFacts(s, fulfillment)}
                    </Txt>
                  </View>
                )}
                {unavailable ? <Tag label="NOT TAKING ONLINE ORDERS" tone="muted" /> : null}
              </View>
              {on ? <Check size={18} color={c.accent} /> : null}
            </Tap>
          );
        })}
        {cartCount > 0 && cartStore ? (
          <Txt variant="caption" tone="amber">
            Switching kitchens clears your current cart.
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
