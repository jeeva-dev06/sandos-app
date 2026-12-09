/**
 * Sandos backend v3.0 (verified) + v3.1 (engagement) — authoritative client contract.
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
  /* v3.1 */
  serviceability: `${API_PREFIX}/serviceability`,
  upsells: `${API_PREFIX}/upsells`,
  notifications: `${API_PREFIX}/notifications`,
  notificationsReadAll: `${API_PREFIX}/notifications/read-all`,
  rewards: `${API_PREFIX}/rewards`,
  applyReferral: `${API_PREFIX}/referrals/apply`,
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
/** v3.1 — live KDS load of a branch. */
export type KitchenLoad = 'LOW' | 'MODERATE' | 'BUSY';
export const KITCHEN_LOADS: readonly KitchenLoad[] = ['LOW', 'MODERATE', 'BUSY'] as const;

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
  /* v3.1 live kitchen pulse — absent on v3.0 servers; the app falls back to estimatedDeliveryMins. */
  liveKitchenLoad?: KitchenLoad | null;
  /** Orders currently NEW or PREPARING on this branch's KDS. */
  activeKitchenOrders?: number | null;
  livePickupEtaMins?: number | null;
  liveDeliveryEtaMins?: number | null;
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
  /** "" when the merchant wrote none. */
  description: string;
  price: number;
  discountPercent: number;
  isVeg: boolean;
  isAvailable: boolean;
  isBestseller: boolean;
  spiceLevel?: SpiceLevel | null;
  prepTimeMins: number;
  stockCount?: number | null;
  /**
   * "" when unset; usually server-relative ("/uploads/dishes/x.jpg") —
   * always render through `resolveMediaUrl` (src/lib/media.ts).
   */
  imageUrl?: string | null;
  /** 0 when the dish has no reviews yet (see ratingCount). */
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
  /** Happy-hour start, IST hour of day 0–23 (null = all day). */
  happyHourStart?: number | null;
  /** Happy-hour end, IST hour of day 0–23. */
  happyHourEnd?: number | null;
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
  /** Full ISO-8601 with offset, e.g. "2026-12-09T19:05:12+05:30". */
  serverTimeIst: string;
}

/**
 * Client-side modifier choice (group + option). On the wire only the option
 * ids travel (`OrderLineInput.optionIds`); the group id keeps radio groups
 * exclusive inside the app.
 */
export interface SelectedModifier {
  groupId: number;
  optionId: number;
}

/** One dish inside a combo line. Combo dishes carry no add-ons (server rule). */
export interface ComboComponentInput {
  menuItemId: number;
  quantity?: number;
  /** Flavour option name, only for dishes with a FLAVOR group. */
  flavor?: string;
}

/**
 * `AppLineIn` — one cart line for /quote and /orders.
 *
 * Note: the server's `modifiers` key is the kiosk's name-based object
 * (spiceLevel, addOns…). The app never sends it; it names options by id in
 * `optionIds`, which the server maps onto the same fields.
 */
export interface OrderLineInput {
  menuItemId?: number;
  quantity: number;
  /** Modifier option ids exactly as listed in the catalog (max 20). */
  optionIds?: number[];
  isCombo?: boolean;
  comboItems?: ComboComponentInput[];
  /** Free-text KOT label printed on the kitchen ticket (e.g. "For Mom"). Max 60; "" for none. */
  tag?: string;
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
  /** Expo push token; "" clears it (e.g. on logout). */
  pushToken?: string;
}

/**
 * GET/PATCH /me answer with the bare CustomerProfile. The wrapped form is kept
 * only so an older build of the server never breaks the app.
 */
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

/** The kiosk-shaped modifier record the server stores per line. */
export interface OrderLineModifiers {
  selectedFlavor: string;
  flavorExtraPrice: number;
  spiceLevel: string;
  iceLevel: string;
  sweetness: string;
  mealUpgrade: boolean;
  /** Add-on option names. */
  addOns: string[];
  addOnDetails: { name: string; nameTa?: string | null; price: number }[];
  kitchenNote: string;
}

