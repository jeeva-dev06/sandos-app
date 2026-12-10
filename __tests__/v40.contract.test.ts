/**
 * Wire-level v4.0 contract checks against sandos-backend 11429a2:
 * opt-in flags, exact request keys and the group-cart edit-key header.
 */
import AsyncStorage from '@react-native-async-storage/async-storage';
import { __resetRefreshState } from '@/api/client';
import {
  activateSubscription,
  addGroupItem,
  checkoutGroupCart,
  createGroupCart,
  deleteCreation,
  fetchCatalog,
  fetchFlashDrops,
  fetchGroupCart,
  fetchMySubscriptions,
  fetchWallet,
  openSupportTicket,
  postOrderAddon,
  postQuote,
  removeGroupItem,
  reviewOrder,
  saveCreation,
  sendArrivalSignal,
  sendOrderMessage,
  uploadCustomerPhoto,
} from '@/api/endpoints';
import { GroupSocket, type SocketLike } from '@/api/socket';
import { clearTokens, setTokens } from '@/auth/tokenStorage';
import { DEV_DEFAULT_SERVER_URL, useServerConfig } from '@/config/serverUrl';
import { DEFAULT_EXTRAS, buildOrderExtras, buildQuoteExtras } from '@/domain/checkoutExtras';
import { homeAddress, itemV4Fields, makeV4Order, orderV4Fields, quote, quoteV4 } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';

const urlOf = (mock: jest.Mock, i = -1) => String(mock.mock.calls.at(i)?.[0]);
const initOf = (mock: jest.Mock, i = -1) => mock.mock.calls.at(i)?.[1] as RequestInit & { headers: Record<string, string> };

const groupView = {
  code: 'SND-7K2QXM',
  status: 'OPEN',
  fulfillmentType: 'SELF_PICKUP',
  storeId: 1,
  perPersonBudgetCap: null,
  isHost: false,
  expiresAtIst: '2026-12-10T13:00:00+05:30',
  version: 2,
  orderId: null,
  participants: [],
  totals: null,
  splitSummary: [],
};

beforeEach(async () => {
  __resetRefreshState();
  await clearTokens();
  await AsyncStorage.clear();
  useServerConfig.setState({ baseUrl: DEV_DEFAULT_SERVER_URL });
});

describe('opt-in flags', () => {
  test('GET /catalog sends ?store_code=…&apiVersion=4 and the bearer token when signed in (tier-aware ETag)', async () => {
    await setTokens('acc', 'ref');
    const fetchMock = installFetch(() => ({ body: { stores: [], categories: [], items: [], combos: [] }, headers: { ETag: 'W/"v4"' } }));
    const res = await fetchCatalog('ANN', 'W/"old"');
    const url = new URL(urlOf(fetchMock));
    expect(url.pathname).toBe('/api/v1/app/catalog');
    expect(url.searchParams.get('store_code')).toBe('ANN');
    expect(url.searchParams.get('apiVersion')).toBe('4');
    expect(initOf(fetchMock).headers.Authorization).toBe('Bearer acc');
    expect(initOf(fetchMock).headers['If-None-Match']).toBe('W/"old"');
    expect(res).toMatchObject({ notModified: false, etag: 'W/"v4"' });
  });

  test('GET /catalog as a guest still opts in, without any Authorization header', async () => {
    const fetchMock = installFetch(() => ({ body: { stores: [], categories: [], items: [], combos: [] } }));
    await fetchCatalog('ANN');
    expect(new URL(urlOf(fetchMock)).searchParams.get('apiVersion')).toBe('4');
    expect(initOf(fetchMock).headers.Authorization).toBeUndefined();
  });

  test('POST /quote carries apiVersion 4 and only the v4 keys that were opted into', async () => {
    const fetchMock = installFetch(() => ({ body: {} }));
    const extras = buildQuoteExtras({ ...DEFAULT_EXTRAS, useWallet: true }, { fulfillment: 'DINE_IN', tableNumber: 'a4', flashDropId: 3, signedIn: true });
    await postQuote({ storeCode: 'ANN', fulfillmentType: 'DINE_IN', items: [], ...extras });
    expect(bodyOf(initOf(fetchMock))).toEqual({
      storeCode: 'ANN',
      fulfillmentType: 'DINE_IN',
      items: [],
      apiVersion: 4,
      tableNumber: 'A4',
      flashDropId: 3,
      useWalletBalance: true,
    });
  });

  test('POST /orders extras use the exact AppOrderIn keys', () => {
    const body = buildOrderExtras({ ...DEFAULT_EXTRAS, cutlery: true, dips: ['Peri-peri'], gift: true, hidePrices: false });
    expect(body).toEqual({ includeCutlery: true, dipSelections: ['Peri-peri'], isGift: true });
  });
});

