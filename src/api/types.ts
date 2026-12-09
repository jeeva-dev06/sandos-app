/**
 * Sandos backend v3.0 — authoritative client contract.
 *
 * Every request/response shape exchanged with `sandos-backend` lives here, in the
 * exact camelCase JSON form the server emits. Screens and hooks import from this
 * module only; nothing else in the app is allowed to invent wire shapes.
 *
 * Summary for humans: docs/API_CONTRACT.md
 */

/* ────────────────────────────────────────────────────────────────────────────
 * Endpoint paths
 * ──────────────────────────────────────────────────────────────────────────── */

export const API_PREFIX = '/api/v1/app' as const;

export const Endpoints = {
  requestOtp: `${API_PREFIX}/auth/request-otp`,
  verifyOtp: `${API_PREFIX}/auth/verify-otp`,
  refresh: `${API_PREFIX}/auth/refresh`,
  logout: `${API_PREFIX}/auth/logout`,
  stores: `${API_PREFIX}/stores`,
  catalog: `${API_PREFIX}/catalog`,
  quote: `${API_PREFIX}/quote`,
  me: `${API_PREFIX}/me`,
  addresses: `${API_PREFIX}/addresses`,
  address: (id: number) => `${API_PREFIX}/addresses/${id}`,
  favorites: `${API_PREFIX}/favorites`,
  orders: `${API_PREFIX}/orders`,
  order: (orderId: number) => `${API_PREFIX}/orders/${orderId}`,
  cancelOrder: (orderId: number) => `${API_PREFIX}/orders/${orderId}/cancel`,
  reviewOrder: (orderId: number) => `${API_PREFIX}/orders/${orderId}/review`,
} as const;

export const WS_PATH = '/ws/app' as const;

/** Indian 10-digit mobile number (no country code). */
export const PHONE_REGEX = /^[6-9]\d{9}$/;
/** Server-enforced maximum quantity for a single menu item in one order. */
export const MAX_ITEM_QTY = 50;
/** WebSocket keep-alive interval. */
export const WS_PING_INTERVAL_MS = 20_000;

/* ────────────────────────────────────────────────────────────────────────────
 * Shared enums
 * ──────────────────────────────────────────────────────────────────────────── */

export type FulfillmentType = 'DELIVERY' | 'SELF_PICKUP';
export type PaymentMethod = 'COD' | 'PAY_AT_PICKUP' | 'ONLINE_UPI' | 'ONLINE_CARD';
export type PaymentStatus = 'UNPAID' | 'PAID' | 'REFUNDED';
export type OrderStatus =
  | 'NEW'
  | 'PREPARING'
  | 'READY'
  | 'OUT_FOR_DELIVERY'
  | 'COMPLETED'
  | 'CANCELLED';
export type SpiceLevel = 'MILD' | 'MEDIUM' | 'SPICY';
export type OfferChannel = 'ALL' | 'APP';
export type DiscountType = 'PERCENT' | 'FLAT';
export type AddressLabel = 'Home' | 'Work' | 'Other';

/* ────────────────────────────────────────────────────────────────────────────
 * 1. Consumer OTP auth — /api/v1/app/auth/*
 * ──────────────────────────────────────────────────────────────────────────── */

export interface RequestOtpBody {
  phone: string;
}

export interface RequestOtpResponse {
  message: string;
  expiresInSeconds: number;
  /** Only present on non-production backends. Never logged. */
  devOtp?: string;
}

export interface VerifyOtpBody {
  phone: string;
  otp: string;
}

export interface CustomerProfile {
  phone: string;
  name?: string | null;
  email?: string | null;
  loyaltyPoints: number;
  totalOrders: number;
}

export interface VerifyOtpResponse {
  accessToken: string;
  refreshToken: string;
  customer: CustomerProfile;
}

export interface RefreshBody {
  refreshToken: string;
}

export interface RefreshResponse {
  accessToken: string;
  refreshToken: string;
}

export interface LogoutBody {
  refreshToken?: string;
}

export interface OkResponse {
  ok: boolean;
}

/* ────────────────────────────────────────────────────────────────────────────
 * 2. Public browse & server-authoritative quote
 * ──────────────────────────────────────────────────────────────────────────── */

export interface StoreBranch {
  id: number;
  code: string;
  name: string;
  address: string;
  deliveryEnabled: boolean;
  pickupEnabled: boolean;
  deliveryFee: number;
  freeDeliveryAbove: number;
  packagingFee: number;
  minDeliveryOrder: number;
  estimatedDeliveryMins: number;
  isAcceptingOnlineOrders: boolean;
}

