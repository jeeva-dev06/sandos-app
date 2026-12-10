# Sandos backend v3.0 + v3.1 + v4.0 — client contract

The single source of truth in code is [`src/api/types.ts`](../src/api/types.ts). This page
summarises it for humans. All JSON is **camelCase** (the server also accepts snake_case on
input). All money values are rupees (numbers, up to 2 decimals). All `…AtIst` timestamps are
ISO-8601 in Asia/Kolkata (`+05:30`).

**Verification status.**

| Sections | Backend | Status |
| --- | --- | --- |
| 1–3, 6 | v3.0 | Checked field by field against `routers/customer_app.py`, `routers/customer_auth.py`, `routers/ws.py`, `schemas/app.py`, `services/{app_orders,catalog,billing}.py` |
| 4 | v3.1 (`sandos-backend` `6b747d5`) | Checked key for key against `routers/customer_app.py`, `schemas/app.py`, `services/{app_orders,notifications,loyalty,kitchen_load}.py`, `models/customer.py` |
| 5 | v4.0 flagship | **Designed by the app ahead of the backend.** No v4.0 source was available to verify against; the paths and keys below are the app's proposal |

Every v3.1 and v4.0 route is optional for the app. A `404`, `405` or `501` hides that feature
instead of showing an error. Every v4.0 field is optional, and v3.x `_In` schemas ignore
unknown keys, so sending v4.0 keys to a v3.1 server is harmless. An untouched checkout sends
a byte-identical v3.1 body.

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

`CustomerProfile = { phone, name?, email?, loyaltyPoints, totalOrders }`

`devOtp` is only returned by non-production backends. The app shows an autofill pill when it
is present and never renders or logs the code itself.

## 2. Public browse & server-authoritative quote (no login needed)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/api/v1/app/stores` | `{ stores: StoreBranch[] }` |
| GET | `/api/v1/app/catalog?store_code=<code>` | Supports `If-None-Match` → `304 Not Modified` with `ETag` |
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
QuoteRequest { storeCode, fulfillmentType: "DELIVERY"|"SELF_PICKUP",
  items: OrderLineInput[], offerCode?, redeemPoints? }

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
| GET / PATCH | `/api/v1/app/me` | `{ name?, email?, pushToken? }` (`pushToken: ""` clears it) | bare `CustomerProfile` |
| GET | `/api/v1/app/addresses` | | `{ addresses: Address[] }` |
| POST | `/api/v1/app/addresses` | `AddressInput` (max 20 per customer) | `201 { address }` |
| PATCH | `/api/v1/app/addresses/{id}` | partial `AddressInput` | `{ address }` |
| DELETE | `/api/v1/app/addresses/{id}` | | `{ ok }` |
| GET / POST / DELETE | `/api/v1/app/favorites` | `{ menuItemIds }` | `{ menuItemIds }` |
| POST | `/api/v1/app/orders` | `PlaceOrderBody` | `201 { order }` new · `200 { order }` idempotent retry |
| GET | `/api/v1/app/orders?limit=20&offset=0` | | `{ orders, yourUsual: UsualItem[] }` |
| GET | `/api/v1/app/orders/{orderId}` | | `{ order }` |
| POST | `/api/v1/app/orders/{orderId}/cancel` | `{ reason? }` — only when `status === "NEW"` | `{ order }` |
| POST | `/api/v1/app/orders/{orderId}/review` | `{ foodRating, deliveryRating?, tags?, comment?, dishRatings? /* v4.0 */, photoUrl? /* v4.0 */ }` — COMPLETED only, once | `201 { review }` |

```ts
Address { id, label: "Home"|"Work"|"Other", recipientName, recipientPhone, addressLine1,
  addressLine2?, landmark?, city, pincode, lat?, lng?, isDefault }

PlaceOrderBody { clientOrderId, storeCode, fulfillmentType,
  paymentMethod: "COD"|"PAY_AT_PICKUP"|"ONLINE_UPI"|"ONLINE_CARD", items: OrderLineInput[],
  offerCode?, redeemPoints?, addressId?, scheduledFor?, deliveryInstructions? }

CustomerOrder { id, clientOrderId, tokenNumber, invoiceNumber, orderChannel: "APP",
  fulfillmentType, status: "NEW"|"PREPARING"|"READY"|"OUT_FOR_DELIVERY"|"COMPLETED"|"CANCELLED",
  paymentMethod, paymentStatus: "UNPAID"|"PAID"|"REFUNDED", subtotal, comboDiscount,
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
  merchantReply: string|null /* v3.1 */, repliedAtIst: string|null /* v3.1 */ }

UsualItem { menuItemId, name, price, imageUrl?, isAvailable, timesOrdered, lastOrderedAtIst? }
```

