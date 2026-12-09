import { api, apiRaw } from './client';
import {
  Endpoints,
  type Address,
  type AddressInput,
  type AddressPatch,
  type AddressResponse,
  type AddressesResponse,
  type CancelOrderBody,
  type CatalogResponse,
  type CustomerProfile,
  type FavoritesResponse,
  type MeResponse,
  type OkResponse,
  type OrderResponse,
  type OrdersResponse,
  type PlaceOrderBody,
  type QuoteRequest,
  type QuoteResponse,
  type RequestOtpResponse,
  type ReviewBody,
  type ReviewResponse,
  type StoresResponse,
  type UpdateMeBody,
  type VerifyOtpResponse,
} from './types';

/* Auth */
export const requestOtp = (phone: string) =>
  api<RequestOtpResponse>(Endpoints.requestOtp, { method: 'POST', body: { phone } });

export const verifyOtp = (phone: string, otp: string) =>
  api<VerifyOtpResponse>(Endpoints.verifyOtp, { method: 'POST', body: { phone, otp } });

export const logoutRequest = (refreshToken?: string) =>
  api<OkResponse>(Endpoints.logout, {
    method: 'POST',
    body: refreshToken ? { refreshToken } : {},
    auth: 'optional',
    timeoutMs: 5_000,
  });

/* Browse */
export const fetchStores = () => api<StoresResponse>(Endpoints.stores);

export type CatalogFetchResult =
  | { notModified: true }
  | { notModified: false; data: CatalogResponse; etag: string | null };

export async function fetchCatalog(
  storeCode: string,
  etag?: string | null,
): Promise<CatalogFetchResult> {
  const res = await apiRaw<CatalogResponse>(Endpoints.catalog, {
    query: { store_code: storeCode },
    headers: etag ? { 'If-None-Match': etag } : undefined,
  });
  if (res.status === 304) return { notModified: true };
  return { notModified: false, data: res.data as CatalogResponse, etag: res.headers.get('ETag') };
}

export const postQuote = (body: QuoteRequest) =>
  api<QuoteResponse>(Endpoints.quote, { method: 'POST', body, auth: 'optional' });

/* Profile */
export const fetchMe = async (): Promise<CustomerProfile> =>
  unwrapCustomer(await api<MeResponse | CustomerProfile>(Endpoints.me, { auth: 'required' }));

export const patchMe = async (body: UpdateMeBody): Promise<CustomerProfile> =>
  unwrapCustomer(
    await api<MeResponse | CustomerProfile>(Endpoints.me, { method: 'PATCH', body, auth: 'required' }),
  );

function unwrapCustomer(res: MeResponse | CustomerProfile): CustomerProfile {
  return 'customer' in res ? res.customer : res;
}

/* Addresses */
export const fetchAddresses = async (): Promise<Address[]> =>
  (await api<AddressesResponse>(Endpoints.addresses, { auth: 'required' })).addresses;

export const createAddress = async (input: AddressInput): Promise<Address> =>
  (await api<AddressResponse>(Endpoints.addresses, { method: 'POST', body: input, auth: 'required' }))
    .address;

export const updateAddress = async (id: number, patch: AddressPatch): Promise<Address> =>
  (await api<AddressResponse>(Endpoints.address(id), { method: 'PATCH', body: patch, auth: 'required' }))
    .address;

export const deleteAddress = (id: number) =>
  api<OkResponse>(Endpoints.address(id), { method: 'DELETE', auth: 'required' });

/* Favorites */
export const fetchFavorites = () => api<FavoritesResponse>(Endpoints.favorites, { auth: 'required' });

export const addFavorites = (menuItemIds: number[]) =>
  api<FavoritesResponse>(Endpoints.favorites, { method: 'POST', body: { menuItemIds }, auth: 'required' });

export const removeFavorites = (menuItemIds: number[]) =>
  api<FavoritesResponse>(Endpoints.favorites, {
    method: 'DELETE',
    body: { menuItemIds },
    auth: 'required',
  });

/* Orders */
export const placeOrder = (body: PlaceOrderBody) =>
  api<OrderResponse>(Endpoints.orders, { method: 'POST', body, auth: 'required', timeoutMs: 25_000 });

export const fetchOrders = (limit = 20, offset = 0) =>
  api<OrdersResponse>(Endpoints.orders, { query: { limit, offset }, auth: 'required' });

export const fetchOrder = (orderId: number) =>
  api<OrderResponse>(Endpoints.order(orderId), { auth: 'required' });

export const cancelOrder = (orderId: number, body: CancelOrderBody = {}) =>
  api<OrderResponse>(Endpoints.cancelOrder(orderId), { method: 'POST', body, auth: 'required' });

export const reviewOrder = (orderId: number, body: ReviewBody) =>
  api<ReviewResponse>(Endpoints.reviewOrder(orderId), { method: 'POST', body, auth: 'required' });
