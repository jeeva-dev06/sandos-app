# Sandos backend v3.0 + v3.1 + v4.0 — client contract

The single source of truth in code is [`src/api/types.ts`](../src/api/types.ts). This page
summarises it for humans. All JSON is **camelCase** (the server also accepts snake_case on
input). All money values are rupees (numbers, up to 2 decimals). All `…AtIst` timestamps are
ISO-8601 in Asia/Kolkata (`+05:30`).

**Verification status.**

| Sections | Backend | Status |
| --- | --- | --- |
| 1–3, 6 | v3.0 | Checked field by field against `routers/customer_app.py`, `routers/customer_auth.py`, `routers/ws.py`, `schemas/app.py`, `services/{app_orders,catalog,billing}.py`; re-checked at `11429a2` |
| 4 | v3.1 | **Verified against `sandos-backend` `11429a2`** (first checked at `6b747d5`). Every v3.1 route, request key and response key is unchanged at `11429a2`; v4.0 only adds keys |
| 5, 6 | v4.0 | **Verified against `sandos-backend` `11429a2`**: `routers/{customer_app,group_carts,public,ws}.py`, `schemas/app.py`, `services/{app_orders,catalog,billing,flash_drops,group_carts,subscriptions,wallet,tracking,progress,notifications,engagement,delay_monitor,websocket,uploads,invoice}.py` |

Every v3.1 and v4.0 route is optional for the app. A `404`, `405` or `501` hides that feature
instead of showing an error. v3.x `_In` schemas ignore unknown keys, so the v4.0 opt-in flags
below are harmless on a v3.1 server.

**v4.0 opt-in flags (all sent by the app).**

| Where | Flag | Effect at `11429a2` |
| --- | --- | --- |
| `GET /catalog` | query `apiVersion=4` (int 1–9, default 3) | adds `daypartContext`, `activeFlashDrops`, `customerTier` and the v4 dish keys. The server reads an optional Bearer token for `customerTier`; the `ETag` includes the tier and the response sends `Vary: Authorization` |
| `POST /quote`, `POST /orders` | body `apiVersion: 4` | returns the extended quote keys every time (also switched on by `useWalletBalance`, `flashDropId` or `useMealPackCredit`) |
| `PATCH /me` | body `pushPayloadVersion: 2` (`1`\|`2`) | order-status pushes carry `progressPercent`, `stageLabel`, `etaMins` and, while `OUT_FOR_DELIVERY`, `deliveryPin` |

Base URL: `http://192.168.1.6:8000` in development builds, `expo.extra.productionApiUrl`
from `app.json` in release builds, overridable from the hidden developer setting in Profile.

---

## 1. Consumer OTP auth — `/api/v1/app/auth/*`

| Method | Path | Body | Response |
| --- | --- | --- | --- |
| POST | `/api/v1/app/auth/request-otp` | `{ phone }` — `^[6-9]\d{9}$` | `{ message, expiresInSeconds, devOtp? }` |
| POST | `/api/v1/app/auth/verify-otp` | `{ phone, otp }` | `{ accessToken, refreshToken, customer: CustomerProfile }` |
| POST | `/api/v1/app/auth/refresh` | `{ refreshToken }` | `{ accessToken, refreshToken }` |
| POST | `/api/v1/app/auth/logout` (Bearer) | `{ refreshToken? }` | `{ ok }` |

`CustomerProfile = { phone, name?, email?, loyaltyPoints, totalOrders }` — `verify-otp` returns
only these five keys at `11429a2`; `GET /me` adds the v4.0 keys (section 5).

`devOtp` is only returned by non-production backends. The app shows an autofill pill when it
is present and never renders or logs the code itself.

## 2. Public browse & server-authoritative quote (no login needed)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/v1/app/stores` | `{ stores: StoreBranch[] }` |
| GET | `/api/v1/app/catalog?store_code=<code>&apiVersion=4` | Optional Bearer (tier). Supports `If-None-Match` → `304 Not Modified` with `ETag` |
| POST | `/api/v1/app/quote` | Optional Bearer. Every number on the bill comes from here. |