/** One dish inside a placed combo line. */
export interface OrderComboComponentSummary {
  /** Kiosk SKU (e.g. "m3") — NOT the numeric id; use `id` to look dishes up. */
  menuItemId: string;
  id: number;
  name: string;
  nameTa?: string | null;
  quantity: number;
  unitPrice: number;
  flavor: string;
  flavorExtraPrice: number;
  categoryId: number;
}

export interface OrderLineSummary {
  id: string;
  menuItemId?: number | null;
  name: string;
  nameTa?: string | null;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
  isCombo: boolean;
  comboItems: OrderComboComponentSummary[];
  comboSavings: number;
  modifiers: OrderLineModifiers;
  /** "" when the line has no KOT tag. */
  itemTag: string;
}

export interface DeliveryAddressSnapshot {
  id?: number;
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
}

export interface CustomerOrder {
  id: number;
  clientOrderId: string | null;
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
  /* v3.1 delivery handoff — set once the kitchen dispatches a DELIVERY order. */
  deliveryPartnerName?: string | null;
  /** 10-digit mobile; present only while OUT_FOR_DELIVERY. */
  deliveryPartnerPhone?: string | null;
  /** 4-digit handoff PIN the customer reads out to the rider. */
  deliveryPin?: string | null;
  /** v3.1 — the customer's own review, with any reply from the branch. */
  review?: OrderReview | null;
}

export interface OrderResponse {
  order: CustomerOrder;
}

export interface UsualItem {
  menuItemId: number;
  name: string;
  price: number;
  imageUrl?: string | null;
  isAvailable: boolean;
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
  /** v3.1 — the branch's public reply, if any. */
  merchantReply?: string | null;
  merchantReplyAtIst?: string | null;
}

export interface ReviewResponse {
  review: OrderReview;
}

/** FastAPI error body. */
export interface ApiErrorBody {
  detail?: string | { msg: string; loc?: (string | number)[] }[];
}

/* ────────────────────────────────────────────────────────────────────────────
 * 4. v3.1 engagement — serviceability, upsells, inbox, rewards & referrals
 *
 * Shapes follow the v3.0 conventions (camelCase out, snake_case also accepted
 * in, `…AtIst` ISO timestamps). Every v3.1 route is optional for the app: on a
 * v3.0 server (404) the matching UI degrades silently instead of erroring.
 * ──────────────────────────────────────────────────────────────────────────── */

export interface ServiceabilityRequest {
  storeCode: string;
  pincode: string;
  lat?: number | null;
  lng?: number | null;
}

export interface ServiceabilityResult {
  serviceable: boolean;
  storeCode: string;
  pincode: string;
  /** Human reason when not serviceable, e.g. "Outside our 6 km delivery radius". */
  reason?: string | null;
  distanceKm?: number | null;
  estimatedDeliveryMins?: number | null;
  /** Whether Self-Pickup from this branch is open right now (the 1-tap fallback). */
  pickupAvailable: boolean;
}

export type UpsellHighlight = 'UNLOCKS_FREE_DELIVERY' | 'PAIRS_WELL' | 'BESTSELLER' | 'APP_EXCLUSIVE';

export interface UpsellRequest {
  storeCode: string;
  fulfillmentType: FulfillmentType;
  items: OrderLineInput[];
}

export interface UpsellItem {
  menuItemId: number;
  name: string;
  /** Effective unit price after any dish discount. */
  price: number;
  imageUrl?: string | null;
  isVeg: boolean;
  highlight: UpsellHighlight;
  /** Ready-to-show pill text, e.g. "Unlocks Free Delivery". */
  highlightLabel?: string | null;
}

export interface UpsellsResponse {
  items: UpsellItem[];
}

export type NotificationKind = 'ORDER_STATUS' | 'OFFER' | 'REWARDS' | 'SYSTEM';

export interface CustomerNotification {
  id: number;
  kind: NotificationKind;
  title: string;
  body: string;
  /** Set for ORDER_STATUS — opens /tracker/[orderId]. */
  orderId?: number | null;
  isRead: boolean;
  createdAtIst: string;
}

