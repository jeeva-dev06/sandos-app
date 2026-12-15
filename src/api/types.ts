/**
 * Sandos backend v3.0 + v3.1 (engagement) + v4.0 (flagship) — authoritative client contract.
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
  config: `${API_PREFIX}/config`,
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
  readNotification: (id: number) => `${API_PREFIX}/notifications/${id}/read`,
  /* v4.0 — verified against sandos-backend 11429a2 (routers/customer_app.py, routers/group_carts.py) */
  flashDrops: `${API_PREFIX}/flash-drops`,
  savedCreations: `${API_PREFIX}/saved-creations`,
  savedCreation: (id: number) => `${API_PREFIX}/saved-creations/${id}`,
  customerPhoto: `${API_PREFIX}/uploads/customer-photo`,
  wallet: `${API_PREFIX}/wallet`,
  plans: `${API_PREFIX}/plans`,
  activateSubscription: `${API_PREFIX}/subscriptions/activate`,
  mySubscriptions: `${API_PREFIX}/subscriptions/me`,
  invoicePdf: (orderId: number) => `${API_PREFIX}/orders/${orderId}/invoice.pdf`,
  orderAddon: (orderId: number) => `${API_PREFIX}/orders/${orderId}/addon`,
  arrivalSignal: (orderId: number) => `${API_PREFIX}/orders/${orderId}/arrival-signal`,
  orderMessages: (orderId: number) => `${API_PREFIX}/orders/${orderId}/messages`,
  orderSupport: (orderId: number) => `${API_PREFIX}/orders/${orderId}/support`,
  mySupport: `${API_PREFIX}/support`,
  groupCarts: `${API_PREFIX}/group-carts`,
  groupCart: (code: string) => `${API_PREFIX}/group-carts/${encodeURIComponent(code)}`,
  groupItems: (code: string) => `${API_PREFIX}/group-carts/${encodeURIComponent(code)}/items`,
  groupItem: (code: string, itemId: number) =>
    `${API_PREFIX}/group-carts/${encodeURIComponent(code)}/items/${itemId}`,
  groupCheckout: (code: string) => `${API_PREFIX}/group-carts/${encodeURIComponent(code)}/checkout`,
  /** Public, unauthenticated JSON behind the share-tracking page. */
  publicTrack: (token: string) => `/api/v1/public/track/${encodeURIComponent(token)}`,
} as const;

/** Public browser tracking page for a share token (served by the backend, outside /api). */
export const trackPagePath = (shareTrackToken: string) => `/track/${encodeURIComponent(shareTrackToken)}`;

export const WS_PATH = '/ws/app' as const;
/** v4.0 — shared group-cart socket. Unauthenticated (the code is the capability); no token ever travels. */
export const groupWsPath = (code: string) => `/ws/group/${encodeURIComponent(code)}`;

/**
 * v4.0 opt-in flags. Older servers ignore unknown query params / body keys
 * (`_In` models drop extras), so the app always sends them.
 */
export const CATALOG_API_VERSION = 4 as const;
export const QUOTE_API_VERSION = 4 as const;
export const PUSH_PAYLOAD_VERSION = 2 as const;

/** Indian 10-digit mobile number (no country code). */
export const PHONE_REGEX = /^[6-9]\d{9}$/;
/** Server-enforced maximum quantity for a single menu item in one order. */
export const MAX_ITEM_QTY = 50;
/** WebSocket keep-alive interval. */
export const WS_PING_INTERVAL_MS = 20_000;

/* ────────────────────────────────────────────────────────────────────────────
 * Shared enums
 * ──────────────────────────────────────────────────────────────────────────── */

/** DINE_IN is v4.0 (table QR); v3.x servers accept DELIVERY | SELF_PICKUP only. */
export type FulfillmentType = 'DELIVERY' | 'SELF_PICKUP' | 'DINE_IN';
/** `AppPaymentMethod` — what the app may send. */
export type PaymentMethod = 'COD' | 'PAY_AT_PICKUP' | 'ONLINE_UPI' | 'ONLINE_CARD';
/**
 * What an order reports. v4.0: the server sets WALLET itself when
 * `useWalletBalance` covered the whole bill — the app never sends it.
 */
export type OrderPaymentMethod = PaymentMethod | 'WALLET';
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
  /*
   * v4.0 `me_to_dict` (GET / PATCH /me only — verify-otp still returns the
   * five v3.0 keys above). All optional so a v3.x server never breaks the app.
   */
  dietaryPrefs?: DietaryTag[];
  defaultSpiceLevel?: SpiceLevel | null;
  companyName?: string | null;
  gstin?: string | null;
  /** Server-held rupees; never taken from the client. */
  walletBalance?: number;
  loyaltyTier?: LoyaltyTier;
  completedOrders?: number;
  nextTier?: LoyaltyTier | null;
  ordersToNextTier?: number;
  /** Completed orders inside the live 14-day window (0 when it lapsed). */
  streakCount?: number;
  /** 3 */
  streakGoal?: number;
  /** 75 points */
  streakBonusPoints?: number;
  streakEndsAtIst?: string | null;
  flashDropsOptIn?: boolean;
  pushPayloadVersion?: PushPayloadVersion;
  referralCode?: string;
  activeSubscriptions?: Subscription[];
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

