import { useEffect, useMemo, useRef, useState } from 'react';
import { Animated, Easing, LayoutAnimation, StyleSheet, View, useWindowDimensions } from 'react-native';
import MapView, { Marker, Polyline, PROVIDER_DEFAULT, PROVIDER_GOOGLE, type Region } from 'react-native-maps';
import { Bike, ChefHat, Crosshair, Home, Maximize2, Minimize2, Navigation2 } from 'lucide-react-native';
import type { CustomerOrder } from '@/api/types';
import { fetchRoute, type MapsRoute } from '@/api/v33';
import { Card, Tap, Txt } from '@/components/ui';
import { currentMapsEngine } from '@/config/mapsEngine';
import {
  CameraFollow,
  REFRAME_AFTER_METRES,
  RIDER_GLIDE_MS,
  SIMULATED_FIX_EVERY_MS,
  cameraTargets,
  easeInOut,
  etaPill,
  glideFrame,
  glidePath,
  lerpBearing,
  roadBearingAt,
  simulatedRiderPoint,
  splitRoute,
} from '@/domain/liveTracker';
import {
  boundsOf,
  dropPoint,
  isRoadRoute,
  metresBetween,
  regionFor,
  routeBody,
  routeCacheKey,
  routeLine,
  riderMapPhase,
  riderPoint,
  samePlace,
  storeAnchorPoint,
  type MapPoint,
} from '@/domain/maps';
import { useMenu } from '@/hooks/useCatalog';
import { useT } from '@/i18n';
import { isUpcoming, scheduledSlotLabel } from '@/domain/scheduling';
import { haptics } from '@/lib/haptics';
import { useRiderFixes, useRiderPreview } from '@/store/live';
import { useColors, useTheme } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import obsidian from './styles/obsidian.json';
import daylight from './styles/daylight.json';

/** Ember for the kitchen and the road ahead, Emerald for the drop: the same colours as Android. */
export const PIN_EMBER = '#FF5722';
export const PIN_EMERALD = '#22C55E';

/** Collapsed hero height (pt); expanded it takes ~72% of the screen. */
export const HERO_HEIGHT = 320;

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

/** A looping 0→1 driver for the radar rings and the LIVE dot (native driver: no JS work per frame). */
function usePulse(durationMs: number): Animated.Value {
  const v = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    const loop = Animated.loop(Animated.timing(v, { toValue: 1, duration: durationMs, easing: Easing.out(Easing.quad), useNativeDriver: true }));
    loop.start();
    return () => loop.stop();
  }, [v, durationMs]);
  return v;
}

/** An expanding, fading ring around a pin. */
function RadarRing({ pulse, color, size }: { pulse: Animated.Value; color: string; size: number }) {
  return (
    <Animated.View
      pointerEvents="none"
      style={[
        styles.ring,
        {
          width: size,
          height: size,
          borderRadius: size / 2,
          backgroundColor: `${color}33`,
          borderColor: color,
          opacity: pulse.interpolate({ inputRange: [0, 1], outputRange: [0.55, 0] }),
          transform: [{ scale: pulse.interpolate({ inputRange: [0, 1], outputRange: [0.3, 1] }) }],
        },
      ]}
    />
  );
}

/**
 * The scooter glides between fixes over ~1.8 s, along the road when it can, and turns the short way round.
 * The marker is one element for the whole ride: only its coordinate and rotation change.
 */
