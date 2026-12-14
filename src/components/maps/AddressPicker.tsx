import { useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, KeyboardAvoidingView, Modal, Platform, StyleSheet, View } from 'react-native';
import MapView, { PROVIDER_DEFAULT, PROVIDER_GOOGLE, type Region } from 'react-native-maps';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import * as Crypto from 'expo-crypto';
import { MapPin, Search, X } from 'lucide-react-native';
import { autocompletePlaces, fetchPlace, reverseGeocode, type MapsPlace, type PlaceSuggestion } from '@/api/v33';
import { Button, Tap, TextField, Txt } from '@/components/ui';
import { currentMapsEngine } from '@/config/mapsEngine';
import {
  PlacesSession,
  ReverseGeocodeDebouncer,
  pickedAddress,
  samePlace,
  shouldAutocomplete,
  type MapPoint,
  type PickedAddress,
} from '@/domain/maps';
import { useDebouncedValue } from '@/hooks/useDebouncedValue';
import { useT } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { useColors, useTheme } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import obsidian from './styles/obsidian.json';
import daylight from './styles/daylight.json';
import { PIN_EMERALD } from './TrackerMap';

const ZOOMED = { latitudeDelta: 0.004, longitudeDelta: 0.004 };

interface Props {
  visible: boolean;
  start: MapPoint;
  onClose: () => void;
  onPick: (picked: PickedAddress) => void;
}

/**
 * Full-screen delivery-pin picker: drag the map under a fixed pin (each stop is reverse-geocoded after a
 * 600 ms debounce) or search with Places Autocomplete, whose calls share one UUID `session_token` that the
 * place-details call closes.
 */
