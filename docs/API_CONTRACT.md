# Sandos backend v3.0 + v3.1 — client contract

The single source of truth in code is [`src/api/types.ts`](../src/api/types.ts). This page
summarises it for humans. All JSON is **camelCase** (the server also accepts snake_case on
input). All money values are rupees (numbers, up to 2 decimals). All `…AtIst` timestamps are
ISO-8601 in Asia/Kolkata (`+05:30`).

**Verification status.** Sections 1–3 and 5 were checked field by field against
`sandos-backend` v3.0 (`routers/customer_app.py`, `routers/customer_auth.py`, `routers/ws.py`,
`schemas/app.py`, `services/app_orders.py`, `services/catalog.py`, `services/billing.py`).
Section 4 (v3.1 engagement) follows the same conventions but was **not** present in that
source; every v3.1 route is optional for the app (a `404`/`405`/`501` hides the feature).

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
| POST | `/api/v1/app/orders/{orderId}/review` | `{ foodRating, deliveryRating?, tags?, comment? }` — COMPLETED only, once | `201 { review }` |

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
  merchantReply? /* v3.1 */, merchantReplyAtIst? /* v3.1 */ }

UsualItem { menuItemId, name, price, imageUrl?, isAvailable, timesOrdered, lastOrderedAtIst? }
```

Reorder maps a past line's recorded option names (flavour, spice / ice / sweetness, add-ons)
back onto the live catalog's option ids by name, and skips options that no longer exist.

`clientOrderId` is a UUID v4 idempotency key. The app reuses it for every retry of the same
cart and only rotates it when the cart, coupon or rewards choice changes.

`scheduledFor` is `null` for ASAP or an ISO-8601 timestamp with `+05:30` (ASAP / +30 / +45 / +60 min).

## 4. v3.1 engagement (optional routes)

| Method | Path | Body / query | Response |
| --- | --- | --- | --- |
| POST | `/api/v1/app/serviceability` (optional Bearer) | `{ storeCode, pincode, lat?, lng? }` | `ServiceabilityResult` |
| POST | `/api/v1/app/upsells` (optional Bearer) | `{ storeCode, fulfillmentType, items: OrderLineInput[] }` | `{ items: UpsellItem[] }` |
| GET | `/api/v1/app/notifications?limit=50&offset=0` | | `{ notifications: CustomerNotification[], unreadCount }` |
| POST | `/api/v1/app/notifications/read-all` | `{}` | `{ ok, unreadCount: 0 }` |
| GET | `/api/v1/app/rewards?limit=50` | | `RewardsSummary` |
| POST | `/api/v1/app/referrals/apply` | `{ code }` — `^SANDOS-[A-Z0-9]{6}$` | `{ ok, message, rewards? }` |

```ts
ServiceabilityResult { serviceable, storeCode, pincode, reason?, distanceKm?,
  estimatedDeliveryMins?, pickupAvailable }

UpsellItem { menuItemId, name, price, imageUrl?, isVeg,
  highlight: "UNLOCKS_FREE_DELIVERY"|"PAIRS_WELL"|"BESTSELLER"|"APP_EXCLUSIVE", highlightLabel? }

CustomerNotification { id, kind: "ORDER_STATUS"|"OFFER"|"REWARDS"|"SYSTEM", title, body,
  orderId?, isRead, createdAtIst }

RewardsSummary { pointsBalance, pointValueInr /* 1 → "₹1 = 1 pt" */, referralCode,
  referralCount, referralBonusPoints /* 50 */, canApplyReferral, appliedReferralCode?,
  transactions: LoyaltyTransaction[] }
LoyaltyTransaction { id, kind: "EARN"|"REDEEM"|"CANCEL_REVERSAL"|"REFERRAL_BONUS"|"ADMIN_ADJUST",
  points /* signed */, balanceAfter, note, orderId?, createdAtIst }
```

How the app uses them:

- **Kitchen pulse.** `/stores` is polled every 60 s. `LOW` → green "Kitchen Fast · ~N mins",
  `MODERATE` → amber "Steady Rush", `BUSY` → ember "Peak Kitchen". `N` is the live ETA for
  the chosen mode, falling back to `estimatedDeliveryMins`. With no `liveKitchenLoad` there
  is no pill and no invented countdown.
- **Serviceability** is checked when an address is picked (branch sheet), after an address is
  saved, and again right before a `DELIVERY` order is submitted. Results are cached for 5 min.
  When `serviceable === false` the app explains why and offers a 1-tap switch to Self-Pickup.
  An unknown result (`null`, network error) never blocks an order.
- **Upsells** are re-requested, debounced by 400 ms, whenever cart lines or the fulfilment
  mode change. Dishes already in the cart, not orderable right now, or with required options
  are hidden. `+ ADD` changes the cart, which re-keys `/quote`, so totals refresh at once.
- **Delivery handoff.** The rider card (name, defaulting to "Sandos Delivery Partner", and a
  `tel:` Call button when a valid phone is present) and the 4-digit PIN appear only for
  `fulfillmentType === "DELIVERY"` while `status === "OUT_FOR_DELIVERY"`. The
  "Reply from Sandos" note appears on `COMPLETED` orders whose `review.merchantReply` is set.

### Push notifications

- After an OTP sign-in the app asks for notification permission **once**, without blocking the
  UI, 1.2 s after sign-in. It never asks on cold start.
- On a physical device whose build has an EAS project id (`expo.extra.eas.projectId`), the Expo
  push token is sent with `PATCH /api/v1/app/me { pushToken }`, but only when it changed. At
  sign-out it is cleared with `{ pushToken: "" }`.
- Expected push `data`: `{ kind?: "ORDER_STATUS"|…, orderId?: number|string, status? }`. A tap
  (including the one that cold-starts the app) opens `/tracker/{orderId}`. A push that arrives
  in the foreground shows the app's own subtle top banner instead of the OS banner.
- In Expo Go, on web, and when no project id is set, push registration is skipped and nothing
  crashes. `expo-notifications` is not even loaded inside Expo Go.

## 5. Live tracking WebSocket — `/ws/app`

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

Order events also refresh the notifications inbox.

When `order` is included it replaces the cached copy. Otherwise the status is applied to the
cached order. Status never moves backwards, except to `CANCELLED`.

## Errors

FastAPI-style `{ "detail": "…" }` (string or validation array). The app shows `detail` verbatim.
A `401` on any authenticated call triggers **one** shared `/auth/refresh`. If the refresh fails,
both tokens are wiped from secure storage and the app returns to guest mode.
