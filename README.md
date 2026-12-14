# Sandos

Order direct from your neighbourhood Sandos kitchen: ₹0 platform fee, live kitchen prices,
app-exclusive offers and KDS-synced live order tracking.

`sandos-app` · package `com.sandos.app` · React Native + Expo SDK 58 · TypeScript (strict) · Expo Router

## One branch, two apps

`main` is the only branch. It holds both customer apps side by side, at the same version (v3.4.0, build 32):

| Path | App | Build |
| --- | --- | --- |
| `/` (repository root) | Expo / React Native app: the iOS app (and cross-platform) | `npx expo start`, EAS cloud builds (`eas build -p ios`) |
| `android-native/` | Native Android app in Kotlin + Jetpack Compose: the Android APK | Open `android-native/` in Android Studio, or `./gradlew assembleDebug` inside it |

The two toolchains never see each other: TypeScript, Jest and Metro skip `android-native/`, `.easignore` keeps it
out of EAS uploads, and Expo's own generated `/android` (prebuild) never collides with `/android-native`.
Secrets stay local: `.env`, `android-native/local.properties` and `android-native/keystore.properties` are
gitignored. `.github/workflows/mobile-ci.yml` checks both apps on every push and pull request to `main`:
Gradle unit tests, lint and a debug APK on JDK 21, and `tsc`, Jest and the public Expo config on Node LTS.

**Live tracker (v3.4.0, both apps).** A hero map with a pulsing LIVE ETA pill (`Arriving in X mins · Y.Z km`,
then `Arriving soon` under 300 m and `Rider at your door` under 60 m), a scooter that glides between rider
GPS fixes along the road and turns with it, the road split into a dimmed covered trail and a bright road ahead,
radar halos, and a camera that follows the ride until you drag or zoom (tap Recenter to resume). Rider fixes
come from the `/ws/app` `RIDER_LOCATION` frame at once, with a ~3 s poll as the fallback while the order is out
for delivery. The hidden server dialog (tap the version five times) has **Preview simulated rider motion**,
off by default, to try it without the Rider app.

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

### New in v1.1

- **Live media sync.** Every dish, upsell, favourite and order-history image goes through
  `resolveMediaUrl()` (`src/lib/media.ts`). Relative backend paths such as `/uploads/...` are joined
  to the active server URL. Empty or unsafe URLs fall back to the editorial placeholder.
- **Push notifications and inbox.** After OTP login the app asks once, politely, for notification
  permission. The Expo push token is synced with `PATCH /api/v1/app/me` and released at sign-out.
  Foreground pushes show an in-app banner. Tapping a push opens `/tracker/[orderId]`. A bell with
  an unread dot in the Home header opens the inbox, which has Today / Earlier groups and *Mark all
  read*.
- **Live Kitchen Pulse.** The Home header and branch sheet show the live kitchen load:
  `Kitchen Fast · ~18 mins`, `Steady Rush · ~26 mins` or `Peak Kitchen · ~35 mins`. ETAs come
  from the store's live pickup and delivery estimates.
- **Serviceability.** Addresses are checked with `POST /api/v1/app/serviceability` when they are
  picked or saved, and again before a delivery checkout. If the branch cannot deliver there, an
  inline notice offers *Switch to Express Self-Pickup*.
- **Delivery handoff.** While a delivery order is out for delivery, the tracker shows a rider
  card with a *Call* action and a 4-digit handoff PIN in tabular monospace.
- **Reply from Sandos.** Completed orders show the merchant's reply under your review.
- **Smart upsells.** A *Complete Your Meal* rail sits under the free-delivery bar. It uses
  `POST /api/v1/app/upsells` with a 400 ms debounce. One-tap `+ ADD` gives haptic feedback and
  re-quotes the bill.
- **Rewards ledger.** `/rewards` shows your points balance (₹1 = 1 pt) and your referral code with
  Copy / Share. Eligible accounts can apply a friend's code. The signed ledger covers EARN,
  REDEEM, CANCEL_REVERSAL, REFERRAL_BONUS and ADMIN_ADJUST, with a running balance.

### New in v2.0: the flagship direct-ordering suite

**Home and discovery** (progressive disclosure: compact pills, horizontal strips, bottom sheets)

1. **Daypart hero.** The greeting and a category shortcut follow `catalog.daypartContext`, or the
   IST clock on older servers.