```ts
StoreBranch { id, code, name, address, deliveryEnabled, pickupEnabled, deliveryFee,
  freeDeliveryAbove, packagingFee, minDeliveryOrder, estimatedDeliveryMins,
  isAcceptingOnlineOrders,
  // v3.1 live kitchen pulse (optional)
  liveKitchenLoad?: "LOW"|"MODERATE"|"BUSY", activeKitchenOrders?,
  livePickupEtaMins?, liveDeliveryEtaMins? }

CatalogResponse { store, categories: Category[], items: MenuItem[], offers: Offer[],
  catalogVersion, serverDateIst /* "YYYY-MM-DD" */, serverTimeIst /* full ISO, +05:30 */ }

Category { id, name, displayOrder, availableFromHour?, availableToHour? }

MenuItem { id, categoryId, name, description, price, discountPercent, isVeg, isAvailable,
  isBestseller, spiceLevel?: "MILD"|"MEDIUM"|"SPICY"|null, prepTimeMins, stockCount?,
  imageUrl /* "" when unset, usually "/uploads/…" */, ratingAvg /* 0 when unrated */,
  ratingCount, availableFromHour?, availableToHour?, modifierGroups: ModifierGroup[] }

ModifierGroup { id, name, isRequired, minSelect, maxSelect, options: ModifierOption[] }
ModifierOption { id, name, priceDelta, isAvailable }

Offer { id, code, title, description, channel: "ALL"|"APP", discountType: "PERCENT"|"FLAT",
  discountValue, minOrderAmount, maxDiscount?, applicableCategoryId?,
  happyHourStart? /* IST hour 0–23 */, happyHourEnd? /* IST hour 0–23 */, isActive }
```