export interface AppConfigResponse {
  maintenanceMode: boolean;
  maintenanceMessage?: string;
  forceUpdate: boolean;
  updateAvailable: boolean;
  latestVersion: string;
  storeLink?: string;
  termsUrl?: string;
  privacyUrl?: string;
  cancellationPolicyUrl?: string;
}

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
  /* v4.1 geo and snooze fields */
  fssaiLicense?: string | null;
  /** Branch support contact sent on store payloads; the app falls back to BrandConfig.support. */
  supportPhone?: string | null;
  supportEmail?: string | null;
  onlineOrdersPausedUntil?: string | null;
  onlinePauseReason?: string | null;
  distanceKm?: number | null;
  isWithinDeliveryRadius?: boolean | null;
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
  /*
   * v4.0 `item_to_app_v4` (only with ?apiVersion=4) — all optional; v3.x
   * catalogs omit them.
   */
  /** Tamil name; null falls back to `name`. */
  nameTa?: string | null;
  descriptionTa?: string | null;
  dietaryTags?: DietaryTag[];
  /** Free text set by the merchant, e.g. ["Gluten", "Dairy"]. */
  allergens?: string[];
  /** Free text, e.g. "1 burger · 240 g". */
  portionInfo?: string | null;
  caloriesKcal?: number | null;
  proteinG?: number | null;
  /** Secret-menu tier: orders below it are refused with 403. "BRONZE" = everyone. */
  minLoyaltyTier?: LoyaltyTier;
  /** Newest verified customer photos (server-relative /uploads/c_….jpg), at most 4. */
  verifiedPhotos?: string[];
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
  /* v4.0 — only with ?apiVersion=4 */
  daypartContext?: DaypartContext | null;
  activeFlashDrops?: FlashDrop[];
  /** The Bearer caller's tier (the response then carries `Vary: Authorization`); null when signed out. */
  customerTier?: LoyaltyTier | null;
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

/**
 * v4.0 `AppQuoteIn` additions. `apiVersion >= 4` (or any of the three
 * wallet / flash / meal-pack keys) returns the extended quote every time.
 */
export interface QuoteV4Extras {
  apiVersion?: number;
  /** `^[A-Za-z0-9-]{1,10}$`; only kept for DINE_IN. */
  tableNumber?: string | null;
  /** Signed in only: the server takes min(balance, grandTotal). */
  useWalletBalance?: boolean;
  flashDropId?: number | null;
  /** Signed in only (401 otherwise); 409 without a pack credit left. */
  useMealPackCredit?: boolean;
}

/** v4.0 `AppOrderIn` checkout extras (orders only). Every key is optional. */
export interface OrderV4Extras {
  /** Eco default: false. */
  includeCutlery?: boolean;
  sauceOnSide?: boolean;
  /** ≤ 5 dip names, each ≤ 40 chars. */
  dipSelections?: string[];
  isGift?: boolean;
  /** ≤ 240; kept only when isGift. */
  giftNote?: string | null;
  hidePricesOnReceipt?: boolean;
  /** ≤ 160; defaults to the profile's companyName. */
  billingCompanyName?: string | null;
  /** GSTIN_REGEX; defaults to the profile's gstin. */
  billingGstin?: string | null;
  /** ≤ 120 — "ordering for someone else". */
  recipientName?: string | null;
  /** PHONE_REGEX */
  recipientPhone?: string | null;
}

export type CheckoutExtras = QuoteV4Extras & OrderV4Extras;