2. **Kitchen closed.** "Kitchen opens at 11 AM — Pre-Order Now" pre-selects the first slot after
   opening.
3. **Delivery · Pickup · Dine-In.** Dine-In opens a sheet with *Scan Table QR* (expo-camera,
   loaded lazily) and manual table entry. Delivery and packaging show ₹0, and payment is at the
   table.
4. **Kitchen Flash Drops.** "Only 2 left · 34:12 left", with a ticking countdown and one-tap add
   capped by `remainingQty`. The drop rides to `/quote` as `flashDropId`.
5. **My Usual.** Saved creations replay your exact options. The dish sheet has a *Save as My
   Usual* toggle.
6. **Dietary Passport.** The nine server diet tags (Eggless, Jain, High-Protein, Nut-Free, Vegan,
   Gluten-Free, Dairy-Free, Low-Carb, Veg-Only), portion text and kcal/protein pills, allergen
   warnings, a default spice level and the dish's verified photos.

**Checkout and ordering**

7. **Group orders.** An `SND-XXXXXX` code with Share, join by name, live updates over
   `/ws/group/{code}`, a per-person budget bar, picks grouped by person, per-line edit keys,
   host-only checkout, and the server's per-person split to share on WhatsApp/UPI.
8. **Cutlery, sauce on the side and named dips** (up to 5). Cutlery is off by default (eco).
9. **Sandos Wallet split, Pass free delivery and Lunch Pack meal credits,** all confirmed by
   `/quote`.
10. **Ordering for someone else.** The rider calls the recipient.
11. **Smart addresses.** *Use Current GPS Location* drops a pin and runs a live zone check.
    Rider presets (Leave at Security, Leave at Door, Don't Ring Bell, Call on Arrival, Hand it
    to Me, Pet at Home) are saved on the address, plus a gate photo.
12. **Wallet screen.** Balance plus a signed ledger of refunds, apology credits and payments.
13. **Gift mode.** Hide prices and add a gift note.

**After the order is placed**

14. **"Forgot Something?"** For the first 180 s, add items with ₹0 extra delivery.
15. **Tracker trust.** Share-link tracking, a tamper-seal badge, the live rider position and
    ETA, a doorstep photo and the delay-apology wallet credit.
16. **Pickup arrival.** "I'm 5 mins away" and "I'm here" alerts for the counter.
17. **Quick chat** with the kitchen and rider: presets plus short custom messages.
18. **Self-service help.** Within 2 h of completion: pick a dish or "Whole order", pick the
    issue (Missing, Spilled, Wrong Item, Cold, Other), add an optional photo and follow the
    resolution. Ratings gain per-dish thumbs, private tags and a photo.
19. **Sandos Pass and 5-Meal Office Packs** with one-tap activation, plus a lock-screen order
    progress notification.
20. **GST PDF** (and an amount-free gift receipt for gift orders) download and share,
    authenticated with a header and never a token in the URL.

**Loyalty and language**

