import AsyncStorage from '@react-native-async-storage/async-storage';
import { fetchCatalog, postQuote } from '@/api/endpoints';
import { Endpoints, isWsServerEvent, WS_PATH } from '@/api/types';
import { clearTokens, setTokens, __resetTokenMemory } from '@/auth/tokenStorage';
import { __resetRefreshState } from '@/api/client';
import { buildWallet, isAppExclusive, offerBadge, offerHeadline, visibleOffers } from '@/domain/offers';
import { buildBillRows, directSavingsMessage, freeDeliveryProgress } from '@/domain/quote';
import { __clearCatalogMemory, hydrateCatalogCache, saveCatalog } from '@/hooks/catalogCache';
import { loadCatalog } from '@/hooks/useCatalog';
import { catalog, quote, store } from './helpers/fixtures';
import { bodyOf, installFetch } from './helpers/http';

beforeEach(async () => {
  __resetTokenMemory();
  __resetRefreshState();
  __clearCatalogMemory();
  await clearTokens();
  await AsyncStorage.clear();
});

describe('v3.0 endpoint contract', () => {
  test('paths match the locked backend contract byte-for-byte', () => {
    expect(Endpoints.requestOtp).toBe('/api/v1/app/auth/request-otp');
    expect(Endpoints.verifyOtp).toBe('/api/v1/app/auth/verify-otp');
    expect(Endpoints.refresh).toBe('/api/v1/app/auth/refresh');
    expect(Endpoints.logout).toBe('/api/v1/app/auth/logout');
    expect(Endpoints.stores).toBe('/api/v1/app/stores');
    expect(Endpoints.catalog).toBe('/api/v1/app/catalog');
    expect(Endpoints.quote).toBe('/api/v1/app/quote');
    expect(Endpoints.me).toBe('/api/v1/app/me');
    expect(Endpoints.addresses).toBe('/api/v1/app/addresses');
    expect(Endpoints.favorites).toBe('/api/v1/app/favorites');
    expect(Endpoints.orders).toBe('/api/v1/app/orders');
    expect(Endpoints.order(7)).toBe('/api/v1/app/orders/7');
    expect(Endpoints.cancelOrder(7)).toBe('/api/v1/app/orders/7/cancel');
    expect(Endpoints.reviewOrder(7)).toBe('/api/v1/app/orders/7/review');
    expect(WS_PATH).toBe('/ws/app');
  });

  test('WebSocket event guard accepts only the five server events', () => {
    expect(isWsServerEvent({ event: 'STATUS_UPDATED', orderId: 1, status: 'PREPARING' })).toBe(true);
    expect(isWsServerEvent({ event: 'CATALOG_UPDATED', storeCode: 'ANN' })).toBe(true);
    expect(isWsServerEvent({ event: 'PONG' })).toBe(false);
    expect(isWsServerEvent('STATUS_UPDATED')).toBe(false);
    expect(isWsServerEvent(null)).toBe(false);
  });
});

describe('/quote request mapping', () => {
  test('sends the exact camelCase body and attaches the Bearer token when signed in', async () => {
    await setTokens('access-1', 'refresh-1');
    const fetchMock = installFetch((url) => (url.endsWith(Endpoints.quote) ? { body: quote } : undefined));
    const body = {
      storeCode: 'ANN',
      fulfillmentType: 'DELIVERY' as const,
      items: [{ menuItemId: 101, quantity: 2, modifiers: [{ groupId: 1, optionId: 11 }], itemTag: 'For Mom' }],
      offerCode: 'APPFIRST',
      redeemPoints: 20,
    };
    const res = await postQuote(body);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit & { headers: Record<string, string> }];
    expect(url).toBe('http://192.168.1.6:8000/api/v1/app/quote');
    expect(init.method).toBe('POST');
    expect(init.headers.Authorization).toBe('Bearer access-1');
    expect(bodyOf(init)).toEqual(body);
    expect(res.grandTotal).toBe(281.4);
    expect(res.directSavingsVsAggregator).toBe(86);
  });

  test('works for guests without any Authorization header', async () => {
    const fetchMock = installFetch(() => ({ body: quote }));
    await postQuote({ storeCode: 'ANN', fulfillmentType: 'SELF_PICKUP', items: [{ menuItemId: 301, quantity: 1 }] });
    const init = fetchMock.mock.calls[0]?.[1] as { headers: Record<string, string> };
    expect(init.headers.Authorization).toBeUndefined();
  });
});

