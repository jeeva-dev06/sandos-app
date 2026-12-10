import type { Address, CatalogResponse, CustomerNotification, CustomerOrder, MenuItem, OrderLineModifiers, OrderLineSummary, QuoteResponse, RewardsSummary, StoreBranch } from '@/api/types';

export const store: StoreBranch = {
  id: 1,
  code: 'ANN',
  name: 'Sandos Anna Nagar',
  address: '2nd Avenue, Anna Nagar, Chennai',
  deliveryEnabled: true,
  pickupEnabled: true,
  deliveryFee: 30,
  freeDeliveryAbove: 299,
  packagingFee: 10,
  minDeliveryOrder: 99,
  estimatedDeliveryMins: 30,
  isAcceptingOnlineOrders: true,
};

export const makeItem = (over: Partial<MenuItem> & Pick<MenuItem, 'id'>): MenuItem => base({ categoryId: 10, name: `Dish ${over.id}`, ...over });

const base = (over: Partial<MenuItem> & Pick<MenuItem, 'id' | 'categoryId' | 'name'>): MenuItem => ({
  description: 'House-made, grilled to order in the Sandos kitchen.',
  price: 149,
  discountPercent: 0,
  isVeg: true,
  isAvailable: true,
  isBestseller: false,
  spiceLevel: null,
  prepTimeMins: 10,
  stockCount: null,
  imageUrl: null,
  ratingAvg: null,
  ratingCount: 0,
  availableFromHour: null,
  availableToHour: null,
  modifierGroups: [],
  ...over,
});

export const paneer = base({
  id: 101,
  categoryId: 10,
  name: 'Paneer Tikka Sando',
  price: 189,
  isBestseller: true,
  spiceLevel: 'SPICY',
  ratingAvg: 4.6,
  ratingCount: 1280,
  stockCount: 3,
  modifierGroups: [
    {
      id: 1,
      name: 'Bread',
      isRequired: true,
      minSelect: 1,
      maxSelect: 1,
      options: [
        { id: 11, name: 'Sourdough', priceDelta: 0, isAvailable: true },
        { id: 12, name: 'Multigrain', priceDelta: 20, isAvailable: true },
      ],
    },
    {
      id: 2,
      name: 'Add-ons',
      isRequired: false,
      minSelect: 0,
      maxSelect: 2,
      options: [
        { id: 21, name: 'Extra Cheese', priceDelta: 30, isAvailable: true },
        { id: 22, name: 'Jalapeño', priceDelta: 15, isAvailable: true },
      ],
    },
  ],
});

export const chicken = base({
  id: 102,
  categoryId: 10,
  name: 'Peri Peri Chicken Sando',
  price: 229,
  discountPercent: 10,
  isVeg: false,
  ratingAvg: 4.4,
  ratingCount: 640,
});

export const fries = base({ id: 201, categoryId: 20, name: 'Masala Fries', price: 99, stockCount: 40 });
export const soldOutNachos = base({ id: 202, categoryId: 20, name: 'Loaded Nachos', price: 159, isAvailable: false });
export const coffee = base({ id: 301, categoryId: 30, name: 'Cold Coffee', price: 129 });
export const brownie = base({ id: 401, categoryId: 40, name: 'Sizzling Brownie', price: 179 });

export const catalog: CatalogResponse = {
  store,
  categories: [
    { id: 10, name: 'Signature Sandos', displayOrder: 1 },
    { id: 20, name: 'Sides', displayOrder: 2 },
    { id: 30, name: 'Beverages', displayOrder: 3 },
    { id: 40, name: 'Desserts', displayOrder: 4, availableFromHour: 17, availableToHour: 23 },
  ],
  items: [paneer, chicken, fries, soldOutNachos, coffee, brownie],
  offers: [
    {
      id: 1,
      code: 'APPFIRST',
      title: 'First app order',
      description: 'Only on the Sandos app',
      channel: 'APP',
      discountType: 'PERCENT',
      discountValue: 40,
      minOrderAmount: 199,
      maxDiscount: 100,
      isActive: true,
    },
    {
      id: 2,
      code: 'FLAT75',
      title: 'Flat ₹75 off',
      description: 'Everywhere Sandos',
      channel: 'ALL',
      discountType: 'FLAT',
      discountValue: 75,
      minOrderAmount: 499,
      isActive: true,
    },
    {
      id: 3,
      code: 'OLDPROMO',
      title: 'Expired',
      description: 'Inactive',
      channel: 'APP',
      discountType: 'FLAT',
      discountValue: 50,
      minOrderAmount: 0,
      isActive: false,
    },
    {
      id: 4,
      code: 'COUNTER10',
      title: 'Walk-in only',
      description: 'POS only',
      channel: 'POS' as unknown as 'ALL',
      discountType: 'PERCENT',
      discountValue: 10,
      minOrderAmount: 0,
      isActive: true,
    },
  ],
  catalogVersion: 42,
  serverDateIst: '2026-12-09',
  serverTimeIst: '2026-12-09T14:00:00+05:30',
};