21. **Tier ladder** (Bronze → Silver → Gold) and a **Craving Streak** ("2/3 orders in 14 days →
    Free 75 pts"). Voice search sits in `/search`.
22. **Secret menu.** Silver and Gold dishes. Bronze sees "Unlock at Silver Tier — 2 more orders".
23. **Corporate GST invoice,** pre-filled from the passport's company name and GSTIN.
24. **English | தமிழ்.** A pill in the Home header and in Profile. Tamil prefers
    `nameTa`/`descriptionTa` and falls back to English. Tamil glyphs render with the system
    font, because Plus Jakarta Sans has no Tamil.

**Backend compatibility.** v3.1 and v4.0 are both verified key for key against
`sandos-backend` `11429a2`. The app opts into v4.0 with `?apiVersion=4` on `/catalog`,
`apiVersion: 4` on `/quote` and `/orders`, and `pushPayloadVersion: 2` on `PATCH /me`; v3.x
servers ignore all three. Every v3.1 and v4.0 route is optional: if a backend answers `404`,
`405` or `501`, the matching feature hides itself and the rest of the app keeps working. See
[`docs/API_CONTRACT.md`](docs/API_CONTRACT.md).

**Native capabilities stay Expo Go safe.** Camera, location, image picker, speech recognition,
file download and sharing all load lazily through `src/lib/native.ts`. In Expo Go, on
simulators and in Jest, each one reports itself unavailable and the UI offers a manual fallback:
type the table number, type the address, or type the search.

## Getting started

```bash
npm install
npm start            # Expo dev server (use a development build or Expo Go)
npm run android      # open on an Android device/emulator
npm run ios          # open on an iOS simulator (macOS)
```

The app talks to `sandos-backend` v3.0 / v3.1 / v4.0 (verified against `11429a2`):

- **Development builds** default to `http://192.168.1.6:8000`.
- **Release builds** use `expo.extra.productionApiUrl` in `app.json`.
- **On device:** open **Profile**, tap the version label 5 times, and set a server URL. Only
  `http://` / `https://` with a valid host is accepted. Changing the host wipes stored tokens
  and signs you out.

> Android release builds block cleartext HTTP. Use an `https://` backend for release APKs.

### Push notifications

- `expo-notifications` loads lazily, and **Expo Go, web and simulators do not use it at all**, so
  the app never crashes at launch when push credentials are missing.
- Real Expo push tokens need a development or production build on a physical device, plus an EAS
  project id at `expo.extra.eas.projectId` (`eas init` adds it). Without one, push is a silent no-op.
- Android notifications use the `orders` channel, with an Ember accent colour.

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
  notifications.tsx  rewards.tsx  wallet.tsx  pass.tsx  passport.tsx  group/[code].tsx
src/
  api/                     types.ts (v3.0 + v3.1 + v4.0 contract, verified against 11429a2), client.ts (fetch + single-flight refresh),
                           endpoints.ts, socket.ts (/ws/app + /ws/group/{code}), queryClient.ts
  auth/                    tokenStorage.ts (expo-secure-store only), session events
  config/serverUrl.ts      strict URL validation, host-change token wipe
  domain/                  pure logic: cart caps, pricing, availability, offers, combos,
                           quote → bill mapping, tracker steps, reorder, schedule,
                           kitchen pulse, delivery handoff, notifications, rewards, upsells,
                           daypart, flash drops, passport, tiers, group carts, checkout extras,
                           table QR, order extras, wallet, live progress, saved creations
  i18n/                    English + Tamil dictionaries, `useT`, `localName`
  lib/                     media.ts (image URL resolver), notifications.ts (push), log.ts,
                           native.ts (lazy modules), location, photos, voice, invoice, liveProgress
  store/                   zustand: cart, prefs, passport (persisted); session, toast, live,
                           checkoutExtras, group seat (memory only)
  hooks/                   React Query hooks, catalog cache, live orders, cart actions
  theme/                   tokens.ts (colour, spacing, radius, type, motion), ThemeProvider
  components/              ui/ primitives, menu/, cart/, checkout/, tracker/, orders/, kitchen/,
                           notifications/, home/, dinein/, address/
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
- A redacting logger strips JWTs, OTPs, delivery PINs, Expo push tokens and phone numbers, and prints nothing in release builds or
  tests.
- `android.allowBackup = false`.
- Group-cart member secrets, recipient phones and checkout GSTINs live in memory only. They are
  never written to AsyncStorage and are cleared at sign-out together with the wallet, plans,
  chat, support and group queries.
- Photos are uploaded as JPEG at 0.6 quality with **no EXIF**, so no location leaves the phone
  inside the image. Only `http(s)`, `/uploads/...` and inline image URLs are ever rendered.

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
- v1.1: the media URL resolver, kitchen pulse tiers and ETAs, serviceability fallback,
  delivery-handoff visibility and PIN, push routing and Expo Go safety, inbox grouping and
  mark-all-read, upsell filtering and one-tap add, referral validation, copy and share, and
  ledger signs
- v2.0: all 24 flagship features, as pure domain rules (`v20.domain.test.ts`) and rendered
  screens hitting the exact request bodies (`v20.screens.test.tsx`), plus the v3.1 graceful
  degradation and no-persistence guardrails
- v4.0 wire contract (`v40.contract.test.ts`): `?apiVersion=4`, `apiVersion: 4`,
  `pushPayloadVersion: 2`, the multipart `file` upload, the group-cart `X-Edit-Key` delete and
  the token-free `/ws/group/{code}` socket

194 tests in 10 suites.
