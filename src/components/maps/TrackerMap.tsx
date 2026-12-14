import { useEffect, useMemo, useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import MapView, { Marker, Polyline, PROVIDER_DEFAULT, PROVIDER_GOOGLE } from 'react-native-maps';
import { Bike, ChefHat, Crosshair, Home } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { fetchRoute, type MapsRoute } from '@/api/v33';
import { Card, Tap, Txt } from '@/components/ui';
import { currentMapsEngine } from '@/config/mapsEngine';
import {
  PHASE_LABEL_KEY,
  boundsOf,
  dropPoint,
  isRoadRoute,
  regionFor,
  routeBody,
  routeCacheKey,
  routeLine,
  riderMapPhase,
  riderPoint,
  storeAnchorPoint,
  type MapPoint,
} from '@/domain/maps';
import { useMenu } from '@/hooks/useCatalog';
import { useT } from '@/i18n';
import { useRiderFixes } from '@/store/live';
import { useColors, useTheme } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import obsidian from './styles/obsidian.json';
import daylight from './styles/daylight.json';

/** Ember for the kitchen, Emerald for the drop: the same pins as Android. */
export const PIN_EMBER = '#E8501A';
export const PIN_EMERALD = '#10B981';

const toLatLng = (p: MapPoint) => ({ latitude: p.lat, longitude: p.lng });

/** One route per origin/destination pair (rounded like the server's cache), kept across re-renders. */
const routeMemo = new Map<string, MapsRoute>();

function useRoute(origin: MapPoint, destination: MapPoint | null): MapsRoute | null {
  const key = destination ? routeCacheKey(origin, destination) : null;
  const [route, setRoute] = useState<MapsRoute | null>(key ? routeMemo.get(key) ?? null : null);
  useEffect(() => {
    if (!key || !destination) return;
    const cached = routeMemo.get(key);
    if (cached) {
      setRoute(cached);
      return;
    }
    const body = routeBody(origin, destination);
    if (!body) return;
    const ctl = new AbortController();
    fetchRoute(body, ctl.signal)
      .then((r) => {
        routeMemo.set(key, r);
        setRoute(r);
      })
      .catch(() => undefined); // the straight line stays drawn
    return () => ctl.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  return route;
}

/**
 * Live delivery map: kitchen (Ember) and drop (Emerald) pins, the road polyline from POST /maps/route,
 * auto-fit with a Recenter button, and the honest pre-dispatch pill. The moving rider appears only once the
 * order is OUT_FOR_DELIVERY (or a live GPS fix arrives). Google Maps with the Warm Obsidian / daylight style
 * when the build has a key; Apple Maps otherwise (iOS), never grey tiles.
 */
export function TrackerMap({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const { scheme } = useTheme();
  const t = useT();
  const menu = useMenu();
  const mapRef = useRef<MapView>(null);
  const engine = currentMapsEngine();
  const liveFix = useRiderFixes((s) => s.byOrder[order.id]);

  const kitchen = useMemo(() => storeAnchorPoint(menu.store), [menu.store]);
  const drop = dropPoint(order);
  const route = useRoute(kitchen, drop);
  const line = useMemo(() => (drop ? routeLine(route, kitchen, drop) : []), [route, kitchen, drop]);

  const withLive = liveFix ? { ...order, riderLocation: { lat: liveFix.lat, lng: liveFix.lng, updatedAtIst: liveFix.at ?? null } } : order;
  const phase = riderMapPhase(withLive);
  const rider = riderPoint(withLive, line);
  const bounds = useMemo(() => boundsOf([kitchen, drop, rider]), [kitchen, drop, rider]);
  const region = bounds ? regionFor(bounds) : null;

  const recenter = () => {
    if (region) mapRef.current?.animateToRegion(region, 350);
  };

  // Fit once the road arrives (and whenever the framed points change).
  const fitKey = bounds ? `${bounds.south.toFixed(4)},${bounds.west.toFixed(4)},${bounds.north.toFixed(4)},${bounds.east.toFixed(4)}` : '';
  useEffect(() => {
    if (region) mapRef.current?.animateToRegion(region, 0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [fitKey]);

  if (order.fulfillmentType !== 'DELIVERY' || !drop || !region) return null;

  const pill = (
    <View style={[styles.pill, { backgroundColor: c.card, borderColor: c.hairline }]} testID="map-phase">
      <View style={[styles.dot, { backgroundColor: phase === 'LIVE_GPS' ? c.veg : phase === 'DELIVERED' ? c.inkSubtle : c.accent }]} />
      <Txt variant="caption">{t(PHASE_LABEL_KEY[phase])}</Txt>
    </View>
  );

  if (engine === 'none') {
    // Android build without a key: an honest route card instead of a blank map.
    return (
      <Card testID="tracker-map-card" style={{ gap: space.xs }}>
        {pill}
        <Txt variant="caption" tone="muted">
          {t(isRoadRoute(route) ? 'map.roadRoute' : 'map.straightRoute')}
          {route?.eta_minutes ? ` · ~${route.eta_minutes} min` : ''}
        </Txt>
      </Card>
    );
  }

  const google = engine === 'google';
  return (
    <View style={[styles.wrap, { borderColor: c.hairline, backgroundColor: c.cardSunken }]} testID="tracker-map">
      <MapView
        ref={mapRef}
        testID="tracker-mapview"
        style={StyleSheet.absoluteFill}
        provider={google ? PROVIDER_GOOGLE : PROVIDER_DEFAULT}
        customMapStyle={google ? (scheme === 'dark' ? obsidian : daylight) : undefined}
        userInterfaceStyle={scheme}
        initialRegion={region}
        showsPointsOfInterests={false}
        toolbarEnabled={false}
        pitchEnabled={false}
        rotateEnabled={false}
      >
        <Polyline
          testID="tracker-route"
          coordinates={line.map(toLatLng)}
          strokeColor={phase === 'KITCHEN_PREPPING' || phase === 'AWAITING_RIDER' ? `${PIN_EMBER}66` : PIN_EMBER}
          strokeWidth={4}
          lineDashPattern={isRoadRoute(route) ? undefined : [8, 6]}
        />
        <Marker testID="pin-kitchen" coordinate={toLatLng(kitchen)} title={t('map.kitchen')} anchor={{ x: 0.5, y: 0.5 }} tracksViewChanges={false}>
          <View style={[styles.pin, { backgroundColor: PIN_EMBER }]}>
            <ChefHat size={14} color="#fff" />
          </View>
        </Marker>
        <Marker testID="pin-drop" coordinate={toLatLng(drop)} title={t('map.drop')} anchor={{ x: 0.5, y: 0.5 }} tracksViewChanges={false}>
          <View style={[styles.pin, { backgroundColor: PIN_EMERALD }]}>
            <Home size={14} color="#fff" />
          </View>
        </Marker>
        {rider ? (
          <Marker testID="pin-rider" coordinate={toLatLng(rider)} title={t('map.rider')} anchor={{ x: 0.5, y: 0.5 }}>
            <View style={[styles.pin, styles.rider, { backgroundColor: c.card, borderColor: PIN_EMBER }]}>
              <Bike size={14} color={PIN_EMBER} />
            </View>
          </Marker>
        ) : null}
      </MapView>
      <View style={styles.overlayTop} pointerEvents="box-none">
        {pill}
      </View>
      <Tap
        testID="map-recenter"
        accessibilityLabel={t('map.recenter')}
        onPress={recenter}
        haptic="tap"
        style={[styles.recenter, { backgroundColor: c.card, borderColor: c.hairline }]}
      >
        <Crosshair size={18} color={c.ink} />
      </Tap>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { height: 220, borderRadius: radius.lg, overflow: 'hidden', borderWidth: 1 },
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    alignSelf: 'flex-start',
    paddingHorizontal: space.sm,
    paddingVertical: 6,
    borderRadius: radius.pill,
    borderWidth: 1,
  },
  dot: { width: 8, height: 8, borderRadius: 4 },
  overlayTop: { position: 'absolute', top: space.sm, left: space.sm, right: space.sm },
  recenter: {
    position: 'absolute',
    right: space.sm,
    bottom: space.sm,
    width: 40,
    height: 40,
    borderRadius: 20,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
  },
  pin: { width: 28, height: 28, borderRadius: 14, alignItems: 'center', justifyContent: 'center', borderWidth: 2, borderColor: '#fff' },
  rider: { borderWidth: 2 },
});
