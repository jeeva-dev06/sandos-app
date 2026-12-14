/**
 * v3.3.1 screens on iOS: the tracker map (Ember kitchen / Emerald drop pins, road polyline, rider marker only
 * once dispatched) and the address picker (600 ms reverse-geocode on map stop, Places autocomplete sharing one
 * session token that place details closes).
 */
import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { V33Endpoints } from '@/api/v33';
import { AddressPicker } from '@/components/maps/AddressPicker';
import { TrackerMap } from '@/components/maps/TrackerMap';
import { currentMapsEngine, currentMapsLabel } from '@/config/mapsEngine';
import { encodePolyline } from '@/domain/maps';
import { makeOrder } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';
import { renderWithProviders, seedBrowse, testQueryClient } from './helpers/render';

const drop = { lat: 12.955, lng: 80.245 };
const deliveryOrder = (status: string, id: number) =>
  makeOrder({
    id,
    status: status as never,
    fulfillmentType: 'DELIVERY',
    deliveryAddress: {
      label: 'HOME',
      recipientName: 'Asha',
      recipientPhone: '9876543210',
      addressLine1: '12 Lake View Rd',
      city: 'Chennai',
      pincode: '600097',
      ...drop,
    } as never,
  });

describe('maps engine on iOS', () => {
  test('without a build key iOS falls back to Apple Maps and says so', () => {
    expect(currentMapsEngine()).toBe('apple');
    expect(currentMapsLabel()).toBe('Maps: Apple Maps fallback (no GOOGLE_MAPS_API_KEY)');
  });
});

describe('TrackerMap', () => {
  test('before dispatch: kitchen + drop pins and the road, but no rider', async () => {
    const line = encodePolyline([{ lat: 12.9416, lng: 80.2362 }, { lat: 12.95, lng: 80.24 }, drop]);
    const fetchMock = installFetch((url) =>
      url.endsWith(V33Endpoints.mapsRoute)
        ? { body: { encoded_polyline: line, distance_meters: 2400, duration_seconds: 540, eta_minutes: 9, provider: 'google' } }
        : undefined,
    );
    await renderWithProviders(<TrackerMap order={deliveryOrder('PREPARING', 501)} />, seedBrowse(testQueryClient()));
    expect(screen.getByTestId('tracker-mapview').props.accessibilityLabel).toBe('provider:default');
    expect(screen.getByTestId('pin-kitchen')).toBeTruthy();
    expect(screen.getByTestId('pin-drop')).toBeTruthy();
    expect(screen.queryByTestId('pin-rider')).toBeNull();
    expect(screen.getByTestId('map-phase')).toHaveTextContent(/Kitchen/i);
    await waitFor(() => expect(fetchMock.mock.calls.some(([u]) => String(u).endsWith(V33Endpoints.mapsRoute))).toBe(true));
    const call = fetchMock.mock.calls.find(([u]) => String(u).endsWith(V33Endpoints.mapsRoute))!;
    expect(bodyOf(call[1] as RequestInit)).toEqual({ origin: expect.any(Object), destination: drop });
  });

  test('out for delivery: the rider marker appears and Recenter is offered', async () => {
    installFetch(() => undefined); // route unavailable → straight line
    await renderWithProviders(<TrackerMap order={deliveryOrder('OUT_FOR_DELIVERY', 502)} />, seedBrowse(testQueryClient()));
    expect(screen.getByTestId('pin-rider')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('map-recenter'));
  });

  test('pickup orders show no map', async () => {
    installFetch(() => undefined);
    await renderWithProviders(<TrackerMap order={makeOrder({ id: 503, fulfillmentType: 'SELF_PICKUP' as never })} />);
    expect(screen.queryByTestId('tracker-map')).toBeNull();
  });
});

describe('AddressPicker', () => {
  const place = {
    place_id: 'p-1',
    formatted_address: '14, 2nd Main Rd, Thoraipakkam, Chennai 600097',
    lat: 12.94,
    lng: 80.236,
    address_components: [
      { long_name: 'Chennai', types: ['locality'] },
      { long_name: '600097', types: ['postal_code'] },
    ],
  };

  test('reverse-geocodes the start pin, then search shares one session token until a place is picked', async () => {
    const autoBodies: { input: string; session_token?: string }[] = [];
    const placeUrls: string[] = [];
    installFetch((url, init) => {
      if (url.includes(V33Endpoints.mapsReverseGeocode)) return { body: place };
      if (url.endsWith(V33Endpoints.mapsAutocomplete)) {
        autoBodies.push(bodyOf(init) as never);
        return { body: { suggestions: [{ place_id: 'p-2', text: 'Anna Nagar, Chennai', main_text: 'Anna Nagar', secondary_text: 'Chennai' }] } };
      }
      if (url.includes('/api/v1/maps/places/p-2')) {
        placeUrls.push(url);
        return { body: { ...place, place_id: 'p-2', lat: 13.085, lng: 80.21 } };
      }
      return undefined;
    });
    const onPick = jest.fn();
    await renderWithProviders(<AddressPicker visible start={{ lat: 12.94, lng: 80.236 }} onClose={jest.fn()} onPick={onPick} />);
    await waitFor(() => expect(screen.getByTestId('picker-address')).toHaveTextContent(/Thoraipakkam/), { timeout: 3000 });

    await fireEvent.changeText(screen.getByTestId('picker-search'), 'an');
    await waitFor(() => expect(autoBodies).toHaveLength(1), { timeout: 3000 });
    await fireEvent.changeText(screen.getByTestId('picker-search'), 'anna');
    await waitFor(() => expect(autoBodies).toHaveLength(2), { timeout: 3000 });
    await waitFor(() => expect(screen.getByTestId('suggestion-p-2')).toBeTruthy());
    const tokens = new Set(autoBodies.map((b) => b.session_token));
    expect(tokens.size).toBe(1);
    const [token] = [...tokens];
    expect(token).toMatch(/^[0-9a-f-]{36}$/i);

    await fireEvent.press(screen.getByTestId('suggestion-p-2'));
    await waitFor(() => expect(placeUrls).toHaveLength(1));
    expect(placeUrls[0]).toContain(`session_token=${token}`);
    await waitFor(() => expect(screen.getByTestId('picker-address')).toHaveTextContent(/Thoraipakkam/));
    await fireEvent.press(screen.getByTestId('picker-confirm'));
    expect(onPick).toHaveBeenCalledWith(expect.objectContaining({ lat: 13.085, lng: 80.21, city: 'Chennai', pincode: '600097' }));
  });
});