export const quote: QuoteResponse = {
  subtotal: 378,
  comboDiscount: 0,
  offerDiscount: 100,
  loyaltyDiscount: 20,
  deliveryFee: 0,
  packagingFee: 10,
  taxableAmount: 268,
  cgst: 6.7,
  sgst: 6.7,
  grandTotal: 281.4,
  freeDeliveryGap: 0,
  directSavingsVsAggregator: 86,
  appliedOfferCode: 'APPFIRST',
  offerEligibility: [
    { code: 'APPFIRST', eligible: true, reason: null, estimatedDiscount: 100 },
    { code: 'FLAT75', eligible: false, reason: 'Add ₹121 more to unlock', estimatedDiscount: 0 },
  ],
};

/** The kiosk-shaped modifier record v3.0 stores per order line. */
export function mods(over: Partial<OrderLineModifiers> = {}): OrderLineModifiers {
  return {
    selectedFlavor: '',
    flavorExtraPrice: 0,
    spiceLevel: '',
    iceLevel: '',
    sweetness: '',
    mealUpgrade: false,
    addOns: [],
    addOnDetails: [],
    kitchenNote: '',
    ...over,
  };
}

/** One order line exactly as v3.0 `_line_to_dict` serialises it. */
export function makeLine(over: Partial<OrderLineSummary> = {}): OrderLineSummary {
  return {
    id: String(over.menuItemId ?? 1),
    menuItemId: 101,
    name: 'Paneer Tikka Sando',
    nameTa: null,
    quantity: 1,
    unitPrice: 189,
    totalPrice: 189,
    isCombo: false,
    comboItems: [],
    comboSavings: 0,
    modifiers: mods(),
    itemTag: '',
    ...over,
  };
}

export function makeOrder(over: Partial<CustomerOrder> = {}): CustomerOrder {
  return {
    id: 9001,
    clientOrderId: '00000000-0000-4000-8000-00000000abcd',
    tokenNumber: 'S-001',
    invoiceNumber: 'SND/ANN/2026-27/000123',
    orderChannel: 'APP',
    fulfillmentType: 'DELIVERY',
    status: 'NEW',
    paymentMethod: 'COD',
    paymentStatus: 'UNPAID',
    subtotal: 378,
    comboDiscount: 0,
    offerDiscount: 0,
    loyaltyDiscount: 0,
    deliveryFee: 30,
    packagingFee: 10,
    cgst: 10.45,
    sgst: 10.45,
    grandTotal: 438.9,
    items: [
      makeLine({
        menuItemId: 101,
        name: 'Paneer Tikka Sando',
        quantity: 2,
        unitPrice: 189,
        totalPrice: 378,
        modifiers: mods({ selectedFlavor: 'Sourdough' }),
        itemTag: 'For Mom',
      }),
    ],
    deliveryAddress: null,
    deliveryInstructions: null,
    scheduledFor: null,
    hasReview: false,
    createdAtIst: '2026-12-09T19:42:10',
    updatedAtIst: '2026-12-09T19:42:10',
    ...over,
  };
}

/* ── v3.1 fixtures ─────────────────────────────────────────────────────────── */

export const homeAddress: Address = {
  id: 501,
  label: 'Home',
  recipientName: 'Priya Raman',
  recipientPhone: '9876543210',
  addressLine1: '14 Lake View Road',
  addressLine2: null,
  landmark: 'Opp. Park',
  city: 'Chennai',
  pincode: '600040',
  lat: null,
  lng: null,
  isDefault: true,
  // v4.0 address_to_dict always carries these
  deliveryPresets: [],
  gatePhotoUrl: null,
};

export const rewards: RewardsSummary = {
  loyaltyPoints: 130,
  referralCode: 'SANDOS-PR2345',
  referralBonusPoints: 50,
  refereeBonusPoints: 50,
  totalReferrals: 2,
  referredBy: false,
  referralRewarded: false,
  transactions: [
    { id: 1, type: 'EARN', pointsDelta: 30, balanceAfter: 100, note: 'Earned on INV-014', orderId: 14, createdAtIst: '2026-12-01T13:10:00+05:30' },
    { id: 2, type: 'REFERRAL_BONUS', pointsDelta: 50, balanceAfter: 150, note: '', orderId: null, createdAtIst: '2026-12-03T18:00:00+05:30' },
    { id: 3, type: 'REDEEM', pointsDelta: -20, balanceAfter: 130, note: 'Redeemed on INV-021', orderId: 21, createdAtIst: '2026-12-05T20:30:00+05:30' },
  ],
};