export interface StoresResponse {
  stores: StoreBranch[];
}

export interface Category {
  id: number;
  name: string;
  displayOrder: number;
  availableFromHour?: number | null;
  availableToHour?: number | null;
}

export interface ModifierOption {
  id: number;
  name: string;
  priceDelta: number;
  isAvailable: boolean;
}

export interface ModifierGroup {
  id: number;
  name: string;
  isRequired: boolean;
  minSelect: number;
  maxSelect: number;
  options: ModifierOption[];
}

export interface MenuItem {
  id: number;
  categoryId: number;
  name: string;
  description: string;
  price: number;
  discountPercent: number;
  isVeg: boolean;
  isAvailable: boolean;
  isBestseller: boolean;
  spiceLevel?: SpiceLevel | null;
  prepTimeMins: number;
  stockCount?: number | null;
  imageUrl?: string | null;
  ratingAvg?: number | null;
  ratingCount: number;
  availableFromHour?: number | null;
  availableToHour?: number | null;
  modifierGroups: ModifierGroup[];
}

export interface Offer {
  id: number;
  code: string;
  title: string;
  description: string;
  channel: OfferChannel;
  discountType: DiscountType;
  discountValue: number;
  minOrderAmount: number;
  maxDiscount?: number | null;
  applicableCategoryId?: number | null;
  /** "HH:MM" IST */
  happyHourStart?: string | null;
  /** "HH:MM" IST */
  happyHourEnd?: string | null;
  isActive: boolean;
}

export interface CatalogResponse {
  store: StoreBranch;
  categories: Category[];
  items: MenuItem[];
  offers: Offer[];
  catalogVersion: number;
  /** "YYYY-MM-DD" */
  serverDateIst: string;
  /** "HH:MM:SS" */
  serverTimeIst: string;
}

export interface SelectedModifier {
  groupId: number;
  optionId: number;
}

export interface ComboComponentInput {
  menuItemId: number;
  quantity?: number;
  modifiers?: SelectedModifier[];
}

export interface OrderLineInput {
  menuItemId?: number;
  quantity: number;
  modifiers?: SelectedModifier[];
  isCombo?: boolean;
  comboItems?: ComboComponentInput[];
  /** Free-text KOT label printed on the kitchen ticket (e.g. "For Mom"). */
  itemTag?: string | null;
}

export interface QuoteRequest {
  storeCode: string;
  fulfillmentType: FulfillmentType;
  items: OrderLineInput[];
  offerCode?: string | null;
  redeemPoints?: number;
}

export interface OfferEligibility {
  code: string;
  eligible: boolean;
  reason?: string | null;
  estimatedDiscount: number;
}

export interface QuoteResponse {
  subtotal: number;
  comboDiscount: number;
  offerDiscount: number;
  loyaltyDiscount: number;
  deliveryFee: number;
  packagingFee: number;
  taxableAmount: number;
  cgst: number;
  sgst: number;
  grandTotal: number;
  freeDeliveryGap: number;
  directSavingsVsAggregator: number;
  appliedOfferCode?: string | null;
  offerEligibility: OfferEligibility[];
}

/* ────────────────────────────────────────────────────────────────────────────
 * 3. Authenticated customer routes (Bearer accessToken)
 * ──────────────────────────────────────────────────────────────────────────── */

export interface UpdateMeBody {
  name?: string;
  email?: string;
  pushToken?: string;
}

export interface MeResponse {
  customer: CustomerProfile;
}

export interface Address {
  id: number;
  label: AddressLabel;
  recipientName: string;
  recipientPhone: string;
  addressLine1: string;
  addressLine2?: string | null;
  landmark?: string | null;
  city: string;
  pincode: string;
  lat?: number | null;
  lng?: number | null;
  isDefault: boolean;
}

export type AddressInput = Omit<Address, 'id'>;
export type AddressPatch = Partial<AddressInput>;

export interface AddressesResponse {
  addresses: Address[];
}

export interface AddressResponse {
  address: Address;
}

export interface FavoritesResponse {
  menuItemIds: number[];
}

export interface FavoritesMutationBody {
  menuItemIds: number[];
}