export interface QuoteRequest extends QuoteV4Extras {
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

export interface TaxSlab {
  sacCode: string;
  gstRatePercent: number;
  taxableAmount: number;
  cgst: number;
  sgst: number;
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
  taxBreakdown?: TaxSlab[];
  grandTotal: number;
  freeDeliveryGap: number;
  directSavingsVsAggregator: number;
  appliedOfferCode?: string | null;
  offerEligibility: OfferEligibility[];
  /* v4.0 — present when the request opted in (apiVersion 4) or a pass waived delivery. */
  flashDropId?: number | null;
  flashDropDiscount?: number;
  mealPackDiscount?: number;
  /** True when an active Sandos Pass zeroed the delivery fee. */
  deliveryFeeWaivedByPass?: boolean;
  walletBalance?: number;
  walletAmountUsed?: number;
  /** grandTotal − walletAmountUsed. */
  amountPayable?: number;
  customerTier?: LoyaltyTier | null;
}

/* ────────────────────────────────────────────────────────────────────────────
 * 3. Authenticated customer routes (Bearer accessToken)
 * ──────────────────────────────────────────────────────────────────────────── */

export interface UpdateMeBody {
  name?: string;
  email?: string;
  /** Expo push token; "" clears it (e.g. on logout). */
  pushToken?: string;
  /* v4.0 `MeUpdate` — passport, corporate profile, opt-ins */
  /** ≤ 10 of DIETARY_TAGS. */
  dietaryPrefs?: DietaryTag[];
  defaultSpiceLevel?: SpiceLevel | null;
  /** ≤ 160; "" clears. */
  companyName?: string;
  /** GSTIN_REGEX; "" clears. */
  gstin?: string;
  flashDropsOptIn?: boolean;
  /** 2 = rich push (progress, ETA, stage, delivery PIN). */
  pushPayloadVersion?: PushPayloadVersion;
}

export type PushPayloadVersion = 1 | 2;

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
  /* v4.0 */
  /** ≤ 6 of DELIVERY_PRESETS — shown to the rider. */
  deliveryPresets?: DeliveryPreset[];
  /** Gate / entrance photo: CUSTOMER_PHOTO_REGEX (uploaded first). */
  gatePhotoUrl?: string | null;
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

export interface PlaceOrderBody extends QuoteV4Extras, OrderV4Extras {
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

export type OrderType = 'STANDARD' | 'SCHEDULED' | 'BULK';
export type KitchenQueue = 'UPCOMING' | 'ACTIVE';

export interface CustomerOrder {
  id: number;
  clientOrderId: string | null;
  tokenNumber: string;
  invoiceNumber: string;
  orderChannel: 'APP';
  fulfillmentType: FulfillmentType;
  status: OrderStatus;
  paymentMethod: OrderPaymentMethod;
  paymentStatus: PaymentStatus;
  subtotal: number;
  comboDiscount: number;
  offerDiscount: number;
  loyaltyDiscount: number;
  deliveryFee: number;
  packagingFee: number;
  cgst: number;
  sgst: number;
  taxBreakdown?: TaxSlab[];
  grandTotal: number;
  items: OrderLineSummary[];
  deliveryAddress?: DeliveryAddressSnapshot | null;
  deliveryInstructions?: string | null;
  scheduledFor?: string | null;
  /** v4.6.1: STANDARD (cooked now), SCHEDULED (a booked slot) or BULK (a confirmed catering order). */
  orderType?: OrderType;
  /** v4.6.1: UPCOMING while the kitchen holds the order for later, then ACTIVE. */
  kitchenQueue?: KitchenQueue | null;
  /** v4.6.1: when the kitchen starts a SCHEDULED / BULK order (ISO with offset); null when cooked now. */
  prepStartAt?: string | null;
  hasReview: boolean;
  createdAtIst: string;
  updatedAtIst: string;
  /* v3.1 delivery handoff — set once the kitchen dispatches a DELIVERY order. */
  deliveryPartnerName?: string | null;
  /** 10-digit mobile; present only while OUT_FOR_DELIVERY. */
  deliveryPartnerPhone?: string | null;
  /** 4-digit handoff PIN the customer reads out to the rider. */
  deliveryPin?: string | null;
  /** v3.1 — the customer's own review, with any reply from the branch (GET /orders/{id} only). */
  review?: OrderReview | null;
  /*
   * v4.0 `order_v4_fields` — the customer's own order only (never kiosk or
   * public channels). All optional so a v3.x server never breaks the app.
   */
  /** DINE_IN only, else null. */
  tableNumber?: string | null;
  walletAmountUsed?: number;
  /** grandTotal − walletAmountUsed. */
  amountPayable?: number;
  flashDiscount?: number;
  mealPackDiscount?: number;
  includeCutlery?: boolean;
  sauceOnSide?: boolean;
  dipSelections?: string[];
  isGift?: boolean;
  giftNote?: string | null;
  hidePricesOnReceipt?: boolean;
  billingCompanyName?: string | null;
  billingGstin?: string | null;
  recipientName?: string | null;
  recipientPhone?: string | null;
  /** ≥ 24 chars; the public page is `shareTrackUrl` on the server origin. */
  shareTrackToken?: string | null;
  /** "/track/<token>" (server-relative). */
  shareTrackUrl?: string | null;
  pickupArrivalSignal?: ArrivalSignal | null;
  pickupArrivalAtIst?: string | null;
  sealVerified?: boolean;
  packingVerifiedAtIst?: string | null;
  /** ETA quoted when the order was placed (drives the delay apology). */
  quotedEtaMins?: number | null;
  /** `progress.view` — 0–100 for the progress bar. */
  progressPercent?: number;
  stageLabel?: string;
  etaMins?: number | null;
  addonCount?: number;
  /** Server verdict: grace window open, < 3 add-ons, NEW/PREPARING, UNPAID. */
  canAddItems?: boolean;
  addonWindowEndsAtIst?: string | null;
  /** Live only while OUT_FOR_DELIVERY and the rider has shared a fix. */
  riderLocation?: RiderLocation | null;
  doorstepPhotoUrl?: string | null;
  /** "/api/v1/app/orders/<id>/invoice.pdf" (Bearer required). */
  invoicePdfUrl?: string | null;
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

/** v4.0 `DishFeedbackIn` — private per-dish thumbs (kitchen insights only, never public). */
export interface DishFeedbackInput {
  /** Numeric catalog id of a dish on this order (422 otherwise). */
  menuItemId: number;
  isPositive: boolean;
  /** ≤ 6, each ≤ 30 chars. */
  tags?: string[];
}

/** v4.0 `ReviewPhotoIn` — an uploaded photo, optionally pinned to a dish. */
export interface ReviewPhotoInput {
  url: string;
  menuItemId?: number | null;
}

export interface ReviewBody {
  foodRating: number;
  deliveryRating?: number | null;
  tags?: string[];
  comment?: string | null;
  /* v4.0 — ignored by v3.x servers. */
  /** ≤ 3; each a CUSTOMER_PHOTO_REGEX url or {url, menuItemId}. */
  photos?: (string | ReviewPhotoInput)[];
  /** ≤ 30 */
  dishFeedback?: DishFeedbackInput[];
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
  merchantReply: string | null;
  repliedAtIst: string | null;
  /** v4.0 — the review's photo urls. */
  photos?: string[];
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
 * Mirrors sandos-backend v3.1 (`routers/customer_app.py`, `schemas/app.py`,
 * `services/{app_orders,notifications,loyalty,kitchen_load}.py`) key for key.
 * The app still treats each route as optional: on a v3.0 server (404) the
 * matching UI hides itself instead of erroring.
 * ──────────────────────────────────────────────────────────────────────────── */

/** `ServiceabilityIn` — give a pincode, a GPS point, or both. */
export interface ServiceabilityRequest {
  storeCode: string;
  /** 6-digit Indian pincode (`^[1-9]\d{5}$`). */
  pincode?: string | null;
  lat?: number | null;
  lng?: number | null;
}

export interface ServiceabilityResult {
  serviceable: boolean;
  liveDeliveryEtaMins: number;
  deliveryFee: number;
  freeDeliveryAbove: number;
  /** Present only when not serviceable, e.g. "This branch does not deliver to 600040". */
  reason?: string;
  /** Present when a GPS point was checked against the branch location. */
  distanceKm?: number;
}

/** `UpsellIn` */
export interface UpsellRequest {
  storeCode: string;
  /** Numeric menu item ids already in the cart (max 100). */
  cartItemIds: number[];
  /** v3.1 accepts DELIVERY | SELF_PICKUP only (DINE_IN is sent as SELF_PICKUP). */
  fulfillmentType: 'DELIVERY' | 'SELF_PICKUP';
  currentSubtotal: number;
}

/** The exact tag strings `services/app_orders.upsells` emits. */
export type UpsellTag = 'Unlocks Free Delivery' | 'Pairs Well' | 'Bestseller';

/** A full catalog dish plus the upsell tag and its effective (discounted) price. */
export interface UpsellItem extends MenuItem {
  upsellTag: UpsellTag | string;
  effectivePrice: number;
}

export interface UpsellsResponse {
  /** At most 4. */
  items: UpsellItem[];
  freeDeliveryGap: number;
}

/** `NOTIFICATION_TYPES` in models/customer.py. */
export type NotificationType = 'ORDER_STATUS' | 'PROMO' | 'REWARD' | 'SYSTEM';

/** `data` of an inbox row and of the Expo push that carried it. */
export interface PushData {
  orderId?: number | string;
  tokenNumber?: string;
  status?: OrderStatus;
  /** App route to open, e.g. "/tracker/42" or "/rewards". */
  route?: string;
  points?: number;
  /* v4.0 */
  flashDropId?: number;
  planCode?: string;
  /*
   * Push payload v2 (PATCH /me pushPayloadVersion=2) — on the push itself
   * only, never stored in the inbox row.
   */
  progressPercent?: number;
  stageLabel?: string;
  etaMins?: number | null;
  /** Only while OUT_FOR_DELIVERY. Never logged or persisted by the app. */
  deliveryPin?: string;
}

export interface CustomerNotification {
  id: number;
  orderId: number | null;
  title: string;
  body: string;
  type: NotificationType;
  data: PushData | null;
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

/** `LOYALTY_TX_TYPES` in models/customer.py. */
export type LoyaltyTxType =
  | 'EARN'
  | 'REDEEM'
  | 'CANCEL_REVERSAL'
  | 'ADMIN_ADJUST'
  | 'REFERRAL_BONUS'
  /** v4.0 — 75 points for 3 completed orders inside 14 days. */
  | 'STREAK_BONUS';

export interface LoyaltyTransaction {
  id: number;
  type: LoyaltyTxType;
  /** Signed: +50 earned, -20 redeemed. */
  pointsDelta: number;
  balanceAfter: number;
  note: string;
  orderId: number | null;
  createdAtIst: string;
}

export interface RewardsSummary {
  loyaltyPoints: number;
  /** "SANDOS-7K2QXM" (alphabet without 0/O/1/I/L). */
  referralCode: string;
  /** What the referrer earns when a friend completes their first order. */
  referralBonusPoints: number;
  /** What the new customer earns on their own first completed order. */
  refereeBonusPoints: number;
  totalReferrals: number;
  /** True once this account has linked someone's code. */
  referredBy: boolean;
  referralRewarded: boolean;
  /** Newest first, at most 50. Tier and streak live on GET /me in v4.0. */
  transactions: LoyaltyTransaction[];
}

/** `ReferralApplyIn` — 6–20 chars of `[A-Za-z0-9-]`; the server adds "SANDOS-" when missing. */
export interface ApplyReferralBody {
  code: string;
}

export interface ApplyReferralResponse {
  ok: boolean;
  referrerName: string | null;
  bonusPoints: number;
  message: string;
}

/** Codes are issued from an unambiguous alphabet, but the server matches any [A-Z0-9]. */
export const REFERRAL_CODE_REGEX = /^SANDOS-[A-Z0-9]{6}$/;

/* ────────────────────────────────────────────────────────────────────────────
 * 5. v4.0 flagship — creations, wallet, passes, group carts, tracker extras
 *
 * Every v4.0 route is optional: a 404 / 405 / 501 from an older server makes
 * the endpoint wrapper return null and the matching UI hides (see
 * `isFeatureMissing` in endpoints.ts). Every v4.0 response field is optional
 * on the shared DTOs above for the same reason.
 * ──────────────────────────────────────────────────────────────────────────── */

export type LoyaltyTier = 'BRONZE' | 'SILVER' | 'GOLD';
export const LOYALTY_TIERS: readonly LoyaltyTier[] = ['BRONZE', 'SILVER', 'GOLD'] as const;
/** `STREAK_WINDOW_DAYS` in core/config.py (not sent on the wire). */
export const STREAK_WINDOW_DAYS = 14;

/** `DIETARY_TAGS` in schemas/app.py (passport prefs and dish tags share one list). */
export type DietaryTag =
  | 'EGGLESS'
  | 'HIGH_PROTEIN'
  | 'JAIN'
  | 'NUT_FREE'
  | 'VEGAN'
  | 'GLUTEN_FREE'
  | 'DAIRY_FREE'
  | 'LOW_CARB'
  | 'VEG_ONLY';
export const DIETARY_TAGS: readonly DietaryTag[] = [
  'EGGLESS',
  'HIGH_PROTEIN',
  'JAIN',
  'NUT_FREE',
  'VEGAN',
  'GLUTEN_FREE',
  'DAIRY_FREE',
  'LOW_CARB',
  'VEG_ONLY',
] as const;
/** PATCH /me accepts at most this many dietaryPrefs. */
export const MAX_DIETARY_PREFS = 10;

/** `DELIVERY_PRESETS` in schemas/app.py — rider-facing handoff instructions on an address. */
export type DeliveryPreset =
  | 'LEAVE_AT_SECURITY'
  | 'LEAVE_AT_DOOR'
  | 'NO_BELL'
  | 'CALL_ON_ARRIVAL'
  | 'HAND_TO_ME'
  | 'PET_AT_HOME';
export const DELIVERY_PRESETS: readonly DeliveryPreset[] = [
  'LEAVE_AT_SECURITY',
  'LEAVE_AT_DOOR',
  'NO_BELL',
  'CALL_ON_ARRIVAL',
  'HAND_TO_ME',
  'PET_AT_HOME',
] as const;
export const MAX_DELIVERY_PRESETS = 6;

/** `GSTIN` in schemas/app.py. */
export const GSTIN_REGEX = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;
/** `CUSTOMER_PHOTO` in schemas/app.py — what /uploads/customer-photo returns. */
export const CUSTOMER_PHOTO_REGEX = /^\/uploads\/c_[0-9a-f]{32}\.(jpg|jpeg|png|webp)$/;
/** `tableNumber` pattern on AppQuoteIn. */
export const TABLE_NUMBER_REGEX = /^[A-Za-z0-9-]{1,10}$/;

/** `DAYPARTS` in services/catalog.py (IST hours). */
export type Daypart = 'MORNING' | 'LUNCH' | 'EVENING' | 'LATE_NIGHT';

/** `daypart_context(store)` */
export interface DaypartContext {
  currentDaypart: Daypart;
  /** e.g. "Lunch time" */
  greeting: string;
  /** e.g. "Hearty burgers and meals, made to order." (or the opening time when closed) */
  subtitle: string;
  isStoreOpen: boolean;
  /** Next opening (ISO IST, e.g. "2026-12-10T10:00:00+05:30"); null while open. */
  nextOpenTimeIst: string | null;
  openingHourIst: number;
  closingHourIst: number;
}

/* Flash drops — `flash_drops.to_dict` */
export interface FlashDrop {
  id: number;
  menuItemId: number;
  title: string;
  /** Off the dish's own price; the server prices it at quote time. */
  discountPercent: number;
  totalQty: number;
  remainingQty: number;
  startsAtIst: string;
  expiresAtIst: string;
  /** Seconds left when the server answered. */
  secondsLeft: number;
  isActive: boolean;
  isLive: boolean;
  createdBy?: string | null;
  /** Present when the dish is known. */
  itemName?: string;
  imageUrl?: string | null;
}

export interface FlashDropsResponse {
  flashDrops: FlashDrop[];
  serverTimeIst: string;
}

/* Saved custom creations ("My Usual") — `creation_to_dict` */
export interface SavedCreation {
  id: number;
  label: string;
  storeId: number;
  menuItemId: number;
  optionIds: number[];
  /** KOT tag, ≤ 80. */
  itemTag: string | null;
  itemName: string | null;
  price: number | null;
  imageUrl: string | null;
  isAvailable: boolean;
  createdAtIst: string;
}

/** `SavedCreationIn` — store-scoped. */
export interface SavedCreationInput {
  storeCode: string;
  /** 1–120 */
  label: string;
  menuItemId: number;
  /** ≤ 20, each must belong to the dish (422 otherwise). */
  optionIds?: number[];
  itemTag?: string | null;
}

export interface SavedCreationsResponse {
  creations: SavedCreation[];
}

export interface SavedCreationResponse {
  creation: SavedCreation;
}

/* Customer photos — POST /uploads/customer-photo (multipart field `file` only) */
export interface CustomerPhotoUpload {
  /** "/uploads/c_<32 hex>.<jpg|jpeg|png|webp>" — matches CUSTOMER_PHOTO_REGEX. */
  url: string;
}

/* Sandos Wallet — `wallet.summary` */
/** `WALLET_TX_TYPES` in models/commerce.py. */
export type WalletTxType =
  | 'SUPPORT_REFUND'
  | 'ORDER_PAYMENT'
  | 'CANCEL_REFUND'
  | 'ADMIN_CREDIT'
  | 'APOLOGY_CREDIT'
  | 'SUBSCRIPTION_PURCHASE';

export interface WalletTransaction {
  id: number;
  type: WalletTxType;
  /** Signed rupees: +149 credited, −80 spent. */
  amountDelta: number;
  balanceAfter: number;
  note: string | null;
  orderId: number | null;
  createdAtIst: string;
}

export interface WalletSummary {
  walletBalance: number;
  /** Newest first, at most 50. */
  transactions: WalletTransaction[];
}

/* Sandos Pass & meal packs — `subscriptions.plan_to_dict` / `sub_to_dict` */
/** `PLAN_TYPES` in models/commerce.py. */
export type PlanType = 'FREE_DELIVERY_PASS' | 'MEAL_PACK';
export type SubscriptionStatus = 'ACTIVE' | 'EXPIRED' | 'CANCELLED';
export type PaidVia = 'WALLET' | 'PILOT' | 'ADMIN';

export interface Plan {
  id: number;
  /** e.g. "SANDOS_PASS", "OFFICE_LUNCH_5" */
  code: string;
  name: string;
  planType: PlanType;
  price: number;
  durationDays: number;
  /** MEAL_PACK: meals included. */
  mealCredits: number | null;
  /** MEAL_PACK: most one credit takes off a meal. */
  maxMealValue: number | null;
  storeId: number | null;
  isActive: boolean;
}

export interface PlansResponse {
  plans: Plan[];
}

export interface Subscription {
  id: number;
  plan: Plan;
  status: SubscriptionStatus;
  remainingMeals: number | null;
  pricePaid: number;
  paidVia: PaidVia;
  startsAtIst: string;
  expiresAtIst: string;
}

export interface MySubscriptionsResponse {
  /** Newest first, at most 20. */
  subscriptions: Subscription[];
  active: Subscription[];
}

/** `ActivatePlanIn` — WALLET (default) debits the wallet; PILOT only on pilot servers (402 otherwise). */
export interface ActivatePlanBody {
  planCode: string;
  paymentMode?: 'WALLET' | 'PILOT';
}

export interface ActivatePlanResponse {
  subscription: Subscription;
  walletBalance: number;
}

/* Grace add-on (3-minute "Forgot something?") — `AddonIn` */
export interface AddonBody {
  /** 1–10 lines. */
  items: OrderLineInput[];
}

export interface AddonResponse {
  order: CustomerOrder;
}

/** `GRACE_ADDON_SECONDS` / `GRACE_ADDON_MAX` in core/config.py. */
export const GRACE_ADDON_SECONDS = 180;
export const GRACE_ADDON_MAX = 3;

/* Pickup arrival signal — `ArrivalSignalIn` (pickup orders only, 409 otherwise) */
export type ArrivalSignal = 'FIVE_MINS_AWAY' | 'ARRIVED';

export interface ArrivalSignalResponse {
  order: CustomerOrder;
}

/* Rider location (`order_v4_fields.riderLocation`) */
export interface RiderLocation {
  lat: number;
  lng: number;
  updatedAtIst: string | null;
}

/* Quick chat — `message_to_dict` */
/** `MESSAGE_ROLES` in models/commerce.py. */
export type MessageSenderRole = 'CUSTOMER' | 'KITCHEN' | 'RIDER';

export interface OrderMessage {
  id: number;
  orderId: number;
  senderRole: MessageSenderRole;
  senderLabel: string | null;
  body: string;
  createdAtIst: string;
}

export interface OrderMessagesResponse {
  messages: OrderMessage[];
  /** One-tap phrases for the customer. */
  presets: string[];
}

/** `MessageIn` — whitespace is collapsed server-side; 1–240 chars. Closed once COMPLETED (409). */
export interface OrderMessageBody {
  body: string;
}

export interface OrderMessageResponse {
  message: OrderMessage;
}

export const MESSAGE_MAX_LEN = 240;

/* Self-service support — `SupportIn` / `ticket_to_dict` */
/** `SUPPORT_ISSUES` in models/commerce.py. */
export type SupportIssue = 'MISSING' | 'SPILLED' | 'WRONG_ITEM' | 'COLD' | 'OTHER';
/** `SUPPORT_STATUSES` in models/commerce.py. */
export type SupportStatus = 'OPEN' | 'RESOLVED_WALLET' | 'RESOLVED_NOTE' | 'REJECTED';

/** The affectedItemName for an issue with the whole order (matched case-insensitively). */
export const WHOLE_ORDER = 'Whole order';

export interface SupportTicketBody {
  /** 1–160: a dish name from this order (case-insensitive) or WHOLE_ORDER — 422 otherwise. */
  affectedItemName: string;
  issueType: SupportIssue;
  /** ≤ 400 */
  description?: string | null;
  /** CUSTOMER_PHOTO_REGEX — uploaded first. */
  photoUrl?: string | null;
}

export interface SupportTicket {
  id: number;
  orderId: number;
  /** Canonical dish name (or "Whole order"). */
  affectedItemName: string;
  issueType: SupportIssue;
  description: string | null;
  photoUrl: string | null;
  status: SupportStatus;
  /** Set when RESOLVED_WALLET. */
  refundAmount: number | null;
  resolutionNote: string | null;
  createdAtIst: string;
  resolvedAtIst: string | null;
  /* GET /support only (joined with the order). */
  tokenNumber?: string;
  invoiceNumber?: string;
  orderTotal?: number;
}

export interface SupportTicketResponse {
  ticket: SupportTicket;
}

export interface SupportTicketsResponse {
  tickets: SupportTicket[];
}

/** `SUPPORT_WINDOW_HOURS`: issues open for this long after completion; ≤ 3 per order. */
export const SUPPORT_WINDOW_HOURS = 2;
export const SUPPORT_MAX_PER_ORDER = 3;

/* Group carts — routers/group_carts.py, `group_carts.view` */
/** `GROUP_CART_STATUSES` in models/commerce.py. */
export type GroupCartStatus = 'OPEN' | 'LOCKED' | 'CHECKED_OUT' | 'EXPIRED';

export interface GroupCartLine {
  /** Line id — the target of DELETE …/items/{id}. */
  id: number;
  menuItemId: number;
  name: string | null;
  quantity: number;
  optionIds: number[];
  note: string | null;
  unitPrice: number;
  lineTotal: number;
}

export interface GroupParticipant {
  participantName: string;
  itemsTotal: number;
  /** Null when the cart has no per-person cap. */
  remainingBudget: number | null;
  items: GroupCartLine[];
}

export interface GroupCartTotals {
  subtotal: number;
  discount: number;
  deliveryFee: number;
  packagingFee: number;
  cgst: number;
  sgst: number;
  taxBreakdown?: TaxSlab[];
  grandTotal: number;
}

/** Each participant pays their dishes plus a proportional share; shares add up to grandTotal exactly. */
export interface GroupSplitShare {
  participantName: string;
  itemsTotal: number;
  shareOfFeesAndTax: number;
  totalOwed: number;
}

export interface GroupCart {
  /** "SND-" + 6 characters from the referral alphabet, e.g. "SND-7K2QXM". */
  code: string;
  status: GroupCartStatus;
  fulfillmentType: GroupFulfillment;
  storeId: number;
  perPersonBudgetCap: number | null;
  /** True for the signed-in host only. */
  isHost: boolean;
  expiresAtIst: string | null;
  /** Bumped on every change (matches GROUP_CART_UPDATED.version). */
  version: number;
  orderId: number | null;
  /** Names only — the server never exposes phone numbers here. */
  participants: GroupParticipant[];
  /** Null when empty; `{error}` when a dish sold out meanwhile. */
  totals: GroupCartTotals | { error: string } | null;
  splitSummary: GroupSplitShare[];
}

export type GroupFulfillment = 'DELIVERY' | 'SELF_PICKUP' | 'DINE_IN';

/** `GroupCartIn` (auth required). */
export interface CreateGroupCartBody {
  storeCode: string;
  fulfillmentType: GroupFulfillment;
  /** > 0; omit for no cap. */
  perPersonBudgetCap?: number | null;
  /** 1–60, server default "Host". */
  hostName?: string;
}

/** `GroupItemIn` (auth optional — guests may add). */
export interface GroupItemBody {
  /** 1–60; the same person however it is typed (case/space-insensitive). */
  participantName: string;
  menuItemId: number;
  /** 1–20 */
  quantity: number;
  optionIds?: number[];
  /** ≤ 120 — printed on the KOT after the name. */
  note?: string | null;
}

export interface GroupCartResponse {
  groupCart: GroupCart;
}

/** POST …/items answers with the new line id and its edit key (shown once, kept in memory). */
export interface GroupItemAdded extends GroupCartResponse {
  itemId: number;
  editKey: string;
}

/** Header that proves a guest added the line they are removing. */
export const GROUP_EDIT_KEY_HEADER = 'X-Edit-Key' as const;

/** `GroupCheckoutIn` (host only). */
export interface GroupCheckoutBody {
  clientOrderId: string;
  paymentMethod: PaymentMethod;
  addressId?: number | null;
  offerCode?: string | null;
  tableNumber?: string | null;
  deliveryInstructions?: string | null;
}

export interface GroupCheckoutResponse {
  order: CustomerOrder;
  splitSummary: GroupSplitShare[];
  code: string;
}

/** Codes the server issues. The server itself accepts 4–16 of `[A-Z0-9-]`. */
export const GROUP_CODE_REGEX = /^SND-[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}$/;
export const GROUP_MAX_QTY = 20;

/* Public share-tracking — GET /api/v1/public/track/{token} (no auth, no personal data) */
export interface PublicTrackView {
  tokenNumber: string;
  status: OrderStatus;
  fulfillmentType: FulfillmentType;
  progressPercent: number;
  stageLabel: string;
  etaMins: number | null;
  timeline: unknown[];
  items: { name: string; quantity: number }[];
  store: { name: string; code: string };
  /** First name and last fix, only while OUT_FOR_DELIVERY. */
  rider: { name: string; lat: number | null; lng: number | null; updatedAtIst: string | null } | null;
  sealVerified: boolean;
  isGift: boolean;
  placedAtIst: string;
  updatedAtIst: string;
}

/* ────────────────────────────────────────────────────────────────────────────
 * 6. Live tracking WebSocket — /ws/app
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

/** v4.0 order frames re-shaped for the customer (`customer_frames`) — same body as STATUS_UPDATED. */
export interface WsOrderUpdated extends WsOrderFrame {
  event: 'ORDER_UPDATED';
}

export interface WsOrderAddon extends WsOrderFrame {
  event: 'ORDER_ADDON';
}

/** v4.0 — a rider fix for an OUT_FOR_DELIVERY order (routers/rider.py). */
export interface WsRiderLocation {
  type?: string;
  event: 'RIDER_LOCATION';
  orderId: number;
  token?: string;
  tokenNumber?: string;
  lat: number;
  lng: number;
  /** UTC ISO-8601 of the fix. */
  at: string;
  /** v4.4 rider route: minutes to the door, and the customer's own order (with the PIN). */
  etaMins?: number | null;
  order?: CustomerOrder;
}

/** v4.0 — a quick-chat message on an order (customer echo, kitchen or rider). */
export interface WsOrderMessage {
  type?: string;
  event: 'ORDER_MESSAGE';
  orderId: number;
  token?: string;
  tokenNumber?: string;
  message: OrderMessage;
}

/** v4.0 — echo of the customer's own pickup arrival signal. */
export interface WsPickupArrivalSignal {
  type?: string;
  event: 'PICKUP_ARRIVAL_SIGNAL';
  orderId: number;
  token?: string;
  tokenNumber?: string;
  signal: ArrivalSignal;
  /** "5 MINS AWAY" | "HERE" */
  label: string;
  at: string;
}

export type WsServerEvent =
  | WsRiderLocation
  | WsOrderMessage
  | WsPickupArrivalSignal
  | WsOrderUpdated
  | WsOrderAddon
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
  'ORDER_UPDATED',
  'ORDER_ADDON',
  'ORDER_MESSAGE',
  'PICKUP_ARRIVAL_SIGNAL',
  'RIDER_LOCATION',
] as const;

/*
 * /ws/group/{code} — no auth. On connect: {type:"READY", event:"READY", code};
 * on every change: GROUP_CART_UPDATED {code, version, status} (the client then
 * GETs the cart); "ping" → {type:"PONG"}. Unknown code → close 1008.
 */
export type WsGroupFrame =
  | { type: 'READY'; event?: 'READY'; code: string }
  | { type: 'GROUP_CART_UPDATED'; event?: 'GROUP_CART_UPDATED'; code: string; version: number; status: GroupCartStatus }
  | { type: 'PONG' };

export function isWsGroupFrame(value: unknown): value is WsGroupFrame {
  if (typeof value !== 'object' || value === null) return false;
  const type = (value as { type?: unknown }).type;
  return type === 'READY' || type === 'GROUP_CART_UPDATED' || type === 'PONG';
}

export function isWsServerEvent(value: unknown): value is WsServerEvent {
  if (typeof value !== 'object' || value === null) return false;
  const event = (value as { event?: unknown }).event;
  return typeof event === 'string' && (WS_EVENTS as readonly string[]).includes(event);
}