Reorder maps a past line's recorded option names (flavour, spice / ice / sweetness, add-ons)
back onto the live catalog's option ids by name, and skips options that no longer exist.

`clientOrderId` is a UUID v4 idempotency key. The app reuses it for every retry of the same
cart and only rotates it when the cart, coupon or rewards choice changes.

`scheduledFor` is `null` for ASAP or an ISO-8601 timestamp with `+05:30` (ASAP / +30 / +45 / +60 min).

## 4. v3.1 engagement (verified against v3.1)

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
PushData { orderId?, tokenNumber?, status?, route? /* e.g. "/tracker/42" */, points? }

RewardsSummary { loyaltyPoints, referralCode /* "SANDOS-7K2QXM" */, referralBonusPoints,
  refereeBonusPoints, totalReferrals, referredBy, referralRewarded,
  transactions: LoyaltyTransaction[] /* newest first, ≤ 50 */,
  tier? /* v4.0 */, tierProgress? /* v4.0 */, streak? /* v4.0 */ }
LoyaltyTransaction { id, type: "EARN"|"REDEEM"|"CANCEL_REVERSAL"|"ADMIN_ADJUST"|"REFERRAL_BONUS",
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
  `PATCH /me { pushToken }` when it changes, and cleared with `{ pushToken: "" }` at sign-out.
- The v3.1 push is `{ to, title, body, data: PushData, channelId: "orders" }`. A tap opens
  `data.route` when it is on the allow-list (`/tracker/<id>`, `/rewards`, `/wallet`, `/pass`,
  `/notifications`, `/orders`), else `/tracker/{orderId}`. A foreground push shows the app's
  own top banner.
- Expo Go, web and builds without a project id skip registration. `expo-notifications` is not
  loaded inside Expo Go.

## 5. v4.0 flagship (designed, every route optional)

> Not yet verified against a backend. Each call degrades to "feature hidden" on
> `404`/`405`/`501`. Mutations show a friendly "not available at this kitchen yet" toast.

| # | Method | Path | Body | Response |
| --- | --- | --- | --- | --- |
| 5 | GET / POST | `/api/v1/app/saved-creations` | `{ name, menuItemId, optionIds, tag }` | `{ creations }` / `201 { creation }` |
| 5 | DELETE | `/api/v1/app/saved-creations/{id}` | | `{ ok }` |
| 6 | GET | `/api/v1/app/items/{menuItemId}/photos` | | `{ photos: DishPhoto[] }` |
| 11, 18 | POST | `/api/v1/app/uploads/customer-photo` | `multipart/form-data`: `file`, `purpose: GATE\|SUPPORT\|REVIEW` | `201 { url }` |
| 12 | GET | `/api/v1/app/wallet` | | `{ balance, transactions: WalletTransaction[] }` |
| 9 | GET | `/api/v1/app/plans` | | `{ plans: Plan[], active: Subscription[] }` |
| 9 | POST | `/api/v1/app/plans/{code}/activate` | `{}` | `{ subscription }` |
| 20 | GET | `/api/v1/app/orders/{id}/invoice.pdf` | Bearer header (never in the URL) | `application/pdf` |
| 14 | POST | `/api/v1/app/orders/{id}/addon` | `{ items: OrderLineInput[] }`, within 180 s while NEW/PREPARING | `{ order, addonTotal }` |
| 16 | POST | `/api/v1/app/orders/{id}/arrival-signal` | `{ signal: "FIVE_MINS_AWAY"\|"ARRIVED" }` | `{ ok, signal, signalledAtIst }` |
| 17 | GET / POST | `/api/v1/app/orders/{id}/chat` | `{ text }` (≤ 120) | `{ messages }` / `201 { message }` |
| 18 | GET / POST | `/api/v1/app/orders/{id}/support` | `{ orderLineId, issue: "MISSING"\|"SPILLED"\|"WRONG_ITEM"\|"COLD", note?, photoUrl? }`, ≤ 2 h after completion | `{ tickets }` / `201 { ticket }` |
| 7 | POST | `/api/v1/app/group-carts` | `{ storeCode, fulfillmentType, hostName, budgetPerPerson? }` | `201 { cart, memberId, memberSecret }` |
| 7 | GET | `/api/v1/app/group-carts/{code}` | `code` = `^[A-Z0-9]{6}$` | `{ cart }` |
| 7 | POST | `/api/v1/app/group-carts/{code}/join` | `{ name }` | `{ cart, memberId, memberSecret }` |
| 7 | PUT | `/api/v1/app/group-carts/{code}/members/{memberId}/items` | `{ memberSecret, items }` | `{ cart }` |
| 7 | POST | `/api/v1/app/group-carts/{code}/checkout` | `{ memberSecret, paymentMethod, addressId?, offerCode? }` (host only) | `{ order, split: { memberId, name, amount }[] }` |
| 15 | — | `<server>/track/{shareTrackToken}` | public browser page | HTML |

Optional fields added to existing shapes:

```ts
CustomerProfile += { walletBalance?, loyaltyTier?: "BRONZE"|"SILVER"|"GOLD", dietaryTags?,
  defaultSpiceLevel?, companyName?, gstin?, flashDropsOptIn? }   // also accepted by PATCH /me
StoreBranch     += { dineInEnabled?, openingHour?, closingHour? }
Category        += { nameTa? }
MenuItem        += { nameTa?, descriptionTa?, portionInfo?: { serves, grams? },
  macros?: { kcal, proteinG?, carbsG?, fatG? }, dietaryTags?: ("EGGLESS"|"JAIN"|"HIGH_PROTEIN"|"NUT_FREE")[],
  allergens?: ("NUTS"|"DAIRY"|"GLUTEN"|"EGG"|"SOY"|"ONION_GARLIC")[],
  memberTier?: "SILVER"|"GOLD" /* secret menu */, photoCount? }
CatalogResponse += { isStoreOpen?, opensAtIst?, activeFlashDrops?: FlashDrop[],
  daypartContext?: { daypart: "BREAKFAST"|"LUNCH"|"EVENING"|"DINNER"|"LATE_NIGHT", label, greeting?, categoryId? } }
FlashDrop { id, menuItemId, title, flashPrice, originalPrice, stockLeft, endsAtIst }
Address         += { gatePhotoUrl? }
FulfillmentType  = "DELIVERY" | "SELF_PICKUP" | "DINE_IN"   // DINE_IN pays PAY_AT_PICKUP, ₹0 fees

// /quote and /orders: only keys that differ from the defaults are sent
CheckoutExtras { tableNumber? /* ^[A-Za-z]?\d{1,3}$ */, cutleryRequested?, saucesOnSide?,
  extraDips? /* 0–6 */, useWallet?, useMealPackCredit?, recipient?: { name, phone },
  gift?: { hidePrices, note }, gstInvoice?: { companyName, gstin } }
QuoteResponse   += { walletApplied?, walletBalance?, passFreeDelivery?, mealPackCreditApplied?,
  mealPackDiscount?, mealsRemaining?, extraDipsFee?, amountPayable? }
CustomerOrder   += { tableNumber?, shareTrackToken?, sealVerified?, delayApologySentAt?,
  delayApologyCredit?, doorstepPhotoUrl?, arrivalSignal?, addonWindowEndsAtIst?,
  completedAtIst?, walletApplied?, isGift?, recipientName?, gstInvoice? }
RewardsSummary  += { tier?, tierProgress?: { current, next|null, ordersToNext, completedOrders },
  streak?: { count, target, windowDays, rewardPoints, windowEndsAtIst } }
```

The group `memberSecret` is held in memory only. It is never written to storage and is dropped
at sign-out. The same applies to recipient phones and GSTINs typed at checkout.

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
| `RIDER_LOCATION` (v4.0, designed) | `{ orderId, lat, lng, distanceKm, etaMins, updatedAtIst }` → live rider telemetry on the tracker (memory only) |
| `CHAT_MESSAGE` (v4.0, designed) | `{ orderId, message: ChatMessage }` → appended to the quick-chat thread |

v3.1 leaves the socket unchanged: its customer events are `NEW_ORDER`, `STATUS_UPDATED`,
`ORDER_PAID` and `ORDER_CANCELLED`. Status events also refresh the lock-screen progress
notification, one per order (`order-progress-<id>`), which is replaced in place and dismissed
on COMPLETED/CANCELLED.

Order events also refresh the notifications inbox.

When `order` is included it replaces the cached copy. Otherwise the status is applied to the
cached order. Status never moves backwards, except to `CANCELLED`.

## Errors

FastAPI-style `{ "detail": "…" }` (string or validation array). The app shows `detail` verbatim.
A `401` on any authenticated call triggers **one** shared `/auth/refresh`. If the refresh fails,
both tokens are wiped from secure storage and the app returns to guest mode.