export interface PlaceOrderBody {
  clientOrderId: string;
  storeCode: string;
  fulfillmentType: FulfillmentType;
  paymentMethod: PaymentMethod;
  items: OrderLineInput[];
  offerCode?: string | null;
  redeemPoints?: number;
  addressId?: number | null;
  /** ISO-8601 with +05:30 offset, or null for ASAP. */
  scheduledFor?: string | null;
  deliveryInstructions?: string | null;
}

export interface OrderLineModifierSummary {
  groupName: string;
  optionName: string;
  priceDelta: number;
}

export interface OrderComboComponentSummary {
  menuItemId: number;
  name: string;
  quantity: number;
}

export interface OrderLineSummary {
  menuItemId?: number | null;
  name: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
  isVeg?: boolean | null;
  modifiers: OrderLineModifierSummary[];
  isCombo: boolean;
  comboItems?: OrderComboComponentSummary[];
  itemTag?: string | null;
}

export interface DeliveryAddressSnapshot {
  label: AddressLabel;
  recipientName: string;
  recipientPhone: string;
  addressLine1: string;
  addressLine2?: string | null;
  landmark?: string | null;
  city: string;
  pincode: string;
}

export interface CustomerOrder {
  id: number;
  clientOrderId: string;
  tokenNumber: string;
  invoiceNumber: string;
  orderChannel: 'APP';
  fulfillmentType: FulfillmentType;
  status: OrderStatus;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  subtotal: number;
  comboDiscount: number;
  offerDiscount: number;
  loyaltyDiscount: number;
  deliveryFee: number;
  packagingFee: number;
  cgst: number;
  sgst: number;
  grandTotal: number;
  items: OrderLineSummary[];
  deliveryAddress?: DeliveryAddressSnapshot | null;
  deliveryInstructions?: string | null;
  scheduledFor?: string | null;
  hasReview: boolean;
  createdAtIst: string;
  updatedAtIst: string;
}

export interface OrderResponse {
  order: CustomerOrder;
}

export interface UsualItem {
  menuItemId: number;
  name: string;
  timesOrdered: number;
  lastOrderedAtIst?: string | null;
}

export interface OrdersResponse {
  orders: CustomerOrder[];
  yourUsual: UsualItem[];
}

export interface CancelOrderBody {
  reason?: string;
}

export interface ReviewBody {
  foodRating: number;
  deliveryRating?: number | null;
  tags?: string[];
  comment?: string | null;
}

export interface OrderReview {
  id: number;
  orderId: number;
  foodRating: number;
  deliveryRating?: number | null;
  tags: string[];
  comment?: string | null;
  createdAtIst: string;
}

export interface ReviewResponse {
  review: OrderReview;
}

/** FastAPI error body. */
export interface ApiErrorBody {
  detail?: string | { msg: string; loc?: (string | number)[] }[];
}

/* ────────────────────────────────────────────────────────────────────────────
 * 4. Live tracking WebSocket — /ws/app
 * ──────────────────────────────────────────────────────────────────────────── */

export type WsClientFrame = { type: 'AUTH'; token: string } | { type: 'PING' };

export interface WsStatusUpdated {
  event: 'STATUS_UPDATED';
  orderId: number;
  status: OrderStatus;
  updatedAtIst?: string;
  order?: CustomerOrder;
}

export interface WsOrderPaid {
  event: 'ORDER_PAID';
  orderId: number;
  paymentStatus: PaymentStatus;
  order?: CustomerOrder;
}

export interface WsOrderCancelled {
  event: 'ORDER_CANCELLED';
  orderId: number;
  reason?: string | null;
  order?: CustomerOrder;
}

export interface WsNewOrder {
  event: 'NEW_ORDER';
  orderId: number;
  order?: CustomerOrder;
}

export interface WsCatalogUpdated {
  event: 'CATALOG_UPDATED';
  storeCode: string;
  catalogVersion?: number;
}

export type WsServerEvent =
  | WsStatusUpdated
  | WsOrderPaid
  | WsOrderCancelled
  | WsNewOrder
  | WsCatalogUpdated;

export const WS_EVENTS: readonly WsServerEvent['event'][] = [
  'STATUS_UPDATED',
  'ORDER_PAID',
  'ORDER_CANCELLED',
  'NEW_ORDER',
  'CATALOG_UPDATED',
] as const;

export function isWsServerEvent(value: unknown): value is WsServerEvent {
  if (typeof value !== 'object' || value === null) return false;
  const event = (value as { event?: unknown }).event;
  return typeof event === 'string' && (WS_EVENTS as readonly string[]).includes(event);
}
