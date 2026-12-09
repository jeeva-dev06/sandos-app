# Sandos

Order direct from your neighbourhood Sandos kitchen: ₹0 platform fee, live kitchen prices,
app-exclusive offers and KDS-synced live order tracking.

`sandos-app` · package `com.sandos.app` · React Native + Expo SDK 58 · TypeScript (strict) · Expo Router

---

## Highlights

- **Browse first, sign in later.** Guests see the full menu and offers and can build a cart. OTP
  login opens only at checkout, favourites or profile.
- **Instant cold start.** The last catalog is read from AsyncStorage during the splash screen, so
  Home renders with no blank flash. It is then revalidated silently with `If-None-Match` / `ETag`.
- **Live kitchen state.** Stock badges (`Only 3 left`, `Sold Out`) and IST dayparting
  (`Available at 5 PM`). The ADD stepper is capped by live stock and the server limit of 50,
  across modifier variants and combos.
- **Tag This Item.** A KOT label (`For Mom`, `Less Spicy`, `No Onion`, or custom text) goes to the
  kitchen ticket as `itemTag`.
- **Smart Combo Builder.** Main + Side + Beverage saves `min(₹65, 25%)`, with a live progress prompt.
- **Server-authoritative checkout.** Every rupee on the bill comes from `/api/v1/app/quote`:
  item total, combo/promo/rewards savings, delivery (shown as struck-through `FREE` once unlocked),
  packaging, CGST 2.5% + SGST 2.5% and the grand total. The free-delivery progress bar and the
  savings card ("You save ₹XX vs. aggregator apps") also come from the quote.
- **Coupon wallet.** Shows eligible `ALL` + `APP EXCLUSIVE` promos, locked promos with the server's
  exact reason, and manual code entry.
- **Idempotent ordering.** A UUID `clientOrderId` is reused across retries and double taps. It
  rotates only when the cart changes.
- **Live tracker over `/ws/app`.** Timeline for delivery or self-pickup, a prominent `#S-001`
  counter token, self-cancel only while the order is `NEW`, a rating sheet after delivery, and a
  GST receipt.

## Getting started

```bash
npm install
npm start            # Expo dev server (use a development build or Expo Go)
npm run android      # open on an Android device/emulator
npm run ios          # open on an iOS simulator (macOS)
```

The app talks to `sandos-backend` v3.0:

- **Development builds** default to `http://192.168.1.6:8000`.
- **Release builds** use `expo.extra.productionApiUrl` in `app.json`.
- **On device:** open **Profile**, tap the version label 5 times, and set a server URL. Only
  `http://` / `https://` with a valid host is accepted. Changing the host wipes stored tokens
  and signs you out.

> Android release builds block cleartext HTTP. Use an `https://` backend for release APKs.

## Scripts

| Command | What it does |
| --- | --- |
| `npm run typecheck` | `tsc --noEmit` (strict, `noUncheckedIndexedAccess`) |
| `npm test` | Jest unit + component tests |
| `npm run test:ci` | Jest in CI mode, single process |
| `npm run export:android` | Production Android JS bundle (`expo export --platform android`) |

## Project structure

```
app/                       File-based routes (Expo Router)
  (tabs)/                  index · orders · favorites · profile (custom tab bar + docked cart pill)
  search.tsx  checkout.tsx  addresses.tsx  auth.tsx (modal)  tracker/[id].tsx
src/
  api/                     types.ts (locked v3.0 contract), client.ts (fetch + single-flight refresh),
                           endpoints.ts, socket.ts (/ws/app), queryClient.ts
  auth/                    tokenStorage.ts (expo-secure-store only), session events
  config/serverUrl.ts      strict URL validation, host-change token wipe
  domain/                  pure logic: cart caps, pricing, availability, offers, combos,
                           quote → bill mapping, tracker steps, reorder, schedule
  store/                   zustand: cart (persisted), prefs (persisted), session, toast, live
  hooks/                   React Query hooks, catalog cache, live orders, cart actions
  theme/                   tokens.ts (colour, spacing, radius, type, motion), ThemeProvider
  components/              ui/ primitives, menu/, cart/, tracker/, orders/
  screens/                 screen implementations rendered by app/ routes
__tests__/                 Jest suites + fixtures
docs/API_CONTRACT.md       backend contract summary
```

## Design system

Tokens live in `src/theme/tokens.ts`.

- **Light:** Warm Alabaster canvas `#FAF8F5`, white cards, `#ECE8E1` hairlines, soft warm shadows.
- **Dark:** Espresso `#121110`, cards `#1C1A18`, hairlines `#2C2926`, text `#F7F4EF`.
- **Brand:** Ember `#E8501A` (pressed `#C94112`) with a Peach `#FFF2EC` tint.
- **Semantic:** FSSAI veg `#168A4B`, non-veg `#C92A2A`, amber `#D97706`, ink `#141413`, stone `#6B6862`.
- **Type:** Plus Jakarta Sans. Every price, counter and timer uses `tabular-nums`.
- **Layout:** 8pt spacing grid, 16/20 px radii, tap targets of at least 48 px, safe-area aware.
- **Motion:** shimmer skeletons instead of spinners, spring-animated sheets, stepper and cart pill,
  and haptic feedback on every meaningful tap.

## Security (OWASP MASVS)

- Access and refresh tokens are stored **only** in `expo-secure-store`
  (`WHEN_UNLOCKED_THIS_DEVICE_ONLY`), never in AsyncStorage.
- Single-flight silent refresh: concurrent `401`s share one `/auth/refresh`. A failed refresh wipes
  secure storage and returns the app to guest mode.
- Logout calls `/auth/logout`, then always wipes secure storage, even when offline.
- Server URL changes are strictly validated. A host change wipes credentials, so tokens are never
  sent to another server.
- The WebSocket authenticates with an upgrade header plus an `AUTH` frame. The JWT is never put
  in the URL.
- A redacting logger strips JWTs, OTPs and phone numbers, and prints nothing in release builds or
  tests.
- `android.allowBackup = false`.

## Testing

Jest uses `jest-expo` and React Native Testing Library v14. Native modules (secure store, haptics,
crypto, image, reanimated, safe-area, router) have deterministic mocks in `jest/setup.js`. Any
`console.warn` / `console.error` fails the test.

Coverage includes:

- the API contract and quote mapping
- cart stock caps across modifiers and combos, the max quantity of 50, KOT tags and idempotent
  `clientOrderId`
- single-flight refresh, secure-storage wipes and the URL validator
- WebSocket auth, ping and backoff
- tracker flows (delivery vs pickup, cancel only while `NEW`, cancelled banner, live updates)
- smoke renders of Home, Checkout, Auth and Profile