export function AddressPicker({ visible, start, onClose, onPick }: Props) {
  const c = useColors();
  const { scheme } = useTheme();
  const t = useT();
  const insets = useSafeAreaInsets();
  const engine = currentMapsEngine();
  const mapRef = useRef<MapView>(null);

  const [query, setQuery] = useState('');
  const debounced = useDebouncedValue(query, 250);
  const [suggestions, setSuggestions] = useState<PlaceSuggestion[]>([]);
  const [searchOff, setSearchOff] = useState(false);
  const [place, setPlace] = useState<MapsPlace | null>(null);
  const [locating, setLocating] = useState(false);
  const [failed, setFailed] = useState(false);
  const target = useRef<MapPoint | null>(null);

  const session = useMemo(() => new PlacesSession(() => Crypto.randomUUID()), []);
  const debouncer = useMemo(
    () =>
      new ReverseGeocodeDebouncer<MapsPlace>(
        (p) => reverseGeocode(p.lat, p.lng),
        (_p, r) => {
          setPlace(r);
          setLocating(false);
          setFailed(false);
        },
        () => {
          setLocating(false);
          setFailed(true);
        },
      ),
    [],
  );

  useEffect(() => () => debouncer.cancel(), [debouncer]);

  useEffect(() => {
    if (!visible) {
      session.reset();
      debouncer.cancel();
      return;
    }
    setPlace(null);
    setQuery('');
    setSuggestions([]);
    setLocating(debouncer.submit(start));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [visible]);

  useEffect(() => {
    if (!shouldAutocomplete(debounced)) {
      setSuggestions([]);
      return;
    }
    const ctl = new AbortController();
    autocompletePlaces(debounced.trim(), session.tokenForQuery(), ctl.signal)
      .then((r) => {
        setSuggestions(r.suggestions);
        setSearchOff(false);
      })
      .catch(() => setSearchOff(true));
    return () => ctl.abort();
  }, [debounced, session]);

  const choose = async (s: PlaceSuggestion) => {
    haptics.select();
    setSuggestions([]);
    setQuery(s.main_text || s.text);
    setLocating(true);
    try {
      const details = await fetchPlace(s.place_id, session.finish());
      const point = { lat: details.lat, lng: details.lng };
      debouncer.markKnown(point);
      target.current = point;
      setPlace(details);
      setFailed(false);
      mapRef.current?.animateToRegion({ latitude: point.lat, longitude: point.lng, ...ZOOMED }, 400);
    } catch {
      setFailed(true);
    } finally {
      setLocating(false);
    }
  };

  const onRegionChangeComplete = (r: Region) => {
    const point = { lat: r.latitude, lng: r.longitude };
    // The programmatic move to a searched place is not a drag: its address is already known.
    if (samePlace(point, target.current, 1e-4)) return;
    target.current = null;
    if (debouncer.submit(point)) {
      setLocating(true);
      setFailed(false);
    }
  };

  const confirm = () => {
    if (!place) return;
    haptics.success();
    onPick(pickedAddress(place));
  };

  return (
    <Modal visible={visible} animationType="slide" presentationStyle="fullScreen" onRequestClose={onClose}>
      <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={{ flex: 1, backgroundColor: c.canvas }}>
        <View style={{ flex: 1 }} testID="address-picker">
          {engine !== 'none' ? (
            <MapView
              ref={mapRef}
              testID="picker-mapview"
              style={StyleSheet.absoluteFill}
              provider={engine === 'google' ? PROVIDER_GOOGLE : PROVIDER_DEFAULT}
              customMapStyle={engine === 'google' ? (scheme === 'dark' ? obsidian : daylight) : undefined}
              userInterfaceStyle={scheme}
              initialRegion={{ latitude: start.lat, longitude: start.lng, ...ZOOMED }}
              onRegionChangeComplete={onRegionChangeComplete}
              showsUserLocation
              rotateEnabled={false}
              pitchEnabled={false}
            />
          ) : (
            <View style={[StyleSheet.absoluteFill, styles.noMap, { backgroundColor: c.cardSunken }]}>
              <Txt tone="muted" center>
                {t('picker.noMap')}
              </Txt>
            </View>
          )}

          {engine !== 'none' ? (
            <View pointerEvents="none" style={styles.pinWrap}>
              <MapPin size={40} color={PIN_EMERALD} fill={PIN_EMERALD} />
            </View>
          ) : null}

          <View style={[styles.top, { paddingTop: insets.top + space.xs }]}>
            <View style={styles.titleRow}>
              <Tap testID="picker-close" accessibilityLabel={t('razorpay.close')} onPress={onClose} style={[styles.round, { backgroundColor: c.card }]}>
                <X size={20} color={c.ink} />
              </Tap>
              <Txt variant="heading" style={{ flex: 1 }}>
                {t('picker.title')}
              </Txt>
            </View>
            <TextField
              testID="picker-search"
              placeholder={t('picker.search')}
              value={query}
              onChangeText={setQuery}
              prefix={<Search size={16} color={c.inkMuted} />}
              autoCorrect={false}
            />
            {searchOff ? (
              <Txt variant="caption" tone="amber">
                {t('picker.searchOff')}
              </Txt>
            ) : null}
            {suggestions.length > 0 ? (
              <FlatList
                testID="picker-suggestions"
                style={[styles.list, { backgroundColor: c.card, borderColor: c.hairline }]}
                keyboardShouldPersistTaps="handled"
                data={suggestions}
                keyExtractor={(s) => s.place_id}
                renderItem={({ item }) => (
                  <Tap testID={`suggestion-${item.place_id}`} onPress={() => void choose(item)} style={styles.suggestion}>
                    <Txt variant="bodyStrong" numberOfLines={1}>
                      {item.main_text || item.text}
                    </Txt>
                    {item.secondary_text ? (
                      <Txt variant="caption" tone="muted" numberOfLines={1}>
                        {item.secondary_text}
                      </Txt>
                    ) : null}
                  </Tap>
                )}
              />
            ) : null}
          </View>

          <View style={[styles.bottom, { backgroundColor: c.card, borderTopColor: c.hairline, paddingBottom: insets.bottom + space.sm }]}>
            <Txt variant="caption" tone="muted">
              {t('picker.hint')}
            </Txt>
            <View style={styles.addressRow} testID="picker-address">
              {locating ? <ActivityIndicator size="small" color={c.accent} /> : null}
              <Txt variant="bodyStrong" numberOfLines={2} style={{ flex: 1 }}>
                {locating ? t('picker.locating') : failed ? t('picker.error') : place?.formatted_address ?? ''}
              </Txt>
            </View>
            <Button testID="picker-confirm" label={t('picker.confirm')} disabled={!place || locating} onPress={confirm} />
          </View>
        </View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  noMap: { alignItems: 'center', justifyContent: 'center', padding: space.xl },
  pinWrap: { position: 'absolute', left: 0, right: 0, top: 0, bottom: 0, alignItems: 'center', justifyContent: 'center', paddingBottom: 40 },
  top: { position: 'absolute', left: space.md, right: space.md, top: 0, gap: space.xs },
  titleRow: { flexDirection: 'row', alignItems: 'center', gap: space.sm },
  round: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center' },
  list: { maxHeight: 260, borderRadius: radius.md, borderWidth: 1 },
  suggestion: { paddingHorizontal: space.md, paddingVertical: space.sm, minHeight: 48, justifyContent: 'center' },
  bottom: { position: 'absolute', left: 0, right: 0, bottom: 0, padding: space.md, gap: space.sm, borderTopWidth: 1 },
  addressRow: { flexDirection: 'row', alignItems: 'center', gap: space.xs, minHeight: 40 },
});
