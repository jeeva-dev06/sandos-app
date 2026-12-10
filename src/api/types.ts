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
  /* v4.0 */
  savedCreations: `${API_PREFIX}/saved-creations`,
  savedCreation: (id: number) => `${API_PREFIX}/saved-creations/${id}`,
  dishPhotos: (menuItemId: number) => `${API_PREFIX}/items/${menuItemId}/photos`,
  customerPhoto: `${API_PREFIX}/uploads/customer-photo`,
  wallet: `${API_PREFIX}/wallet`,
  plans: `${API_PREFIX}/plans`,
  activatePlan: (code: string) => `${API_PREFIX}/plans/${encodeURIComponent(code)}/activate`,
  invoicePdf: (orderId: number) => `${API_PREFIX}/orders/${orderId}/invoice.pdf`,
  orderAddon: (orderId: number) => `${API_PREFIX}/orders/${orderId}/addon`,
  arrivalSignal: (orderId: number) => `${API_PREFIX}/orders/${orderId}/arrival-signal`,
  orderChat: (orderId: number) => `${API_PREFIX}/orders/${orderId}/chat`,
  orderSupport: (orderId: number) => `${API_PREFIX}/orders/${orderId}/support`,
  groupCarts: `${API_PREFIX}/group-carts`,
  groupCart: (code: string) => `${API_PREFIX}/group-carts/${encodeURIComponent(code)}`,
  joinGroupCart: (code: string) => `${API_PREFIX}/group-carts/${encodeURIComponent(code)}/join`,
  groupItems: (code: string, memberId: number) =>
    `${API_PREFIX}/group-carts/${encodeURIComponent(code)}/members/${memberId}/items`,
  groupCheckout: (code: string) => `${API_PREFIX}/group-carts/${encodeURIComponent(code)}/checkout`,
} as const;

/** Public browser tracking page for a share token (served by the backend, outside /api). */
export const trackPagePath = (shareTrackToken: string) => `/track/${encodeURIComponent(shareTrackToken)}`;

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

/** DINE_IN is v4.0 (table QR); v3.x servers accept DELIVERY | SELF_PICKUP only. */
export type FulfillmentType = 'DELIVERY' | 'SELF_PICKUP' | 'DINE_IN';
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
  /* v4.0 passport, wallet & tier (absent on v3.x). */
  walletBalance?: number;
  loyaltyTier?: LoyaltyTier;
  dietaryTags?: DietaryTag[];
  defaultSpiceLevel?: SpiceLevel | null;
  companyName?: string | null;
  gstin?: string | null;
  flashDropsOptIn?: boolean;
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
  /* v4.0 */
  dineInEnabled?: boolean;
  /** IST hour the kitchen opens (0–23). */
  openingHour?: number | null;
  closingHour?: number | null;
}

export interface StoresResponse {
  stores: StoreBranch[];
}

