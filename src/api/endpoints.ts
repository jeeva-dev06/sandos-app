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
  type AppConfigResponse,
  type ActivatePlanBody,
  type ActivatePlanResponse,
  type AddonResponse,
  type ArrivalSignal,
  type ArrivalSignalResponse,
  type CreateGroupCartBody,
  type CustomerPhotoUpload,
  type FlashDropsResponse,
  type GroupCartResponse,
  type GroupCheckoutBody,
  type GroupCheckoutResponse,
  type GroupItemAdded,
  type GroupItemBody,
  type MySubscriptionsResponse,
  type OrderLineInput,
  type OrderMessage,
  type OrderMessageResponse,
  type OrderMessagesResponse,
  type PlansResponse,
  type SavedCreation,
  type SavedCreationInput,
  type SavedCreationResponse,
  type SavedCreationsResponse,
  type SupportTicket,
  type SupportTicketBody,
  type SupportTicketResponse,
  type SupportTicketsResponse,
  type WalletSummary,
  CATALOG_API_VERSION,
  GROUP_EDIT_KEY_HEADER,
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

/* Config & App Boot */
export const fetchAppConfig = (platform: string, version: string, storeCode?: string) =>
  api<AppConfigResponse>(Endpoints.config, {
    query: { platform, version, ...(storeCode && { store_code: storeCode }) },
    auth: 'optional',
  });

/* Browse */
export const fetchStores = (lat?: number, lng?: number) =>
  api<StoresResponse>(Endpoints.stores, {
    query: (lat !== undefined && lng !== undefined) ? { lat, lng } : undefined
  });

export type CatalogFetchResult =
  | { notModified: true }
  | { notModified: false; data: CatalogResponse; etag: string | null };

