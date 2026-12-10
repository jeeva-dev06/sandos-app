import { api, apiRaw, ApiError } from './client';
import {
  Endpoints,
  type Address,
  type AddressInput,
  type AddressPatch,
  type AddressResponse,
  type AddressesResponse,
  type ApplyReferralResponse,
  type CancelOrderBody,
  type CatalogResponse,
  type CustomerProfile,
  type FavoritesResponse,
  type NotificationsResponse,
  type ReadAllResponse,
  type RewardsSummary,
  type ServiceabilityRequest,
  type ServiceabilityResult,
  type UpsellRequest,
  type UpsellsResponse,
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
  type ActivatePlanResponse,
  type AddonResponse,
  type ArrivalSignal,
  type ArrivalSignalResponse,
  type ChatMessage,
  type ChatResponse,
  type CreateGroupCartBody,
  type CustomerPhotoPurpose,
  type CustomerPhotoUpload,
  type DishPhotosResponse,
  type GroupCartResponse,
  type GroupCheckoutBody,
  type GroupCheckoutResponse,
  type GroupMembership,
  type OrderLineInput,
  type PlansResponse,
  type SavedCreation,
  type SavedCreationInput,
  type SavedCreationsResponse,
  type SupportTicket,
  type SupportTicketBody,
  type SupportTicketsResponse,
  type WalletSummary,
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

/* ────────────────────────────────────────────────────────────────────────────
 * v3.1 engagement routes. A v3.0 server answers 404/405/501 for these: the
 * wrappers below turn that into `null` ("feature not on this server") so the
 * UI hides the feature instead of showing an error.
 * ──────────────────────────────────────────────────────────────────────────── */

export function isFeatureMissing(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 404 || error.status === 405 || error.status === 501);
}

async function optional<T>(call: () => Promise<T>): Promise<T | null> {
  try {
    return await call();
  } catch (error) {
    if (isFeatureMissing(error)) return null;
    throw error;
  }
}

export const checkServiceability = (body: ServiceabilityRequest) =>
  optional(() =>
    api<ServiceabilityResult>(Endpoints.serviceability, { method: 'POST', body, auth: 'optional', timeoutMs: 8_000 }),
  );

export const fetchUpsells = (body: UpsellRequest) =>
  optional(() => api<UpsellsResponse>(Endpoints.upsells, { method: 'POST', body, auth: 'optional', timeoutMs: 8_000 }));

/** `limit` 1–100 (server default 30); the inbox has no offset paging. */
export const fetchNotifications = (limit = 50) =>
  optional(() =>
    api<NotificationsResponse>(Endpoints.notifications, {
      query: { limit: Math.min(100, Math.max(1, Math.round(limit))) },
      auth: 'required',
    }),
  );

export const markNotificationRead = (id: number) =>
  api<OkResponse>(Endpoints.readNotification(id), { method: 'POST', body: {}, auth: 'required' });

export const markAllNotificationsRead = () =>
  api<ReadAllResponse>(Endpoints.notificationsReadAll, { method: 'POST', body: {}, auth: 'required' });

/** Balance, referral code and the newest 50 ledger rows. */
export const fetchRewards = () => optional(() => api<RewardsSummary>(Endpoints.rewards, { auth: 'required' }));

export const applyReferralCode = (code: string) =>
  api<ApplyReferralResponse>(Endpoints.applyReferral, { method: 'POST', body: { code }, auth: 'required' });

/* ── v4.0 flagship — every call is optional (null on a server without the route) ── */

export const fetchSavedCreations = () =>
  optional(() => api<SavedCreationsResponse>(Endpoints.savedCreations, { auth: 'required' }));

export const saveCreation = (input: SavedCreationInput) =>
  optional(async () => (await api<{ creation: SavedCreation }>(Endpoints.savedCreations, { method: 'POST', body: input, auth: 'required' })).creation);

export const deleteCreation = (id: number) =>
  optional(() => api<OkResponse>(Endpoints.savedCreation(id), { method: 'DELETE', auth: 'required' }));