describe('v4 request bodies', () => {
  beforeEach(async () => setTokens('acc', 'ref'));

  test('flash drops: GET ?store_code=', async () => {
    const fetchMock = installFetch(() => ({ body: { flashDrops: [], serverTimeIst: '2026-12-10T10:00:00+05:30' } }));
    await fetchFlashDrops('ANN');
    const url = new URL(urlOf(fetchMock));
    expect(url.pathname).toBe('/api/v1/app/flash-drops');
    expect(url.searchParams.get('store_code')).toBe('ANN');
  });

  test('saved creations: POST SavedCreationIn → {creation}; DELETE answers 204', async () => {
    const fetchMock = installFetch((url, init) => {
      if (init.method === 'DELETE') return { status: 204 };
      return { status: 201, body: { creation: { id: 4, label: 'Mine' } } };
    });
    const c = await saveCreation({ storeCode: 'ANN', label: 'Mine', menuItemId: 101, optionIds: [12], itemTag: 'For Me' });
    expect(c).toMatchObject({ id: 4 });
    expect(bodyOf(initOf(fetchMock))).toEqual({ storeCode: 'ANN', label: 'Mine', menuItemId: 101, optionIds: [12], itemTag: 'For Me' });
    await expect(deleteCreation(4)).resolves.toBe(true);
    expect(urlOf(fetchMock)).toMatch(/\/api\/v1\/app\/saved-creations\/4$/);
  });

  test('photo upload: multipart with the single field "file", no JSON content type', async () => {
    const fetchMock = installFetch(() => ({ status: 201, body: { url: '/uploads/c_0123456789abcdef0123456789abcdef.jpg' } }));
    const append = jest.spyOn(FormData.prototype, 'append');
    const up = await uploadCustomerPhoto({ uri: 'file:///p.heic', mimeType: 'image/heic' });
    // HEIC is not accepted by the server: sent as JPEG under the fixed name.
    expect(append).toHaveBeenCalledWith('file', { uri: 'file:///p.heic', name: 'photo.jpg', type: 'image/jpeg' });
    append.mockRestore();
    expect(up?.url).toMatch(/^\/uploads\/c_[0-9a-f]{32}\.jpg$/);
    const init = initOf(fetchMock);
    expect(init.body).toBeInstanceOf(FormData);
    expect([...(init.body as FormData).keys()]).toEqual(['file']);
    expect(init.headers['Content-Type']).toBeUndefined();
  });

  test('wallet and subscriptions: GET shapes; activate posts {planCode, paymentMode: WALLET}', async () => {
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/wallet')) return { body: { walletBalance: 120, transactions: [] } };
      if (url.endsWith('/subscriptions/me')) return { body: { subscriptions: [], active: [] } };
      if (url.endsWith('/subscriptions/activate') && init.method === 'POST') return { status: 201, body: { subscription: { id: 1 }, walletBalance: 21 } };
      return undefined;
    });
    expect(await fetchWallet()).toEqual({ walletBalance: 120, transactions: [] });
    expect(await fetchMySubscriptions()).toEqual({ subscriptions: [], active: [] });
    expect(await activateSubscription('SANDOS_PASS')).toMatchObject({ walletBalance: 21 });
    expect(bodyOf(initOf(fetchMock))).toEqual({ planCode: 'SANDOS_PASS', paymentMode: 'WALLET' });
  });

  test('order actions: addon {items}, arrival {signal}, message {body}, support ticket keys', async () => {
    const fetchMock = installFetch((url) => {
      if (url.endsWith('/addon')) return { body: { order: { id: 7 } } };
      if (url.endsWith('/arrival-signal')) return { body: { order: { id: 7, pickupArrivalSignal: 'ARRIVED' } } };
      if (url.endsWith('/messages')) return { status: 201, body: { message: { id: 1, body: 'Ring the bell, please' } } };
      if (url.endsWith('/support')) return { status: 201, body: { ticket: { id: 3, status: 'OPEN' } } };
      return undefined;
    });
    await postOrderAddon(7, [{ menuItemId: 201, quantity: 1, optionIds: [], tag: '' }]);
    expect(bodyOf(initOf(fetchMock))).toEqual({ items: [{ menuItemId: 201, quantity: 1, optionIds: [], tag: '' }] });
    expect((await sendArrivalSignal(7, 'ARRIVED')).order.pickupArrivalSignal).toBe('ARRIVED');
    expect(bodyOf(initOf(fetchMock))).toEqual({ signal: 'ARRIVED' });
    expect((await sendOrderMessage(7, 'Ring the bell, please')).body).toBe('Ring the bell, please');
    expect(bodyOf(initOf(fetchMock))).toEqual({ body: 'Ring the bell, please' });
    await openSupportTicket(7, { affectedItemName: 'Whole order', issueType: 'COLD', description: 'Lukewarm' });
    expect(urlOf(fetchMock)).toMatch(/\/api\/v1\/app\/orders\/7\/support$/);
    expect(bodyOf(initOf(fetchMock))).toEqual({ affectedItemName: 'Whole order', issueType: 'COLD', description: 'Lukewarm' });
  });

  test('review: photos and dishFeedback keys', async () => {
    const fetchMock = installFetch(() => ({ status: 201, body: { review: { id: 1, photos: ['/uploads/c_a.jpg'] } } }));
    await reviewOrder(7, {
      foodRating: 5,
      tags: [],
      comment: null,
      photos: ['/uploads/c_0123456789abcdef0123456789abcdef.jpg'],
      dishFeedback: [{ menuItemId: 201, isPositive: true, tags: ['Loved It'] }],
    });
    expect(bodyOf(initOf(fetchMock))).toMatchObject({
      photos: ['/uploads/c_0123456789abcdef0123456789abcdef.jpg'],
      dishFeedback: [{ menuItemId: 201, isPositive: true, tags: ['Loved It'] }],
    });
  });
});