export async function fetchCatalog(
  storeCode: string,
  etag?: string | null,
): Promise<CatalogFetchResult> {
  const res = await apiRaw<CatalogResponse>(Endpoints.catalog, {
    // v4.0 opt-in: v4 dish fields, daypart context, live flash drops and the caller's tier.
    // The body then varies by Authorization, so the call sends the token when there is one.
    query: { store_code: storeCode, apiVersion: CATALOG_API_VERSION },
    headers: etag ? { 'If-None-Match': etag } : undefined,
    auth: 'optional',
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

export const deleteAccount = async (confirmText: string): Promise<OkResponse> =>
  api<OkResponse>(Endpoints.me, { method: 'DELETE', body: { confirmText }, auth: 'required' });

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

/* ── v4.0 flagship (sandos-backend 11429a2) — every call is optional (null on a server without the route) ── */

export const fetchFlashDrops = (storeCode: string) =>
  optional(() => api<FlashDropsResponse>(Endpoints.flashDrops, { query: { store_code: storeCode }, timeoutMs: 8_000 }));

export const fetchSavedCreations = () =>
  optional(() => api<SavedCreationsResponse>(Endpoints.savedCreations, { auth: 'required' }));

export const saveCreation = (input: SavedCreationInput) =>
  optional(async (): Promise<SavedCreation> =>
    (await api<SavedCreationResponse>(Endpoints.savedCreations, { method: 'POST', body: input, auth: 'required' }))
      .creation,
  );

/** 204, empty body. */
export const deleteCreation = (id: number) =>
  optional(async () => {
    await api<null>(Endpoints.savedCreation(id), { method: 'DELETE', auth: 'required' });
    return true as const;
  });

/** A local image (`file://…`) from the picker, sent as the multipart field `file` (the only field). */
export interface LocalPhoto {
  uri: string;
  mimeType?: string | null;
  fileName?: string | null;
}

/** The server checks the bytes: JPEG, PNG or WEBP only. */
const PHOTO_TYPES = /^image\/(jpeg|png|webp)$/;

export function photoForm(photo: LocalPhoto): FormData {
  const form = new FormData();
  const type = photo.mimeType && PHOTO_TYPES.test(photo.mimeType) ? photo.mimeType : 'image/jpeg';
  const ext = type === 'image/jpeg' ? 'jpg' : (type.split('/')[1] as string);
  // React Native's FormData takes a { uri, name, type } file descriptor. The
  // name is fixed: the server stores the file under a random name anyway.
  form.append('file', { uri: photo.uri, name: `photo.${ext}`, type } as unknown as Blob);
  return form;
}

export const uploadCustomerPhoto = (photo: LocalPhoto) =>
  optional(() =>
    api<CustomerPhotoUpload>(Endpoints.customerPhoto, {
      method: 'POST',
      form: photoForm(photo),
      auth: 'required',
      timeoutMs: 30_000,
    }),
  );

export const fetchWallet = () => optional(() => api<WalletSummary>(Endpoints.wallet, { auth: 'required' }));

export const fetchPlans = () => optional(() => api<PlansResponse>(Endpoints.plans));

export const fetchMySubscriptions = () =>
  optional(() => api<MySubscriptionsResponse>(Endpoints.mySubscriptions, { auth: 'required' }));

/** 201; 409 when the wallet is short or a pass is already active. */
export const activateSubscription = (planCode: string, paymentMode: ActivatePlanBody['paymentMode'] = 'WALLET') =>
  api<ActivatePlanResponse>(Endpoints.activateSubscription, {
    method: 'POST',
    body: { planCode, paymentMode } satisfies ActivatePlanBody,
    auth: 'required',
  });

export const postOrderAddon = (orderId: number, items: OrderLineInput[]) =>
  api<AddonResponse>(Endpoints.orderAddon(orderId), { method: 'POST', body: { items }, auth: 'required' });

export const sendArrivalSignal = (orderId: number, signal: ArrivalSignal) =>
  api<ArrivalSignalResponse>(Endpoints.arrivalSignal(orderId), { method: 'POST', body: { signal }, auth: 'required' });

export const fetchOrderMessages = (orderId: number) =>
  optional(() => api<OrderMessagesResponse>(Endpoints.orderMessages(orderId), { auth: 'required' }));

export const sendOrderMessage = async (orderId: number, body: string): Promise<OrderMessage> =>
  (
    await api<OrderMessageResponse>(Endpoints.orderMessages(orderId), {
      method: 'POST',
      body: { body },
      auth: 'required',
    })
  ).message;

/** Every ticket of the signed-in customer (newest first), joined with its order. */
export const fetchMySupportTickets = () =>
  optional(() => api<SupportTicketsResponse>(Endpoints.mySupport, { auth: 'required' }));

export const openSupportTicket = async (orderId: number, body: SupportTicketBody): Promise<SupportTicket> =>
  (await api<SupportTicketResponse>(Endpoints.orderSupport(orderId), { method: 'POST', body, auth: 'required' }))
    .ticket;

export const createGroupCart = (body: CreateGroupCartBody) =>
  api<GroupCartResponse>(Endpoints.groupCarts, { method: 'POST', body, auth: 'required' });

export const fetchGroupCart = (code: string) =>
  optional(() => api<GroupCartResponse>(Endpoints.groupCart(code), { auth: 'optional' }));

/** Anyone holding the code (signed in or not). Keep the returned editKey to remove the line later. */
export const addGroupItem = (code: string, body: GroupItemBody) =>
  api<GroupItemAdded>(Endpoints.groupItems(code), { method: 'POST', body, auth: 'optional' });

/** Host, the signed-in customer who added it, or the holder of its edit key. */
export const removeGroupItem = (code: string, itemId: number, editKey?: string | null) =>
  api<GroupCartResponse>(Endpoints.groupItem(code, itemId), {
    method: 'DELETE',
    auth: 'optional',
    headers: editKey ? { [GROUP_EDIT_KEY_HEADER]: editKey } : undefined,
  });

/** Host only; idempotent per clientOrderId. */
export const checkoutGroupCart = (code: string, body: GroupCheckoutBody) =>
  api<GroupCheckoutResponse>(Endpoints.groupCheckout(code), { method: 'POST', body, auth: 'required', timeoutMs: 20_000 });