export function useGlidingRider(target: MapPoint | null, line: MapPoint[]) {
  const [shown, setShown] = useState<MapPoint | null>(target);
  const [heading, setHeading] = useState<number>(() => (target ? roadBearingAt(line, target) ?? 0 : 0));
  const shownRef = useRef(shown);
  shownRef.current = shown;

  const targetKey = target ? `${target.lat.toFixed(6)},${target.lng.toFixed(6)}` : '';
  useEffect(() => {
    if (!target) {
      setShown(null);
      return;
    }
    const from = shownRef.current;
    if (!from) {
      setShown(target);
      const road = roadBearingAt(line, target);
      if (road != null) setHeading(road);
      return;
    }
    if (samePlace(from, target)) return;
    const path = glidePath(line, from, target);
    const started = Date.now();
    let frame: ReturnType<typeof requestAnimationFrame> | null = null;
    const step = () => {
      const t = Math.min(1, (Date.now() - started) / RIDER_GLIDE_MS);
      const f = glideFrame(path, easeInOut(t));
      if (f) {
        setShown(f.point);
        const towards = f.bearing;
        if (towards != null) setHeading((h) => lerpBearing(h, towards, 0.25));
      }
      if (t < 1) frame = requestAnimationFrame(step);
      else setShown(target);
    };
    frame = requestAnimationFrame(step);
    return () => {
      if (frame != null) cancelAnimationFrame(frame);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [targetKey, line]);

  return { shown, heading };
}

/** "Preview simulated rider motion": a demo rider every ~3 s along the fetched road, only while switched on. */
function useSimulatedRider(on: boolean, line: MapPoint[]): MapPoint | null {
  const [fix, setFix] = useState<MapPoint | null>(null);
  useEffect(() => {
    if (!on || line.length === 0) {
      setFix(null);
      return;
    }
    const started = Date.now();
    setFix(simulatedRiderPoint(line, 0));
    const id = setInterval(() => setFix(simulatedRiderPoint(line, Date.now() - started)), SIMULATED_FIX_EVERY_MS);
    return () => clearInterval(id);
  }, [on, line]);
  return on ? fix : null;
}

/**
 * v3.4.0 hero live map (Zepto / Swiggy style): a tall rounded map with an Expand / Collapse toggle, a floating
 * ETA pill with a pulsing LIVE dot, the road split at the rider (covered trail dimmed, the road ahead bright),
 * a flat scooter that glides between fixes and turns with the road, radar halos on the drop and the rider, and
 * a camera that follows the ride until the customer drags or zooms (then waits for Recenter). Google Maps with
 * the Warm Obsidian / daylight style when the build has a key; Apple Maps otherwise, never grey tiles.
 */
export function TrackerMap({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const { scheme } = useTheme();
  const t = useT();
  const menu = useMenu();
  const { height: screenH } = useWindowDimensions();
  const mapRef = useRef<MapView>(null);
  const engine = currentMapsEngine();
  const liveFix = useRiderFixes((s) => s.byOrder[order.id]);
  const simulate = useRiderPreview((s) => s.simulate);

  const kitchen = useMemo(() => storeAnchorPoint(menu.store), [menu.store]);
  // Stable by value: a fresh object each render would redraw the road and restart the glide every frame.
  const dropRaw = dropPoint(order);
  const drop = useMemo(() => dropRaw, [dropRaw?.lat, dropRaw?.lng]); // eslint-disable-line react-hooks/exhaustive-deps
  const route = useRoute(kitchen, drop);
  const line = useMemo(() => (drop ? routeLine(route, kitchen, drop) : []), [route, kitchen, drop]);

  // Preview (hidden server panel, default Off): a demo rider rides the fetched road on this phone only.
  const simulating = simulate && riderMapPhase(order) !== 'DELIVERED';
  const simFix = useSimulatedRider(simulating, line);
  const withLive: CustomerOrder = simulating
    ? { ...order, status: 'OUT_FOR_DELIVERY', riderLocation: simFix ? { ...simFix, updatedAtIst: null } : null }
    : liveFix && !order.riderLocation
      ? { ...order, riderLocation: { lat: liveFix.lat, lng: liveFix.lng, updatedAtIst: liveFix.at ?? null } }
      : order;
  const phase = riderMapPhase(withLive);
  const target = riderPoint(withLive, line);
  const { shown, heading } = useGlidingRider(target, line);
  const rider = target ? shown ?? target : null;

  const split = useMemo(() => (rider && line.length > 1 ? splitRoute(line, rider) : null), [line, rider]);
  const upcomingSlot = isUpcoming(order) ? scheduledSlotLabel(order) : null;
  const pill = etaPill(phase, split?.remainingMetres ?? null, simulating ? null : liveFix?.etaMins ?? order.etaMins, upcomingSlot);

  // Camera: follow the ride until the customer moves the map; Recenter hands it back.
  const follow = useRef(new CameraFollow()).current;
  const [following, setFollowing] = useState(true);
  const [expanded, setExpanded] = useState(false);
  const framedAt = useRef<MapPoint | null>(null);
  const framedStage = useRef<string | null>(null);
  const frameRegion = (): Region | null => {
    if (!drop) return null;
    const b = boundsOf(cameraTargets(kitchen, drop, line, target));
    return b ? regionFor(b) : null;
  };
  const initialRegion = useMemo(() => {
    const b = drop ? boundsOf([...line, kitchen, drop]) : null;
    return b ? regionFor(b) : null;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [drop?.lat, drop?.lng, kitchen, line.length]);

  const targetKey = target ? `${target.lat.toFixed(5)},${target.lng.toFixed(5)}` : '';
  useEffect(() => {
    if (!follow.following || !drop) return;
    const moved = !target || !framedAt.current || metresBetween(target, framedAt.current) > REFRAME_AFTER_METRES;
    if (!moved && framedStage.current === pill.key) return;
    framedAt.current = target;
    framedStage.current = pill.key;
    const region = frameRegion();
    if (region) mapRef.current?.animateToRegion(region, 700);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [targetKey, pill.key, following, expanded, line.length]);

  const pauseFollow = () => {
    if (!follow.following) return;
    follow.onUserGesture();
    setFollowing(false);
  };
  const recenter = () => {
    follow.onRecenter();
    framedAt.current = null;
    setFollowing(true);
    const region = frameRegion();
    if (region) mapRef.current?.animateToRegion(region, 450);
  };
  const toggleExpand = () => {
    LayoutAnimation.configureNext(LayoutAnimation.Presets.easeInEaseOut);
    haptics.select();
    setExpanded((e) => !e);
  };

  const dropPulse = usePulse(1_800);
  const riderPulse = usePulse(1_400);
  const livePulse = usePulse(1_100);

  if (order.fulfillmentType !== 'DELIVERY' || !drop || !initialRegion) return null;

  const pillView = (
    <View style={[styles.pill, { backgroundColor: c.card, borderColor: c.hairline }]} testID="map-phase">
      {pill.live ? (
        <View style={styles.liveBadge} testID="live-badge">
          <View style={styles.dotWrap}>
            <Animated.View
              style={[
                styles.dotHalo,
                {
                  backgroundColor: PIN_EMERALD,
                  opacity: livePulse.interpolate({ inputRange: [0, 1], outputRange: [0.5, 0] }),
                  transform: [{ scale: livePulse.interpolate({ inputRange: [0, 1], outputRange: [1, 2.4] }) }],
                },
              ]}
            />
            <View style={[styles.dot, { backgroundColor: PIN_EMERALD }]} />
          </View>
          <Txt variant="caption" style={{ color: PIN_EMERALD, fontWeight: '800' }}>
            {t('live.badge')}
          </Txt>
        </View>
      ) : (
        <View style={[styles.dot, { backgroundColor: phase === 'DELIVERED' ? c.inkSubtle : c.accent }]} />
      )}
      <Txt variant="caption" style={{ fontWeight: '600' }} testID="live-eta-text">
        {t(pill.key, pill.vars)}
      </Txt>
    </View>
  );

  if (engine === 'none') {
    // Android build without a key: an honest route card instead of a blank map.
    return (
      <Card testID="tracker-map-card" style={{ gap: space.xs }}>
        {pillView}
        <Txt variant="caption" tone="muted">
          {t(isRoadRoute(route) ? 'map.roadRoute' : 'map.straightRoute')}
          {route?.eta_minutes ? ` · ~${route.eta_minutes} min` : ''}
        </Txt>
      </Card>
    );
  }

  const google = engine === 'google';
  return (
    <View
      style={[styles.wrap, { height: expanded ? Math.round(screenH * 0.72) : HERO_HEIGHT, borderColor: c.hairline, backgroundColor: c.cardSunken }]}
      testID="tracker-map"
    >
      <MapView
        ref={mapRef}
        testID="tracker-mapview"
        style={StyleSheet.absoluteFill}
        provider={google ? PROVIDER_GOOGLE : PROVIDER_DEFAULT}
        customMapStyle={google ? (scheme === 'dark' ? obsidian : daylight) : undefined}
        userInterfaceStyle={scheme}
        initialRegion={initialRegion}
        showsPointsOfInterests={false}
        toolbarEnabled={false}
        pitchEnabled={false}
        rotateEnabled={false}
        onPanDrag={pauseFollow}
        onRegionChangeComplete={(_r: Region, details?: { isGesture?: boolean }) => {
          if (details?.isGesture) pauseFollow();
        }}
      >
        {split ? (
          <>
            {/* Behind the rider: a quiet trail. Ahead: the bright road that shrinks as they ride. */}
            <Polyline
              testID="route-covered"
              coordinates={split.covered.map(toLatLng)}
              strokeColor={`${c.inkSubtle}88`}
              strokeWidth={5}
              lineCap="round"
              lineJoin="round"
              zIndex={1}
            />
            <Polyline
              testID="route-remaining"
              coordinates={split.remaining.map(toLatLng)}
              strokeColor={PIN_EMBER}
              strokeWidth={6}
              lineCap="round"
              lineJoin="round"
              zIndex={2}
            />
          </>
        ) : (
          // Before dispatch the line is only the planned way; dashed and faint says so.
          <Polyline
            testID="tracker-route"
            coordinates={line.map(toLatLng)}
            strokeColor={`${PIN_EMBER}73`}
            strokeWidth={4}
            lineCap="round"
            lineJoin="round"
            lineDashPattern={[8, 6]}
          />
        )}
        <Marker testID="pin-kitchen" coordinate={toLatLng(kitchen)} title={t('map.kitchen')} anchor={{ x: 0.5, y: 0.5 }} tracksViewChanges={false}>
          <View style={[styles.pin, { backgroundColor: PIN_EMBER }]}>
            <ChefHat size={14} color="#fff" />
          </View>
        </Marker>
        <Marker testID="pin-drop" coordinate={toLatLng(drop)} title={t('map.drop')} anchor={{ x: 0.5, y: 0.5 }} zIndex={3}>
          <View style={styles.haloBox}>
            <RadarRing pulse={dropPulse} color={PIN_EMERALD} size={88} />
            <View style={[styles.pin, { backgroundColor: PIN_EMERALD }]}>
              <Home size={14} color="#fff" />
            </View>
          </View>
        </Marker>
        {rider ? (
          <Marker testID="pin-rider" coordinate={toLatLng(rider)} title={t('map.rider')} anchor={{ x: 0.5, y: 0.5 }} flat rotation={heading} zIndex={4}>
            <View style={styles.haloBox}>
              <RadarRing pulse={riderPulse} color={PIN_EMERALD} size={64} />
              {/* Drawn nose-up, so the marker's rotation is the heading (0° = north). */}
              <View style={styles.nose}>
                <Navigation2 size={12} color={PIN_EMBER} fill={PIN_EMBER} />
              </View>
              <View style={styles.scooter}>
                <View style={{ transform: [{ rotate: '-90deg' }] }}>
                  <Bike size={16} color="#fff" />
                </View>
              </View>
            </View>
          </Marker>
        ) : null}
      </MapView>

      <View style={styles.overlayTop} pointerEvents="box-none">
        {pillView}
        {simulating ? (
          <View style={[styles.simBadge, { backgroundColor: c.card, borderColor: c.hairline }]} testID="live-simulated">
            <Txt variant="caption" style={{ color: c.accent, fontWeight: '700' }}>
              {t('live.simulated')}
            </Txt>
          </View>
        ) : null}
      </View>

      {!following ? (
        <View style={[styles.paused, { backgroundColor: c.card }]} pointerEvents="none" testID="live-follow-paused">
          <Txt variant="caption" tone="muted">
            {t('live.followPaused')}
          </Txt>
        </View>
      ) : null}

      <View style={styles.controls} pointerEvents="box-none">
        <Tap
          testID="map-recenter"
          accessibilityLabel={t('map.recenter')}
          onPress={recenter}
          haptic="tap"
          style={[styles.control, { backgroundColor: following ? c.card : c.accent, borderColor: c.hairline }]}
        >
          <Crosshair size={16} color={following ? c.ink : '#fff'} />
          <Txt variant="caption" style={{ color: following ? c.ink : '#fff', fontWeight: '600' }}>
            {t('map.recenter')}
          </Txt>
        </Tap>
        <Tap
          testID="live-expand"
          accessibilityLabel={t(expanded ? 'live.collapse' : 'live.expand')}
          onPress={toggleExpand}
          haptic={false}
          style={[styles.control, { backgroundColor: c.card, borderColor: c.hairline }]}
        >
          {expanded ? <Minimize2 size={16} color={c.ink} /> : <Maximize2 size={16} color={c.ink} />}
          <Txt variant="caption" style={{ fontWeight: '600' }}>
            {t(expanded ? 'live.collapse' : 'live.expand')}
          </Txt>
        </Tap>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { borderRadius: radius.xl, overflow: 'hidden', borderWidth: 1 },
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    alignSelf: 'flex-start',
    paddingHorizontal: space.sm,
    paddingVertical: 6,
    borderRadius: radius.pill,
    borderWidth: 1,
    shadowColor: '#000',
    shadowOpacity: 0.12,
    shadowRadius: 6,
    shadowOffset: { width: 0, height: 2 },
  },
  liveBadge: { flexDirection: 'row', alignItems: 'center', gap: 4 },
  dotWrap: { width: 14, height: 14, alignItems: 'center', justifyContent: 'center' },
  dotHalo: { position: 'absolute', width: 8, height: 8, borderRadius: 4 },
  dot: { width: 8, height: 8, borderRadius: 4 },
  overlayTop: { position: 'absolute', top: space.sm, left: space.sm, right: space.sm, flexDirection: 'row', justifyContent: 'space-between' },
  simBadge: { paddingHorizontal: space.sm, paddingVertical: 4, borderRadius: radius.pill, borderWidth: 1 },
  paused: { position: 'absolute', left: space.sm, bottom: space.sm + 4, paddingHorizontal: space.sm, paddingVertical: 3, borderRadius: radius.pill },
  controls: { position: 'absolute', right: space.sm, bottom: space.sm, flexDirection: 'row', gap: space.xs },
  control: { flexDirection: 'row', alignItems: 'center', gap: 5, paddingHorizontal: space.sm, height: 36, borderRadius: 18, borderWidth: 1 },
  pin: { width: 28, height: 28, borderRadius: 14, alignItems: 'center', justifyContent: 'center', borderWidth: 2, borderColor: '#fff' },
  haloBox: { width: 88, height: 88, alignItems: 'center', justifyContent: 'center' },
  ring: { position: 'absolute', borderWidth: 1.5 },
  nose: { position: 'absolute', top: 14 },
  scooter: {
    width: 32,
    height: 32,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 2,
    borderColor: '#fff',
    backgroundColor: '#1F2430',
  },
});