export interface Category {
  id: number;
  name: string;
  /** v4.0 — Tamil name; "" or absent falls back to `name`. */
  nameTa?: string | null;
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
  /* v4.0 — all optional; v3.x catalogs omit them. */
  nameTa?: string | null;
  descriptionTa?: string | null;
  portionInfo?: PortionInfo | null;
  macros?: Macros | null;
  dietaryTags?: DietaryTag[];
  allergens?: Allergen[];
  /** Secret-menu dish: orderable only at or above this tier. */
  memberTier?: Exclude<LoyaltyTier, 'BRONZE'> | null;
  /** Verified customer photo count (the gallery loads from /items/{id}/photos). */
  photoCount?: number;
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
  /* v4.0 */
  isStoreOpen?: boolean;
  /** Next opening time when closed (ISO IST). */
  opensAtIst?: string | null;
  daypartContext?: DaypartContext | null;
  activeFlashDrops?: FlashDrop[];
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

/** v4.0 checkout extras, shared by /quote and /orders. Every key is optional. */
export interface CheckoutExtras {
  /** DINE_IN only. */
  tableNumber?: string | null;
  /** Eco default: false. */
  cutleryRequested?: boolean;
  saucesOnSide?: boolean;
  /** Extra dip cups (0–6). */
  extraDips?: number;
  useWallet?: boolean;
  useMealPackCredit?: boolean;
  recipient?: { name: string; phone: string } | null;
  gift?: { hidePrices: boolean; note: string } | null;
  gstInvoice?: { companyName: string; gstin: string } | null;
}

export interface QuoteRequest extends CheckoutExtras {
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
  /* v4.0 */
  walletApplied?: number;
  walletBalance?: number;
  /** True when an active Sandos Pass zeroed the delivery fee. */
  passFreeDelivery?: boolean;
  mealPackCreditApplied?: boolean;
  mealPackDiscount?: number;
  mealsRemaining?: number | null;
  extraDipsFee?: number;
  /** grandTotal minus walletApplied. */
  amountPayable?: number;
}

/* ────────────────────────────────────────────────────────────────────────────
 * 3. Authenticated customer routes (Bearer accessToken)
 * ──────────────────────────────────────────────────────────────────────────── */

export interface UpdateMeBody {
  name?: string;
  email?: string;
  /** Expo push token; "" clears it (e.g. on logout). */
  pushToken?: string;
  /* v4.0 passport */
  dietaryTags?: DietaryTag[];
  defaultSpiceLevel?: SpiceLevel | null;
  companyName?: string;
  gstin?: string;
  flashDropsOptIn?: boolean;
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
  /** v4.0 — gate / entrance photo (server-relative). */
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

export interface PlaceOrderBody extends CheckoutExtras {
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
  /** v3.1 — the customer's own review, with any reply from the branch (GET /orders/{id} only). */
  review?: OrderReview | null;
  /* v4.0 tracker extras — all optional. */
  tableNumber?: string | null;
  /** Public token for `<server>/track/<token>`. */
  shareTrackToken?: string | null;
  sealVerified?: boolean;
  /** Set when the kitchen ran late and an apology credit went to the wallet. */
  delayApologySentAt?: string | null;
  delayApologyCredit?: number | null;
  doorstepPhotoUrl?: string | null;
  arrivalSignal?: ArrivalSignal | null;
  /** End of the grace add-on window; the app falls back to createdAtIst + 180 s. */
  addonWindowEndsAtIst?: string | null;
  completedAtIst?: string | null;
  walletApplied?: number;
  isGift?: boolean;
  recipientName?: string | null;
  gstInvoice?: { companyName: string; gstin: string } | null;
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

/** v4.0 private per-dish feedback (kitchen only, never public). */
export interface DishRatingInput {
  orderLineId: string;
  thumbsUp: boolean;
  tags: string[];
}

export interface ReviewBody {
  foodRating: number;
  deliveryRating?: number | null;
  tags?: string[];
  comment?: string | null;
  /* v4.0 — ignored by v3.x servers. */
  dishRatings?: DishRatingInput[];
  photoUrl?: string | null;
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
export type LoyaltyTxType = 'EARN' | 'REDEEM' | 'CANCEL_REVERSAL' | 'ADMIN_ADJUST' | 'REFERRAL_BONUS';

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
  /** Newest first, at most 50. */
  transactions: LoyaltyTransaction[];
  /* v4.0 — tier ladder and craving streak (absent on v3.1). */
  tier?: LoyaltyTier;
  tierProgress?: TierProgress | null;
  streak?: CravingStreak | null;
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

export type DietaryTag = 'EGGLESS' | 'JAIN' | 'HIGH_PROTEIN' | 'NUT_FREE';
export const DIETARY_TAGS: readonly DietaryTag[] = ['EGGLESS', 'JAIN', 'HIGH_PROTEIN', 'NUT_FREE'] as const;

export type Allergen = 'NUTS' | 'DAIRY' | 'GLUTEN' | 'EGG' | 'SOY' | 'ONION_GARLIC';

export type Daypart = 'BREAKFAST' | 'LUNCH' | 'EVENING' | 'DINNER' | 'LATE_NIGHT';

export interface DaypartContext {
  daypart: Daypart;
  /** e.g. "Lunch Express" */
  label: string;
  /** e.g. "Good afternoon" */
  greeting?: string | null;
  /** Category the hero shortcut opens. */
  categoryId?: number | null;
}

export interface PortionInfo {
  serves: number;
  grams?: number | null;
}

export interface Macros {
  kcal: number;
  proteinG?: number | null;
  carbsG?: number | null;
  fatG?: number | null;
}

export interface FlashDrop {
  id: number;
  menuItemId: number;
  title: string;
  flashPrice: number;
  originalPrice: number;
  stockLeft: number;
  /** ISO-8601 IST end of the drop. */
  endsAtIst: string;
}

export interface TierProgress {
  current: LoyaltyTier;
  next: LoyaltyTier | null;
  /** Completed orders still needed for `next`. */
  ordersToNext: number;
  /** Completed orders counted toward the tier. */
  completedOrders: number;
}

export interface CravingStreak {
  /** Orders in the current window. */
  count: number;
  /** Orders that complete the streak (3). */
  target: number;
  windowDays: number;
  rewardPoints: number;
  /** When the current window closes (ISO IST), null before the first order. */
  windowEndsAtIst?: string | null;
}

/* Saved custom creations ("My Usual") */
export interface SavedCreation {
  id: number;
  name: string;
  menuItemId: number;
  optionIds: number[];
  tag: string;
  createdAtIst: string;
}

export interface SavedCreationInput {
  name: string;
  menuItemId: number;
  optionIds: number[];
  tag?: string;
}

export interface SavedCreationsResponse {
  creations: SavedCreation[];
}

/* Customer photos */
export type CustomerPhotoPurpose = 'GATE' | 'SUPPORT' | 'REVIEW';

export interface CustomerPhotoUpload {
  /** Server-relative, e.g. "/uploads/customer/3f9a.jpg". */
  url: string;
}

export interface DishPhoto {
  id: number;
  url: string;
  customerName?: string | null;
  createdAtIst: string;
}

export interface DishPhotosResponse {
  photos: DishPhoto[];
}

/* Sandos Wallet */
export type WalletTxType = 'SUPPORT_REFUND' | 'ORDER_PAYMENT' | 'APOLOGY_CREDIT' | 'CANCEL_REFUND' | 'ADMIN_ADJUST';

export interface WalletTransaction {
  id: number;
  type: WalletTxType;
  /** Signed rupees: +149 credited, -80 spent. */
  amountDelta: number;
  balanceAfter: number;
  note: string;
  orderId: number | null;
  createdAtIst: string;
}

export interface WalletSummary {
  balance: number;
  transactions: WalletTransaction[];
}

/* Sandos Pass & Lunch Packs */
export type PlanKind = 'DELIVERY_PASS' | 'MEAL_PACK';

export interface Plan {
  code: string;
  kind: PlanKind;
  title: string;
  description: string;
  price: number;
  validityDays: number;
  /** MEAL_PACK only. */
  meals?: number | null;
}

export interface Subscription {
  id: number;
  planCode: string;
  kind: PlanKind;
  status: 'ACTIVE' | 'EXPIRED' | 'USED_UP';
  mealsRemaining?: number | null;
  expiresAtIst: string;
}

export interface PlansResponse {
  plans: Plan[];
  active: Subscription[];
}

export interface ActivatePlanResponse {
  subscription: Subscription;
  walletBalance?: number;
}

/* Grace add-on (3-minute "Forgot something?") */
export interface AddonBody {
  items: OrderLineInput[];
}

export interface AddonResponse {
  order: CustomerOrder;
  /** What the add-on added to the bill (no extra delivery fee). */
  addonTotal: number;
}

/** Window after placement during which the add-on route accepts items. */
export const GRACE_ADDON_SECONDS = 180;

/* Pickup arrival signal */
export type ArrivalSignal = 'FIVE_MINS_AWAY' | 'ARRIVED';

export interface ArrivalSignalResponse {
  ok: boolean;
  signal: ArrivalSignal;
  signalledAtIst: string;
}

/* Quick chat */
export type ChatSender = 'CUSTOMER' | 'KITCHEN' | 'RIDER';

export interface ChatMessage {
  id: number;
  orderId: number;
  sender: ChatSender;
  text: string;
  createdAtIst: string;
}

export interface ChatResponse {
  messages: ChatMessage[];
}

/** Max length of a custom quick-chat message. */
export const CHAT_MAX_LEN = 120;

/* Support tickets */
export type SupportIssue = 'MISSING' | 'SPILLED' | 'WRONG_ITEM' | 'COLD';
export type SupportStatus = 'OPEN' | 'IN_REVIEW' | 'RESOLVED' | 'REJECTED';

export interface SupportTicketBody {
  /** `OrderLineSummary.id` of the affected line. */
  orderLineId: string;
  issue: SupportIssue;
  note?: string;
  photoUrl?: string | null;
}

export interface SupportTicket {
  id: number;
  orderId: number;
  orderLineId: string;
  issue: SupportIssue;
  status: SupportStatus;
  /** e.g. "₹149 credited to your Sandos Wallet" */
  resolution?: string | null;
  creditAmount?: number | null;
  createdAtIst: string;
  resolvedAtIst?: string | null;
}

export interface SupportTicketsResponse {
  tickets: SupportTicket[];
}

/** Support opens for this long after an order is completed. */
export const SUPPORT_WINDOW_HOURS = 2;

/* Group carts */
export type GroupCartStatus = 'OPEN' | 'ORDERED' | 'CLOSED';

export interface GroupLine {
  menuItemId: number;
  quantity: number;
  optionIds: number[];
  tag: string;
  name: string;
  unitPrice: number;
  lineTotal: number;
}

export interface GroupMember {
  id: number;
  name: string;
  isHost: boolean;
  items: GroupLine[];
  subtotal: number;
}

export interface GroupCart {
  /** 6 characters, e.g. "K7Q2XM". */
  code: string;
  storeCode: string;
  fulfillmentType: FulfillmentType;
  status: GroupCartStatus;
  /** Per-person cap in rupees; null = no cap. */
  budgetPerPerson: number | null;
  members: GroupMember[];
  orderId?: number | null;
  createdAtIst: string;
}

export interface CreateGroupCartBody {
  storeCode: string;
  fulfillmentType: FulfillmentType;
  hostName: string;
  budgetPerPerson?: number | null;
}

export interface JoinGroupCartBody {
  name: string;
}

/** Create and join answer with the cart plus this device's member credentials. */
export interface GroupMembership {
  cart: GroupCart;
  memberId: number;
  /** Sent back as `memberSecret` on item updates; kept in memory only. */
  memberSecret: string;
}

export interface GroupItemsBody {
  memberSecret: string;
  items: OrderLineInput[];
}

export interface GroupCartResponse {
  cart: GroupCart;
}

export interface GroupCheckoutBody {
  memberSecret: string;
  paymentMethod: PaymentMethod;
  addressId?: number | null;
  offerCode?: string | null;
}

export interface GroupSplitShare {
  memberId: number;
  name: string;
  /** Items + their share of fees and taxes, rounded to the rupee. */
  amount: number;
}

export interface GroupCheckoutResponse {
  order: CustomerOrder;
  split: GroupSplitShare[];
}

export const GROUP_CODE_REGEX = /^[A-Z0-9]{6}$/;

/* Dine-in table QR */
/** QR payloads look like "https://<host>/t/ANN/12" or "sandos://table?store=ANN&table=12". */
export const TABLE_NUMBER_REGEX = /^[A-Za-z]?\d{1,3}$/;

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

/** v4.0 — live rider position for an OUT_FOR_DELIVERY order. */
export interface WsRiderLocation {
  type?: string;
  event: 'RIDER_LOCATION';
  orderId: number;
  lat: number;
  lng: number;
  distanceKm?: number | null;
  etaMins?: number | null;
  updatedAtIst: string;
}

/** v4.0 — a quick-chat message on an order (sent by the kitchen, rider, or echoed back). */
export interface WsChatMessage {
  type?: string;
  event: 'CHAT_MESSAGE';
  orderId: number;
  message: ChatMessage;
}

export type WsServerEvent =
  | WsRiderLocation
  | WsChatMessage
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
  'RIDER_LOCATION',
  'CHAT_MESSAGE',
] as const;

export function isWsServerEvent(value: unknown): value is WsServerEvent {
  if (typeof value !== 'object' || value === null) return false;
  const event = (value as { event?: unknown }).event;
  return typeof event === 'string' && (WS_EVENTS as readonly string[]).includes(event);
}