**Dish photos.** `imageUrl` is server-relative (`/uploads/dishes/burger.jpg`, served by the
backend's `/uploads` mount), absolute (`https://…`), or `""`. The app renders every photo
through `resolveMediaUrl(imageUrl, serverBaseUrl)` ([`src/lib/media.ts`](../src/lib/media.ts)):
relative paths are joined to the active server with duplicate slashes collapsed, absolute
URLs pass through, and empty, broken or unsafe values (`javascript:`, `file:`, `//host`) fall
back to the warm placeholder frame.

Quote request / response:

```ts
QuoteRequest /* AppQuoteIn */ { storeCode, fulfillmentType: "DELIVERY"|"SELF_PICKUP"|"DINE_IN",
  items: OrderLineInput[] /* 1–50 */, offerCode?, redeemPoints?,
  // v4.0
  apiVersion?: 4, tableNumber? /* ^[A-Za-z0-9-]{1,10}$, DINE_IN */, useWalletBalance?,
  flashDropId?, useMealPackCredit? }

OrderLineInput /* AppLineIn */ { menuItemId?, quantity /* 1–50 */,
  optionIds?: number[] /* catalog modifier option ids, max 20 */, isCombo?,
  comboItems?: ComboComponentInput[], tag? /* KOT label, string, max 60, "" for none */ }
ComboComponentInput { menuItemId, quantity? /* 1–10 */, flavor? }
```

> **Do not send `modifiers` or `itemTag: null`.** On the server `modifiers` is the kiosk's
> name-based object (`spiceLevel`, `addOns`, …) and `tag` is a plain string: an array of
> `{groupId, optionId}` or a `null` tag fails validation (`422`). The app keeps
> `{groupId, optionId}` pairs in the cart only, to make radio groups exclusive, and sends
> the option ids. Combo dishes carry no add-ons.

```ts

QuoteResponse { subtotal, comboDiscount, offerDiscount, loyaltyDiscount, deliveryFee,
  packagingFee, taxableAmount, cgst, sgst, grandTotal, freeDeliveryGap,
  directSavingsVsAggregator, appliedOfferCode?, offerEligibility: OfferEligibility[] }
OfferEligibility { code, eligible, reason?, estimatedDiscount }
```

`tag` is the customer's KOT label (e.g. "For Mom", "No Onion") printed on the kitchen ticket
(the server also accepts `itemTag`). It comes back on order lines as `itemTag`.

## 3. Authenticated customer routes (Bearer `accessToken`)

| Method | Path | Body / query | Response |
| --- | --- | --- | --- |
| GET / PATCH | `/api/v1/app/me` | `MeUpdate` (`pushToken: ""` clears it) | bare `CustomerProfile` (v4 keys, section 5) |
| GET | `/api/v1/app/addresses` | | `{ addresses: Address[] }` |
| POST | `/api/v1/app/addresses` | `AddressInput` (max 20 per customer) | `201 { address }` |
| PATCH | `/api/v1/app/addresses/{id}` | partial `AddressInput` | `{ address }` |
| DELETE | `/api/v1/app/addresses/{id}` | | `{ ok }` |
| GET / POST / DELETE | `/api/v1/app/favorites` | `{ menuItemIds }` | `{ menuItemIds }` |
| POST | `/api/v1/app/orders` | `PlaceOrderBody` | `201 { order }` new · `200 { order }` idempotent retry |
| GET | `/api/v1/app/orders?limit=20&offset=0` | | `{ orders, yourUsual: UsualItem[] }` |
| GET | `/api/v1/app/orders/{orderId}` | | `{ order }` |
| POST | `/api/v1/app/orders/{orderId}/cancel` | `{ reason? }` — only when `status === "NEW"` | `{ order }` |
| POST | `/api/v1/app/orders/{orderId}/review` | `ReviewIn` — COMPLETED only, once | `201 { review }` |

```ts
MeUpdate { name?, email?, pushToken?,
  // v4.0
  dietaryPrefs? /* ≤ 10 DietaryTag */, defaultSpiceLevel?, companyName? /* ≤ 160 */,
  gstin? /* GSTIN regex */, flashDropsOptIn?, pushPayloadVersion?: 1|2 }   // walletBalance is ignored

Address { id, label: "Home"|"Work"|"Other", recipientName, recipientPhone, addressLine1,
  addressLine2?, landmark?, city, pincode, lat?, lng?, isDefault,
  // v4.0 (also accepted by POST / PATCH)
  deliveryPresets: DeliveryPreset[] /* ≤ 6 */, gatePhotoUrl: string|null /* /uploads/c_<32hex>.<ext> */ }
DeliveryPreset = "LEAVE_AT_SECURITY"|"LEAVE_AT_DOOR"|"NO_BELL"|"CALL_ON_ARRIVAL"|"HAND_TO_ME"|"PET_AT_HOME"

PlaceOrderBody /* AppOrderIn = AppQuoteIn + */ { clientOrderId, storeCode, fulfillmentType,
  paymentMethod: "COD"|"PAY_AT_PICKUP"|"ONLINE_UPI"|"ONLINE_CARD" /* never WALLET */,
  items: OrderLineInput[], offerCode?, redeemPoints?, addressId?, scheduledFor?,
  deliveryInstructions? /* ≤ 300 */,
  // v4.0 opt-ins from QuoteRequest, plus the checkout extras:
  includeCutlery?, sauceOnSide?, dipSelections? /* ≤ 5 names, ≤ 40 chars */, isGift?,
  giftNote? /* ≤ 240 */, hidePricesOnReceipt?, billingCompanyName? /* ≤ 160 */, billingGstin?,
  recipientName? /* ≤ 120 */, recipientPhone? /* ^[6-9]\d{9}$ */ }

ReviewIn { foodRating /* 1–5 */, deliveryRating?, tags? /* ≤ 10 */, comment? /* ≤ 500 */,
  // v4.0
  photos?: (string | { url, menuItemId? })[] /* ≤ 3 uploaded customer photos */,
  dishFeedback?: { menuItemId, isPositive, tags? /* ≤ 6 */ }[] /* ≤ 30 */ }

CustomerOrder { id, clientOrderId, tokenNumber, invoiceNumber, orderChannel: "APP",
  fulfillmentType, status: "NEW"|"PREPARING"|"READY"|"OUT_FOR_DELIVERY"|"COMPLETED"|"CANCELLED",
  paymentMethod /* + "WALLET" when the wallet paid it all */, paymentStatus: "UNPAID"|"PAID"|"REFUNDED", subtotal, comboDiscount,
  offerDiscount, loyaltyDiscount, deliveryFee, packagingFee, cgst, sgst, grandTotal,
  items: OrderLineSummary[], deliveryAddress?, deliveryInstructions?, scheduledFor?,
  hasReview, createdAtIst, updatedAtIst,
  // v3.1 delivery handoff & review (optional)
  deliveryPartnerName?, deliveryPartnerPhone?, deliveryPin? /* 4 digits */,
  review?: OrderReview }

OrderLineSummary { id /* string */, menuItemId?, name, nameTa?, quantity, unitPrice,
  totalPrice, isCombo, comboItems: OrderComboComponentSummary[], comboSavings,
  modifiers: OrderLineModifiers, itemTag /* "" when none */ }
OrderLineModifiers { selectedFlavor, flavorExtraPrice, spiceLevel, iceLevel, sweetness,
  mealUpgrade, addOns: string[], addOnDetails: { name, nameTa?, price }[], kitchenNote }
OrderComboComponentSummary { menuItemId /* kiosk SKU string */, id /* numeric id */, name,
  nameTa?, quantity, unitPrice, flavor, flavorExtraPrice, categoryId }

OrderReview { id, orderId, foodRating, deliveryRating?, tags, comment?, createdAtIst,
  merchantReply: string|null /* v3.1 */, repliedAtIst: string|null /* v3.1 */,
  photos: string[] /* v4.0 */ }

UsualItem { menuItemId, name, price, imageUrl?, isAvailable, timesOrdered, lastOrderedAtIst? }
```

Reorder maps a past line's recorded option names (flavour, spice / ice / sweetness, add-ons)
back onto the live catalog's option ids by name, and skips options that no longer exist.

`clientOrderId` is a UUID v4 idempotency key. The app reuses it for every retry of the same
cart and only rotates it when the cart, coupon or rewards choice changes.

`scheduledFor` is `null` for ASAP or an ISO-8601 timestamp with `+05:30` (ASAP / +30 / +45 / +60 min).

## 4. v3.1 engagement (verified against `11429a2`)

| Method | Path | Body / query | Response |
| --- | --- | --- | --- |
| POST | `/api/v1/app/serviceability` (optional Bearer) | `{ storeCode, pincode?, lat?, lng? }`: a pincode, a GPS point, or both | `ServiceabilityResult` |
| POST | `/api/v1/app/upsells` (optional Bearer) | `{ storeCode, cartItemIds: number[], fulfillmentType: "DELIVERY"\|"SELF_PICKUP", currentSubtotal }` | `{ items: UpsellItem[] /* ≤ 4 */, freeDeliveryGap }` |
| GET | `/api/v1/app/notifications?limit=50` (1–100) | | `{ notifications: CustomerNotification[], unreadCount }` |
| POST | `/api/v1/app/notifications/{id}/read` | `{}` | `{ ok }` |
| POST | `/api/v1/app/notifications/read-all` | `{}` | `{ ok, unreadCount: 0 }` |
| GET | `/api/v1/app/rewards` | | `RewardsSummary` |
| POST | `/api/v1/app/referrals/apply` | `{ code }`: 6–20 chars `[A-Za-z0-9-]`, `SANDOS-` added when missing | `{ ok, referrerName, bonusPoints, message }` |

```ts
ServiceabilityResult { serviceable, liveDeliveryEtaMins, deliveryFee, freeDeliveryAbove,
  reason? /* only when not serviceable */, distanceKm? /* only for a GPS point */ }

UpsellItem = MenuItem & { upsellTag: "Unlocks Free Delivery"|"Pairs Well"|"Bestseller",
  effectivePrice }

CustomerNotification { id, orderId|null, title, body,
  type: "ORDER_STATUS"|"PROMO"|"REWARD"|"SYSTEM", data: PushData|null, isRead, createdAtIst }
PushData { orderId?, tokenNumber?, status?, route? /* e.g. "/tracker/42" */, points?,
  // v4.0 (push payload v2, order-status pushes only)
  progressPercent?, stageLabel?, etaMins?, deliveryPin? /* OUT_FOR_DELIVERY; push only, never in the inbox */,
  flashDropId? /* route "/flash-drops" */, planCode? /* route "/subscriptions" */, ticketId? }

RewardsSummary { loyaltyPoints, referralCode /* "SANDOS-7K2QXM" */, referralBonusPoints,
  refereeBonusPoints, totalReferrals, referredBy, referralRewarded,
  transactions: LoyaltyTransaction[] /* newest first, ≤ 50 */ }   // tier & streak live on GET /me
LoyaltyTransaction { id, type: "EARN"|"REDEEM"|"CANCEL_REVERSAL"|"ADMIN_ADJUST"|"REFERRAL_BONUS"
  |"STREAK_BONUS" /* v4.0, 75 pts */,
  pointsDelta /* signed */, balanceAfter, note, orderId|null, createdAtIst }
```

Server facts the app relies on:

- Kitchen load is `BUSY` at 11+ active orders (+15 min), `MODERATE` at 5+ (+8 min), `LOW`
  otherwise.
- A `DELIVERY` order outside the zone is refused at `POST /orders` with `400`.

How the app uses them:

- **Kitchen pulse.** `/stores` is polled every 60 s. `LOW` shows green "Kitchen Fast · ~N mins",
  `MODERATE` amber "Steady Rush", `BUSY` ember "Peak Kitchen". With no `liveKitchenLoad`
  there is no pill and no invented countdown.
- **Serviceability** is checked when an address is picked, when a GPS pin is dropped (the pin
  card), after an address is saved, and again right before a `DELIVERY` order is submitted.
  Results are cached for 5 min. When `serviceable === false` the app explains why and offers
  a 1-tap switch to Self-Pickup. An unknown result never blocks an order.
- **Upsells** are re-requested, debounced by 400 ms, when the cart or mode changes (`DINE_IN`
  is sent as `SELF_PICKUP`). Dishes already in the cart, unorderable dishes, and dishes with
  required options are hidden.
- **Delivery handoff.** The rider card and the 4-digit PIN show only for `DELIVERY` while
  `OUT_FOR_DELIVERY`. "Reply from Sandos" shows when `review.merchantReply` is set.

### Push notifications

- The OS permission is asked **once**, 1.2 s after an OTP sign-in, never on cold start.
- On a device build with an EAS project id, the Expo token is sent with
  `PATCH /me { pushToken, pushPayloadVersion: 2 }` when the token (or the payload version) changes,
  and cleared with `{ pushToken: "" }` at sign-out.
- The push is `{ to, title, body, data: PushData, channelId: "orders" }`. A tap opens
  `/tracker/{orderId}` for order rows, else `data.route` when it is on the allow-list
  (`/tracker/<id>`, `/rewards`, `/wallet`, `/pass`, `/notifications`, `/orders`). The server's
  `/subscriptions` opens `/pass`, `/flash-drops` opens Home and `/support` opens Orders; anything
  else is ignored. A foreground push shows the app's own top banner. `deliveryPin` is shown on
  the tracker only and is redacted from logs (the logger drops every `*pin*` key).
- Expo Go, web and builds without a project id skip registration. `expo-notifications` is not
  loaded inside Expo Go.

## 5. v4.0 flagship (verified against `11429a2`, every route optional)

Each call degrades to "feature hidden" on `404`/`405`/`501`. Mutations show the server's
`detail` (or a friendly "not available at this kitchen yet") on failure.

| # | Method | Path | Body / query | Response |
| --- | --- | --- | --- | --- |
| 4 | GET | `/api/v1/app/flash-drops?store_code=` | | `{ flashDrops: FlashDrop[], serverTimeIst }` |
| 5 | GET | `/api/v1/app/saved-creations` (Bearer) | | `{ creations: SavedCreation[] }` |
| 5 | POST | `/api/v1/app/saved-creations` | `{ storeCode, label /* 1–120 */, menuItemId, optionIds, itemTag? /* ≤ 80 */ }` | `201 { creation }` |
| 5 | DELETE | `/api/v1/app/saved-creations/{id}` | | `204` (empty) |
| 11, 18 | POST | `/api/v1/app/uploads/customer-photo` | `multipart/form-data`, the single field `file` (JPEG / PNG / WEBP) | `201 { url: "/uploads/c_<32hex>.<ext>" }` |
| 12 | GET | `/api/v1/app/wallet` | | `{ walletBalance, transactions: WalletTransaction[] }` |
| 9 | GET | `/api/v1/app/plans` | | `{ plans: Plan[] }` |
| 9 | POST | `/api/v1/app/subscriptions/activate` | `{ planCode, paymentMode: "WALLET"\|"PILOT" }` | `201 { subscription, walletBalance }` · `409` wallet short / pass already active · `402` PILOT off |
| 9 | GET | `/api/v1/app/subscriptions/me` | | `{ subscriptions: Subscription[], active: Subscription[] }` |
| 20 | GET | `/api/v1/app/orders/{id}/invoice.pdf[?gift_receipt=true]` | Bearer header (never in the URL) | `application/pdf` |
| 14 | POST | `/api/v1/app/orders/{id}/addon` | `{ items: OrderLineInput[] /* 1–10 */ }` — 180 s, NEW/PREPARING, UNPAID, ≤ 3 add-ons | `{ order }` |
| 16 | POST | `/api/v1/app/orders/{id}/arrival-signal` | `{ signal: "FIVE_MINS_AWAY"\|"ARRIVED" }` — SELF_PICKUP / TAKEAWAY in NEW, PREPARING, READY | `{ order }` |
| 17 | GET | `/api/v1/app/orders/{id}/messages` | | `{ messages: OrderMessage[], presets: string[] }` |
| 17 | POST | `/api/v1/app/orders/{id}/messages` | `{ body /* 1–240, whitespace collapsed */ }` — refused once COMPLETED | `201 { message }` |
| 18 | POST | `/api/v1/app/orders/{id}/support` | `{ affectedItemName /* a dish on the order or "Whole order" */, issueType, description? /* ≤ 400 */, photoUrl? }` — ≤ 2 h after completion, ≤ 3 per order | `201 { ticket }` |
| 18 | GET | `/api/v1/app/support` | | `{ tickets: SupportTicket[] }` (+ `tokenNumber`, `invoiceNumber`, `orderTotal`) |
| 7 | POST | `/api/v1/app/group-carts` (Bearer, host) | `{ storeCode, fulfillmentType, hostName, perPersonBudgetCap? }` | `201 { groupCart }` |
| 7 | GET | `/api/v1/app/group-carts/{code}` (optional Bearer) | `code` = `SND-` + 6 of `ABCDEFGHJKMNPQRSTUVWXYZ23456789` | `{ groupCart }` |
| 7 | POST | `/api/v1/app/group-carts/{code}/items` (optional Bearer) | `{ participantName, menuItemId, quantity /* 1–20 */, optionIds, note? /* ≤ 120 */ }` | `201 { itemId, editKey, groupCart }` · `400` over the per-person budget |
| 7 | DELETE | `/api/v1/app/group-carts/{code}/items/{itemId}` | header **`X-Edit-Key: <editKey>`** (host / the adding customer need none) | `{ groupCart }` · `403` otherwise |
| 7 | POST | `/api/v1/app/group-carts/{code}/checkout` (Bearer, host only) | `{ clientOrderId, paymentMethod, addressId?, offerCode?, tableNumber?, deliveryInstructions? }` — idempotent | `{ order, splitSummary, code }` |
| 15 | GET | `/api/v1/public/track/{token}` (no auth) | | `PublicTrackView`; browser page at `<server>/track/{token}` |

```ts
CustomerProfile (GET /me) += { dietaryPrefs: DietaryTag[], defaultSpiceLevel, companyName, gstin,
  walletBalance, loyaltyTier: "BRONZE"|"SILVER"|"GOLD", completedOrders, nextTier|null,
  ordersToNextTier, streakCount, streakGoal /* 3 */, streakBonusPoints /* 75 */, streakEndsAtIst,
  flashDropsOptIn /* default true */, pushPayloadVersion /* default 1 */, referralCode,
  activeSubscriptions: Subscription[] }
DietaryTag = "EGGLESS"|"JAIN"|"HIGH_PROTEIN"|"NUT_FREE"|"VEGAN"|"GLUTEN_FREE"|"DAIRY_FREE"|"LOW_CARB"|"VEG_ONLY"

MenuItem (apiVersion=4) += { nameTa, descriptionTa, dietaryTags: DietaryTag[],
  allergens: string[] /* free text, e.g. "Gluten" */, portionInfo: string, caloriesKcal|null,
  proteinG|null, minLoyaltyTier /* "BRONZE" = open menu */, verifiedPhotos: string[] }
CatalogResponse (apiVersion=4) += { daypartContext: DaypartContext, activeFlashDrops: FlashDrop[],
  customerTier: LoyaltyTier|null }   // categories carry no nameTa; stores no dine-in flag
DaypartContext { currentDaypart: "MORNING"|"LUNCH"|"EVENING"|"LATE_NIGHT" /* 5–11, 11–16, 16–22, else */,
  greeting, subtitle, isStoreOpen, nextOpenTimeIst|null, openingHourIst, closingHourIst }
FlashDrop { id, menuItemId, title, discountPercent, totalQty, remainingQty, startsAtIst,
  expiresAtIst, secondsLeft, isActive, isLive, createdBy, itemName?, imageUrl? }

QuoteResponse (v4) += { flashDropId, flashDropDiscount /* already inside subtotal */,
  mealPackDiscount, deliveryFeeWaivedByPass, walletBalance, walletAmountUsed, amountPayable,
  customerTier }

CustomerOrder += { tableNumber, walletAmountUsed, amountPayable, flashDiscount, mealPackDiscount,
  includeCutlery, sauceOnSide, dipSelections, isGift, giftNote, hidePricesOnReceipt,
  billingCompanyName, billingGstin, recipientName, recipientPhone, shareTrackToken,
  shareTrackUrl /* "/track/{token}" */, pickupArrivalSignal, pickupArrivalAtIst, sealVerified,
  packingVerifiedAtIst, quotedEtaMins, progressPercent, stageLabel, etaMins, addonCount,
  canAddItems, addonWindowEndsAtIst, riderLocation: { lat, lng, updatedAtIst }|null,
  doorstepPhotoUrl, invoicePdfUrl }
// offerDiscount excludes the meal-pack discount. There is no delay-apology field: the delay
// monitor credits the wallet (APOLOGY_CREDIT, with orderId) and posts an inbox note.

SavedCreation { id, label, storeId, menuItemId, optionIds, itemTag, itemName, price, imageUrl,
  isAvailable, createdAtIst }
WalletTransaction { id, type: "SUPPORT_REFUND"|"ORDER_PAYMENT"|"CANCEL_REFUND"|"ADMIN_CREDIT"
  |"APOLOGY_CREDIT"|"SUBSCRIPTION_PURCHASE", amountDelta /* signed */, balanceAfter, note,
  orderId|null, createdAtIst }
Plan { id, code, name, planType: "FREE_DELIVERY_PASS"|"MEAL_PACK", price, durationDays,
  mealCredits|null, maxMealValue|null, storeId|null, isActive }
Subscription { id, plan: Plan, status: "ACTIVE"|"EXPIRED"|"CANCELLED", remainingMeals|null,
  pricePaid, paidVia: "WALLET"|"PILOT"|"ADMIN", startsAtIst, expiresAtIst }
OrderMessage { id, orderId, senderRole: "CUSTOMER"|"KITCHEN"|"RIDER", senderLabel, body, createdAtIst }
SupportTicket { id, orderId, affectedItemName, issueType: "MISSING"|"SPILLED"|"WRONG_ITEM"|"COLD"|"OTHER",
  description, photoUrl, status: "OPEN"|"RESOLVED_WALLET"|"RESOLVED_NOTE"|"REJECTED",
  refundAmount, resolutionNote, createdAtIst, resolvedAtIst }

GroupCart { code, status: "OPEN"|"LOCKED"|"CHECKED_OUT"|"EXPIRED", fulfillmentType, storeId,
  perPersonBudgetCap|null, isHost, expiresAtIst, version, orderId|null,
  participants: { participantName, itemsTotal, remainingBudget, items: { id, menuItemId, name,
    quantity, optionIds, note, unitPrice, lineTotal }[] }[],
  totals: { subtotal, discount, deliveryFee, packagingFee, cgst, sgst, grandTotal } | { error } | null,
  splitSummary: { participantName, itemsTotal, shareOfFeesAndTax, totalOwed }[] }

PublicTrackView { tokenNumber, status, fulfillmentType, progressPercent, stageLabel, etaMins,
  timeline, items: { name, quantity }[], store: { name, code },
  rider: { name, lat, lng, updatedAtIst }|null, sealVerified, isGift, placedAtIst, updatedAtIst }
```

How the app uses them:

- **Wallet.** The app sends `useWalletBalance: true` with a normal payment method. When the
  wallet covers the whole bill the server records `paymentMethod: "WALLET"` itself.
- **Flash drops.** One tap adds the dish at a preview price and pins the drop to the cart; the
  cart sends `flashDropId` to `/quote` and `/orders` only while that dish is in it.
- **Delivery presets** are saved on the address with `PATCH /addresses/{id} { deliveryPresets }`.
- **Group carts.** Joining is local: a participant just picks a name. Each `POST …/items`
  returns an `editKey` for that line, held **in memory only** and sent back in `X-Edit-Key` to
  remove it. Keys are dropped at sign-out and never written to storage; recipient phones and
  GSTINs typed at checkout are treated the same way.
- **Support tickets** come from `GET /support`, filtered by order; the tracker polls while one
  is OPEN.
- **Tier and streak** come from `GET /me`; `minLoyaltyTier` gates secret-menu dishes.

## 6. Live tracking WebSocket — `/ws/app`

- URL: `ws(s)://<host>/ws/app`. **The token is never placed in the URL** (the server refuses
  `?token=` with close `1008`).
- Auth: `Authorization: Bearer <accessToken>` upgrade header (React Native supports it), or a
  first frame `{ "type": "AUTH", "token": "<accessToken>" }` within the server's auth timeout.
  The app sends both. The server answers `{ type: "READY", event: "READY", storeCode,
  serverDateIst, serverTimeIst }`, then pushes this customer's own order events plus the
  branch's catalog changes, and closes `1008` on logout or when the access token expires.
- Keep-alive: `{ "type": "PING" }` every 20 s → `{ "type": "PONG" }`.
- Reconnect: exponential backoff 1 s → 2 s → 4 s … capped at 30 s. After every reconnect the app
  re-fetches orders over HTTP to catch up. Close codes 4401 / 4403 / 1008 trigger a silent token
  refresh before reconnecting.

Server → client events:

Every server frame carries both `type` and `event` (same value).

| `event` | Payload |
| --- | --- |
| `STATUS_UPDATED` | `{ orderId, status, paymentStatus, order }` |
| `ORDER_PAID` | `{ orderId, status, paymentStatus, order }` |
| `ORDER_CANCELLED` | `{ orderId, status: "CANCELLED", paymentStatus, order }` |
| `NEW_ORDER` | `{ orderId, status, paymentStatus, order }` |
| `CATALOG_UPDATED` / `OFFERS_UPDATED` | `{ catalogVersion }`, with no branch field (the socket only gets its own branch) → catalog re-validated via ETag, `/stores` refreshed |
| `ORDER_UPDATED` (v4.0) | `{ orderId, status, paymentStatus, order }` |
| `ORDER_ADDON` (v4.0) | `{ orderId, status, paymentStatus, order }` → the grace add-on landed |
| `ORDER_MESSAGE` (v4.0) | `{ orderId, token, tokenNumber, message: OrderMessage }` → appended to the quick-chat thread |
| `PICKUP_ARRIVAL_SIGNAL` (v4.0) | `{ orderId, token, tokenNumber, signal, label, at }` → patches `pickupArrivalSignal` on the cached order |
| `RIDER_LOCATION` (v4.0) | `{ orderId, token, tokenNumber, lat, lng, at /* UTC ISO */ }` → live rider telemetry on the tracker (memory only); the ETA is the order's `etaMins` |

v3.1 left the socket unchanged; `11429a2` adds the five v4.0 events above. Status events also refresh the lock-screen progress
notification, one per order (`order-progress-<id>`), which is replaced in place and dismissed
on COMPLETED/CANCELLED.

Order events also refresh the notifications inbox.

When `order` is included it replaces the cached copy. Otherwise the status is applied to the
cached order (or the order is re-fetched). Status never moves backwards, except to `CANCELLED`.

### Group-cart socket — `/ws/group/{code}` (v4.0)

- **No authentication and no token**: the code is the capability. The app never attaches a
  header or query token to it.
- On connect: `{ type: "READY", event: "READY", code }`. On every change:
  `{ type: "GROUP_CART_UPDATED", event: "GROUP_CART_UPDATED", code, version, status }`, after
  which the app re-GETs the cart.
- Keep-alive: the text `ping` (or `{ "type": "ping" }`) → `{ "type": "PONG" }`, every 20 s.
- An unknown code closes with `1008`; the app stops reconnecting. Other drops back off
  1 s → 30 s, with a 30 s HTTP poll as the fallback.

## Errors

FastAPI-style `{ "detail": "…" }` (string or validation array). The app shows `detail` verbatim.
A `401` on any authenticated call triggers **one** shared `/auth/refresh`. If the refresh fails,
both tokens are wiped from secure storage and the app returns to guest mode.