describe('quote → UI mapping', () => {
  test('bill shows CGST 2.5% + SGST 2.5%, discounts and a struck FREE delivery', () => {
    const rows = buildBillRows(quote, 'DELIVERY', store);
    const byKey = Object.fromEntries(rows.map((r) => [r.key, r]));
    expect(byKey.subtotal).toMatchObject({ label: 'Item Total', amount: 378 });
    expect(byKey.offer).toMatchObject({ label: 'Promo (APPFIRST)', amount: 100, kind: 'discount' });
    expect(byKey.loyalty).toMatchObject({ amount: 20, kind: 'discount' });
    expect(byKey.delivery).toMatchObject({ kind: 'free', amount: 0, strikeAmount: 30 });
    expect(byKey.packaging).toMatchObject({ amount: 10 });
    expect(byKey.cgst).toMatchObject({ label: 'CGST 2.5%', amount: 6.7 });
    expect(byKey.sgst).toMatchObject({ label: 'SGST 2.5%', amount: 6.7 });
    expect(rows[rows.length - 1]).toMatchObject({ key: 'total', label: 'Grand Total', amount: 281.4 });
    // Self-pickup never shows a delivery row.
    expect(buildBillRows(quote, 'SELF_PICKUP', store).some((r) => r.key === 'delivery')).toBe(false);
  });

  test('free-delivery progress is driven by the server freeDeliveryGap', () => {
    const locked = freeDeliveryProgress({ freeDeliveryGap: 121, subtotal: 178 }, store);
    expect(locked.unlocked).toBe(false);
    expect(locked.message).toBe('Add ₹121 more for FREE delivery');
    expect(locked.progress).toBeCloseTo(178 / 299, 3);
    const unlocked = freeDeliveryProgress({ freeDeliveryGap: 0, subtotal: 320 }, store);
    expect(unlocked).toMatchObject({ unlocked: true, progress: 1, message: 'Yay! FREE delivery unlocked' });
  });

  test('direct savings copy uses directSavingsVsAggregator', () => {
    expect(directSavingsMessage(quote)).toBe(
      'You save ₹86 vs. aggregator apps — ₹0 platform fee & direct store prices',
    );
    expect(directSavingsMessage({ directSavingsVsAggregator: 0 })).toBeNull();
  });

  test('only ALL + APP active offers are shown, APP gets the APP EXCLUSIVE badge', () => {
    const codes = visibleOffers(catalog.offers).map((o) => o.code);
    expect(codes).toEqual(['APPFIRST', 'FLAT75']);
    const [app, all] = visibleOffers(catalog.offers);
    expect(isAppExclusive(app!)).toBe(true);
    expect(offerBadge(app!)).toBe('APP EXCLUSIVE');
    expect(offerBadge(all!)).toBeNull();
    expect(offerHeadline(app!)).toBe('40% OFF up to ₹100');
    expect(offerHeadline(all!)).toBe('FLAT ₹75 OFF');
  });

  test('coupon wallet puts eligible first and shows the exact server lock reason', () => {
    const wallet = buildWallet(catalog.offers, quote.offerEligibility);
    expect(wallet.map((w) => [w.offer.code, w.eligible])).toEqual([
      ['APPFIRST', true],
      ['FLAT75', false],
    ]);
    expect(wallet[1]?.lockedReason).toBe('Add ₹121 more to unlock');
  });
});

describe('catalog ETag revalidation & cold-start cache', () => {
  test('sends If-None-Match and serves the cached copy on 304', async () => {
    await saveCatalog('ANN', catalog, 'W/"v42"');
    __clearCatalogMemory();
    // Cold start: hydrate from AsyncStorage before the first render.
    const cached = await hydrateCatalogCache('ANN');
    expect(cached?.data.catalogVersion).toBe(42);

    const fetchMock = installFetch((url, init) =>
      url.includes('/catalog?store_code=ANN') && init.headers?.['If-None-Match'] === 'W/"v42"' ? { status: 304 } : undefined,
    );
    const data = await loadCatalog('ANN');
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(data.catalogVersion).toBe(42);
  });

  test('stores the new ETag when the catalog changed', async () => {
    installFetch(() => ({ body: { ...catalog, catalogVersion: 43 }, headers: { ETag: 'W/"v43"' } }));
    const res = await fetchCatalog('ANN', null);
    expect(res.notModified).toBe(false);
    const data = await loadCatalog('ANN');
    expect(data.catalogVersion).toBe(43);
    const raw = JSON.parse((await AsyncStorage.getItem('sandos:catalog:ANN')) as string);
    expect(raw.etag).toBe('W/"v43"');
  });
});