export function makeNotification(over: Partial<CustomerNotification> = {}): CustomerNotification {
  return {
    id: 1,
    type: 'ORDER_STATUS',
    title: 'Your order is being prepared',
    body: 'The kitchen has started on order S-001.',
    orderId: 9001,
    data: { orderId: 9001, tokenNumber: 'S-001', status: 'PREPARING', route: '/tracker/9001' },
    isRead: false,
    createdAtIst: '2026-12-09T19:45:00+05:30',
    ...over,
  };
}

/* ── v4.0 fixtures: exact shapes of sandos-backend 11429a2 serializers ──────── */

/** `order_v4_fields` for a fresh, unpaid DELIVERY order (services/app_orders.py). */
export function orderV4Fields(): Required<
  Pick<
    CustomerOrder,
    | 'tableNumber'
    | 'walletAmountUsed'
    | 'amountPayable'
    | 'flashDiscount'
    | 'mealPackDiscount'
    | 'includeCutlery'
    | 'sauceOnSide'
    | 'dipSelections'
    | 'isGift'
    | 'giftNote'
    | 'hidePricesOnReceipt'
    | 'billingCompanyName'
    | 'billingGstin'
    | 'recipientName'
    | 'recipientPhone'
    | 'shareTrackToken'
    | 'shareTrackUrl'
    | 'pickupArrivalSignal'
    | 'pickupArrivalAtIst'
    | 'sealVerified'
    | 'packingVerifiedAtIst'
    | 'quotedEtaMins'
    | 'progressPercent'
    | 'stageLabel'
    | 'etaMins'
    | 'addonCount'
    | 'canAddItems'
    | 'addonWindowEndsAtIst'
    | 'riderLocation'
    | 'doorstepPhotoUrl'
    | 'invoicePdfUrl'
  >
> {
  return {
    tableNumber: null,
    walletAmountUsed: 0,
    amountPayable: 438.9,
    flashDiscount: 0,
    mealPackDiscount: 0,
    includeCutlery: false,
    sauceOnSide: false,
    dipSelections: [],
    isGift: false,
    giftNote: null,
    hidePricesOnReceipt: false,
    billingCompanyName: null,
    billingGstin: null,
    recipientName: null,
    recipientPhone: null,
    shareTrackToken: 'tok_ABCdef12-345678901234',
    shareTrackUrl: '/track/tok_ABCdef12-345678901234',
    pickupArrivalSignal: null,
    pickupArrivalAtIst: null,
    sealVerified: false,
    packingVerifiedAtIst: null,
    quotedEtaMins: 32,
    progressPercent: 10,
    stageLabel: 'Order received',
    etaMins: 32,
    addonCount: 0,
    canAddItems: true,
    addonWindowEndsAtIst: '2026-12-09T19:45:10+05:30',
    riderLocation: null,
    doorstepPhotoUrl: null,
    invoicePdfUrl: '/api/v1/app/orders/9001/invoice.pdf',
  };
}

/** A customer order exactly as `GET /orders/{id}` returns it at 11429a2. */
export const makeV4Order = (over: Partial<CustomerOrder> = {}): CustomerOrder => makeOrder({ ...orderV4Fields(), ...over });

/** `item_to_app_v4` additions (services/catalog.py). */
export const itemV4Fields: Required<
  Pick<MenuItem, 'nameTa' | 'descriptionTa' | 'dietaryTags' | 'allergens' | 'portionInfo' | 'caloriesKcal' | 'proteinG' | 'minLoyaltyTier' | 'verifiedPhotos'>
> = {
  nameTa: null,
  descriptionTa: null,
  dietaryTags: [],
  allergens: [],
  portionInfo: '',
  caloriesKcal: null,
  proteinG: null,
  minLoyaltyTier: 'BRONZE',
  verifiedPhotos: [],
};

/** `POST /quote` with `apiVersion: 4` (services/app_orders.py `quote`). */
export const quoteV4: QuoteResponse = {
  ...quote,
  flashDropId: null,
  flashDropDiscount: 0,
  mealPackDiscount: 0,
  deliveryFeeWaivedByPass: false,
  walletBalance: 0,
  walletAmountUsed: 0,
  amountPayable: 281.4,
  customerTier: 'BRONZE',
};