describe('group carts', () => {
  test('create (host, bearer) posts GroupCartIn', async () => {
    await setTokens('acc', 'ref');
    const fetchMock = installFetch(() => ({ status: 201, body: { groupCart: { ...groupView, isHost: true } } }));
    await createGroupCart({ storeCode: 'ANN', fulfillmentType: 'SELF_PICKUP', hostName: 'Priya', perPersonBudgetCap: 300 });
    expect(urlOf(fetchMock)).toMatch(/\/api\/v1\/app\/group-carts$/);
    expect(initOf(fetchMock).headers.Authorization).toBe('Bearer acc');
    expect(bodyOf(initOf(fetchMock))).toEqual({ storeCode: 'ANN', fulfillmentType: 'SELF_PICKUP', hostName: 'Priya', perPersonBudgetCap: 300 });
  });

  test('a guest views and adds without a token; the edit key comes back with the line', async () => {
    const fetchMock = installFetch((url, init) => {
      if (url.endsWith('/items') && init.method === 'POST') return { status: 201, body: { itemId: 12, editKey: 'ek_abc', groupCart: groupView } };
      if (url.endsWith('/group-carts/SND-7K2QXM')) return { body: { groupCart: groupView } };
      return undefined;
    });
    expect(await fetchGroupCart('SND-7K2QXM')).toEqual({ groupCart: groupView });
    expect(initOf(fetchMock).headers.Authorization).toBeUndefined();
    const added = await addGroupItem('SND-7K2QXM', { participantName: 'Divya', menuItemId: 201, quantity: 2, optionIds: [], note: 'No onion' });
    expect(added).toMatchObject({ itemId: 12, editKey: 'ek_abc' });
    expect(urlOf(fetchMock)).toMatch(/\/api\/v1\/app\/group-carts\/SND-7K2QXM\/items$/);
    expect(bodyOf(initOf(fetchMock))).toEqual({ participantName: 'Divya', menuItemId: 201, quantity: 2, optionIds: [], note: 'No onion' });
  });

  test('DELETE …/items/{id} sends the line’s key in X-Edit-Key (never in the URL or body)', async () => {
    const fetchMock = installFetch((url, init) => (init.method === 'DELETE' ? { body: { groupCart: groupView } } : undefined));
    await removeGroupItem('SND-7K2QXM', 12, 'ek_abc');
    const init = initOf(fetchMock);
    expect(urlOf(fetchMock)).toMatch(/\/api\/v1\/app\/group-carts\/SND-7K2QXM\/items\/12$/);
    expect(urlOf(fetchMock)).not.toContain('ek_abc');
    expect(init.method).toBe('DELETE');
    expect(init.headers['X-Edit-Key']).toBe('ek_abc');
    expect(init.body).toBeUndefined();
    await removeGroupItem('SND-7K2QXM', 13, null);
    expect(initOf(fetchMock).headers['X-Edit-Key']).toBeUndefined();
  });

  test('checkout (host) posts GroupCheckoutIn and reads {order, splitSummary, code}', async () => {
    await setTokens('acc', 'ref');
    const fetchMock = installFetch(() => ({ body: { order: { id: 55 }, splitSummary: [], code: 'SND-7K2QXM' } }));
    const res = await checkoutGroupCart('SND-7K2QXM', { clientOrderId: 'c-1', paymentMethod: 'PAY_AT_PICKUP', addressId: null, tableNumber: null });
    expect(res).toMatchObject({ code: 'SND-7K2QXM', splitSummary: [] });
    expect(bodyOf(initOf(fetchMock))).toEqual({ clientOrderId: 'c-1', paymentMethod: 'PAY_AT_PICKUP', addressId: null, tableNumber: null });
  });

  describe('/ws/group/{code}', () => {
    class FakeSocket implements SocketLike {
      static instances: FakeSocket[] = [];
      readyState = 0;
      sent: string[] = [];
      onopen: SocketLike['onopen'] = null;
      onmessage: SocketLike['onmessage'] = null;
      onclose: SocketLike['onclose'] = null;
      onerror: SocketLike['onerror'] = null;
      constructor(public url: string, public options: { headers: Record<string, string> }) {
        FakeSocket.instances.push(this);
      }
      send(d: string) {
        this.sent.push(d);
      }
      close() {
        this.readyState = 3;
      }
    }

    beforeEach(() => {
      jest.useFakeTimers();
      FakeSocket.instances = [];
    });
    afterEach(() => jest.useRealTimers());

    test('connects with no token anywhere, pings with text "ping", refetches on GROUP_CART_UPDATED, stops on 1008', async () => {
      await setTokens('acc', 'ref');
      const onUpdate = jest.fn();
      const onGone = jest.fn();
      const sock = new GroupSocket({
        baseUrl: 'https://api.sandos.app',
        code: 'SND-7K2QXM',
        onUpdate,
        onGone,
        factory: (url, options) => new FakeSocket(url, options),
      });
      sock.start();
      const s = FakeSocket.instances[0]!;
      expect(s.url).toBe('wss://api.sandos.app/ws/group/SND-7K2QXM');
      expect(s.url).not.toMatch(/token|acc|Bearer/);
      expect(s.options.headers).toEqual({});
      s.readyState = 1;
      s.onopen?.({});
      jest.advanceTimersByTime(20_000);
      expect(s.sent).toEqual(['ping']);
      s.onmessage?.({ data: JSON.stringify({ type: 'READY', event: 'READY', code: 'SND-7K2QXM' }) });
      s.onmessage?.({ data: JSON.stringify({ type: 'PONG' }) });
      expect(onUpdate).not.toHaveBeenCalled();
      s.onmessage?.({ data: JSON.stringify({ type: 'GROUP_CART_UPDATED', event: 'GROUP_CART_UPDATED', code: 'SND-7K2QXM', version: 3, status: 'OPEN' }) });
      expect(onUpdate).toHaveBeenCalledTimes(1);
      s.onclose?.({ code: 1008 } as never);
      expect(onGone).toHaveBeenCalledTimes(1);
      jest.advanceTimersByTime(60_000);
      expect(FakeSocket.instances).toHaveLength(1); // no reconnect to an unknown code
      sock.stop();
    });
  });
});