export const fetchDishPhotos = (menuItemId: number) =>
  optional(() => api<DishPhotosResponse>(Endpoints.dishPhotos(menuItemId), { auth: 'optional', timeoutMs: 8_000 }));

/** A local image (`file://…`) from the picker, sent as multipart `file` + `purpose`. */
export interface LocalPhoto {
  uri: string;
  mimeType?: string | null;
  fileName?: string | null;
}

export function photoForm(photo: LocalPhoto, purpose: CustomerPhotoPurpose): FormData {
  const form = new FormData();
  const type = photo.mimeType && /^image\/(jpeg|png|webp|heic)$/.test(photo.mimeType) ? photo.mimeType : 'image/jpeg';
  const ext = type.split('/')[1] === 'jpeg' ? 'jpg' : (type.split('/')[1] as string);
  // React Native's FormData takes a { uri, name, type } file descriptor.
  form.append('file', { uri: photo.uri, name: `${purpose.toLowerCase()}.${ext}`, type } as unknown as Blob);
  form.append('purpose', purpose);
  return form;
}

export const uploadCustomerPhoto = (photo: LocalPhoto, purpose: CustomerPhotoPurpose) =>
  optional(() =>
    api<CustomerPhotoUpload>(Endpoints.customerPhoto, {
      method: 'POST',
      form: photoForm(photo, purpose),
      auth: 'required',
      timeoutMs: 30_000,
    }),
  );

export const fetchWallet = () => optional(() => api<WalletSummary>(Endpoints.wallet, { auth: 'required' }));

export const fetchPlans = () => optional(() => api<PlansResponse>(Endpoints.plans, { auth: 'optional' }));

export const activatePlan = (code: string) =>
  api<ActivatePlanResponse>(Endpoints.activatePlan(code), { method: 'POST', body: {}, auth: 'required' });

export const postOrderAddon = (orderId: number, items: OrderLineInput[]) =>
  api<AddonResponse>(Endpoints.orderAddon(orderId), { method: 'POST', body: { items }, auth: 'required' });

export const sendArrivalSignal = (orderId: number, signal: ArrivalSignal) =>
  api<ArrivalSignalResponse>(Endpoints.arrivalSignal(orderId), { method: 'POST', body: { signal }, auth: 'required' });

export const fetchChat = (orderId: number) =>
  optional(() => api<ChatResponse>(Endpoints.orderChat(orderId), { auth: 'required' }));

export const sendChat = async (orderId: number, text: string): Promise<ChatMessage> =>
  (await api<{ message: ChatMessage }>(Endpoints.orderChat(orderId), { method: 'POST', body: { text }, auth: 'required' })).message;

export const fetchSupportTickets = (orderId: number) =>
  optional(() => api<SupportTicketsResponse>(Endpoints.orderSupport(orderId), { auth: 'required' }));

export const openSupportTicket = async (orderId: number, body: SupportTicketBody): Promise<SupportTicket> =>
  (await api<{ ticket: SupportTicket }>(Endpoints.orderSupport(orderId), { method: 'POST', body, auth: 'required' })).ticket;

export const createGroupCart = (body: CreateGroupCartBody) =>
  api<GroupMembership>(Endpoints.groupCarts, { method: 'POST', body, auth: 'required' });

export const fetchGroupCart = (code: string) =>
  optional(() => api<GroupCartResponse>(Endpoints.groupCart(code), { auth: 'optional' }));

export const joinGroupCart = (code: string, name: string) =>
  api<GroupMembership>(Endpoints.joinGroupCart(code), { method: 'POST', body: { name }, auth: 'optional' });

export const putGroupItems = (code: string, memberId: number, memberSecret: string, items: OrderLineInput[]) =>
  api<GroupCartResponse>(Endpoints.groupItems(code, memberId), {
    method: 'PUT',
    body: { memberSecret, items },
    auth: 'optional',
  });

export const checkoutGroupCart = (code: string, body: GroupCheckoutBody) =>
  api<GroupCheckoutResponse>(Endpoints.groupCheckout(code), { method: 'POST', body, auth: 'required', timeoutMs: 20_000 });