export interface NotificationsResponse {
  notifications: CustomerNotification[];
  unreadCount: number;
}

export interface ReadAllResponse {
  ok: boolean;
  unreadCount: number;
}

/** Payload of a remote push (Expo push `data`). */
export interface PushData {
  kind?: NotificationKind;
  orderId?: number | string;
  status?: OrderStatus;
}

export type LoyaltyTransactionKind = 'EARN' | 'REDEEM' | 'CANCEL_REVERSAL' | 'REFERRAL_BONUS' | 'ADMIN_ADJUST';

export interface LoyaltyTransaction {
  id: number;
  kind: LoyaltyTransactionKind;
  /** Signed: +50 earned, -20 redeemed. */
  points: number;
  balanceAfter: number;
  note: string;
  orderId?: number | null;
  createdAtIst: string;
}

export interface RewardsSummary {
  pointsBalance: number;
  /** Rupee value of one point (1 → "₹1 = 1 pt"). */
  pointValueInr: number;
  /** "SANDOS-XXXXXX" */
  referralCode: string;
  referralCount: number;
  /** Points each side earns on the friend's first delivered order. */
  referralBonusPoints: number;
  /** True only for a new customer who has not applied a code yet. */
  canApplyReferral: boolean;
  appliedReferralCode?: string | null;
  transactions: LoyaltyTransaction[];
}

export interface ApplyReferralBody {
  code: string;
}

export interface ApplyReferralResponse {
  ok: boolean;
  message: string;
  rewards?: RewardsSummary;
}

export const REFERRAL_CODE_REGEX = /^SANDOS-[A-Z0-9]{6}$/;

/* ────────────────────────────────────────────────────────────────────────────
 * 5. Live tracking WebSocket — /ws/app
 *
 * Auth: `Authorization: Bearer` upgrade header, or first frame {type:"AUTH"}
 * within the server's auth timeout. A token in the query string is refused.
 * Server frames carry both `type` and `event` (same value). Closed 1008 on
 * logout or access-token expiry → refresh, then reconnect.
 * ──────────────────────────────────────────────────────────────────────────── */

export type WsClientFrame = { type: 'AUTH'; token: string } | { type: 'PING' };

interface WsOrderFrame {
  type?: string;
  orderId: number;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  order?: CustomerOrder;
}

export interface WsStatusUpdated extends WsOrderFrame {
  event: 'STATUS_UPDATED';
  updatedAtIst?: string;
}

export interface WsOrderPaid extends WsOrderFrame {
  event: 'ORDER_PAID';
}

export interface WsOrderCancelled extends WsOrderFrame {
  event: 'ORDER_CANCELLED';
  reason?: string | null;
}

export interface WsNewOrder extends WsOrderFrame {
  event: 'NEW_ORDER';
}

export interface WsCatalogUpdated {
  type?: string;
  event: 'CATALOG_UPDATED';
  catalogVersion?: number;
}

export interface WsOffersUpdated {
  type?: string;
  event: 'OFFERS_UPDATED';
  catalogVersion?: number;
}

export interface WsReady {
  type?: string;
  event: 'READY';
  storeCode: string;
  serverDateIst: string;
  serverTimeIst: string;
}

export type WsServerEvent =
  | WsStatusUpdated
  | WsOrderPaid
  | WsOrderCancelled
  | WsNewOrder
  | WsCatalogUpdated
  | WsOffersUpdated
  | WsReady;

export const WS_EVENTS: readonly WsServerEvent['event'][] = [
  'STATUS_UPDATED',
  'ORDER_PAID',
  'ORDER_CANCELLED',
  'NEW_ORDER',
  'CATALOG_UPDATED',
  'OFFERS_UPDATED',
  'READY',
] as const;

export function isWsServerEvent(value: unknown): value is WsServerEvent {
  if (typeof value !== 'object' || value === null) return false;
  const event = (value as { event?: unknown }).event;
  return typeof event === 'string' && (WS_EVENTS as readonly string[]).includes(event);
}