describe('exact v4 response shapes (11429a2 serializers)', () => {
  const sorted = (o: object) => Object.keys(o).sort();

  test('order_v4_fields: every key, nothing invented (no delayApologySentAt / completedAtIst)', () => {
    expect(sorted(orderV4Fields())).toEqual(
      [
        'tableNumber', 'walletAmountUsed', 'amountPayable', 'flashDiscount', 'mealPackDiscount', 'includeCutlery',
        'sauceOnSide', 'dipSelections', 'isGift', 'giftNote', 'hidePricesOnReceipt', 'billingCompanyName',
        'billingGstin', 'recipientName', 'recipientPhone', 'shareTrackToken', 'shareTrackUrl', 'pickupArrivalSignal',
        'pickupArrivalAtIst', 'sealVerified', 'packingVerifiedAtIst', 'quotedEtaMins', 'progressPercent', 'stageLabel',
        'etaMins', 'addonCount', 'canAddItems', 'addonWindowEndsAtIst', 'riderLocation', 'doorstepPhotoUrl', 'invoicePdfUrl',
      ].sort(),
    );
    const order = makeV4Order();
    expect(order).not.toHaveProperty('delayApologySentAt');
    expect(order).not.toHaveProperty('completedAtIst');
    expect(order.shareTrackUrl).toBe(`/track/${order.shareTrackToken}`);
  });

  test('item_to_app_v4 additions', () => {
    expect(sorted(itemV4Fields)).toEqual(
      ['nameTa', 'descriptionTa', 'dietaryTags', 'allergens', 'portionInfo', 'caloriesKcal', 'proteinG', 'minLoyaltyTier', 'verifiedPhotos'].sort(),
    );
  });

  test('v4 quote adds exactly eight keys to the v3 quote', () => {
    const added = sorted(quoteV4).filter((k) => !(k in quote));
    expect(added).toEqual(
      ['flashDropId', 'flashDropDiscount', 'mealPackDiscount', 'deliveryFeeWaivedByPass', 'walletBalance', 'walletAmountUsed', 'amountPayable', 'customerTier'].sort(),
    );
  });

  test('address_to_dict carries deliveryPresets and gatePhotoUrl', () => {
    expect(sorted(homeAddress)).toEqual(
      ['id', 'label', 'recipientName', 'recipientPhone', 'addressLine1', 'addressLine2', 'landmark', 'city', 'pincode', 'lat', 'lng', 'isDefault', 'deliveryPresets', 'gatePhotoUrl'].sort(),
    );
  });
});
