# Sandos backend v3.0 — client contract

The single source of truth in code is [`src/api/types.ts`](../src/api/types.ts). This page
summarises it for humans. All JSON is **camelCase**. All money values are rupees (numbers,
up to 2 decimals). All `…Ist` timestamps are Asia/Kolkata (`+05:30`).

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
  isAcceptingOnlineOrders }

CatalogResponse { store, categories: Category[], items: MenuItem[], offers: Offer[],
  catalogVersion, serverDateIst, serverTimeIst }

Category { id, name, displayOrder, availableFromHour?, availableToHour? }

MenuItem { id, categoryId, name, description, price, discountPercent, isVeg, isAvailable,
  isBestseller, spiceLevel?: "MILD"|"MEDIUM"|"SPICY"|null, prepTimeMins, stockCount?,
  imageUrl?, ratingAvg?, ratingCount, availableFromHour?, availableToHour?,
  modifierGroups: ModifierGroup[] }

ModifierGroup { id, name, isRequired, minSelect, maxSelect, options: ModifierOption[] }
ModifierOption { id, name, priceDelta, isAvailable }

Offer { id, code, title, description, channel: "ALL"|"APP", discountType: "PERCENT"|"FLAT",
  discountValue, minOrderAmount, maxDiscount?, applicableCategoryId?, happyHourStart?,
  happyHourEnd?, isActive }
```

Quote request / response:

```ts
QuoteRequest { storeCode, fulfillmentType: "DELIVERY"|"SELF_PICKUP",
  items: OrderLineInput[], offerCode?, redeemPoints? }

OrderLineInput { menuItemId?, quantity, modifiers?: SelectedModifier[], isCombo?,
  comboItems?: ComboComponentInput[], itemTag? }
SelectedModifier { groupId, optionId }
ComboComponentInput { menuItemId, quantity?, modifiers? }

QuoteResponse { subtotal, comboDiscount, offerDiscount, loyaltyDiscount, deliveryFee,
  packagingFee, taxableAmount, cgst, sgst, grandTotal, freeDeliveryGap,
  directSavingsVsAggregator, appliedOfferCode?, offerEligibility: OfferEligibility[] }
OfferEligibility { code, eligible, reason?, estimatedDiscount }
```

`itemTag` is the customer's KOT label (e.g. "For Mom", "No Onion") printed on the kitchen ticket.

## 3. Authenticated customer routes (Bearer `accessToken`)

| Method | Path | Body / query | Response |
| --- | --- | --- | --- |
| GET / PATCH | `/api/v1/app/me` | `{ name?, email?, pushToken? }` | `CustomerProfile` (or `{ customer }`) |
| GET | `/api/v1/app/addresses` | | `{ addresses: Address[] }` |
| POST | `/api/v1/app/addresses` | `AddressInput` | `{ address }` |
| PATCH | `/api/v1/app/addresses/{id}` | partial `AddressInput` | `{ address }` |
| DELETE | `/api/v1/app/addresses/{id}` | | `{ ok }` |
| GET / POST / DELETE | `/api/v1/app/favorites` | `{ menuItemIds }` | `{ menuItemIds }` |
| POST | `/api/v1/app/orders` | `PlaceOrderBody` | `{ order: CustomerOrder }` |
| GET | `/api/v1/app/orders?limit=20&offset=0` | | `{ orders, yourUsual: UsualItem[] }` |
| GET | `/api/v1/app/orders/{orderId}` | | `{ order }` |
| POST | `/api/v1/app/orders/{orderId}/cancel` | `{ reason? }` — only when `status === "NEW"` | `{ order }` |
| POST | `/api/v1/app/orders/{orderId}/review` | `{ foodRating, deliveryRating?, tags?, comment? }` | `{ review }` |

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
  hasReview, createdAtIst, updatedAtIst }

OrderLineSummary { menuItemId?, name, quantity, unitPrice, lineTotal, isVeg?,
  modifiers: { groupName, optionName, priceDelta }[], isCombo, comboItems?, itemTag? }

UsualItem { menuItemId, name, timesOrdered, lastOrderedAtIst? }
```

`clientOrderId` is a UUID v4 idempotency key. The app reuses it for every retry of the same
cart and only rotates it when the cart, coupon or rewards choice changes.

`scheduledFor` is `null` for ASAP or an ISO-8601 timestamp with `+05:30` (ASAP / +30 / +45 / +60 min).

## 4. Live tracking WebSocket — `/ws/app`

- URL: `ws(s)://<host>/ws/app`. **The token is never placed in the URL.**
- Auth: `Authorization: Bearer <accessToken>` upgrade header (React Native supports it), plus a
  first frame `{ "type": "AUTH", "token": "<accessToken>" }` on open.
- Keep-alive: `{ "type": "PING" }` every 20 s.
- Reconnect: exponential backoff 1 s → 2 s → 4 s … capped at 30 s. After every reconnect the app
  re-fetches orders over HTTP to catch up. Close codes 4401 / 4403 / 1008 trigger a silent token
  refresh before reconnecting.

Server → client events:

| `event` | Payload |
| --- | --- |
| `STATUS_UPDATED` | `{ orderId, status, updatedAtIst?, order? }` |
| `ORDER_PAID` | `{ orderId, paymentStatus, order? }` |
| `ORDER_CANCELLED` | `{ orderId, reason?, order? }` |
| `NEW_ORDER` | `{ orderId, order? }` |
| `CATALOG_UPDATED` | `{ storeCode, catalogVersion? }` → catalog re-validated via ETag |

When `order` is included it replaces the cached copy. Otherwise the status is applied to the
cached order. Status never moves backwards, except to `CANCELLED`.

## Errors

FastAPI-style `{ "detail": "…" }` (string or validation array). The app shows `detail` verbatim.
A `401` on any authenticated call triggers **one** shared `/auth/refresh`. If the refresh fails,
both tokens are wiped from secure storage and the app returns to guest mode.
