# Client asset swap (white-label checklist)

Use this checklist once the client has signed off on their brand. Live store data from the backend (branch names,
coordinates, support phone/email, FSSAI licence, UPI payee, policy links) always wins in both apps. The files below
only hold **defaults and packaged assets**, so they are the only places to edit.

Keep every replacement asset at the same path, file name and pixel size so no build script has to change.

## 1. Brand defaults (one file per platform)

| Platform | File | What to change |
| --- | --- | --- |
| Android | `android-native/app/src/main/java/com/sandos/app/BrandConfig.kt` | `BRAND_NAME`, `FALLBACK_BRANCH_CODE/NAME/AREA`, `FALLBACK_BRANCH_LAT/LNG`, `BRANCH_ANCHORS`, `DEFAULT_UPI_VPA`, `FALLBACK_FSSAI_LICENSE`, `SUPPORT_EMAIL`, `PUBLIC_BACKEND_URL`, `WHATSAPP_SHARE_BASE`, `TILE_USER_AGENT_NAME` |
| iOS / Expo | `src/config/brand.ts` | `brandName`, `fallbackBranch` (code, name, area, point), `branchAnchors`, `support` (phone, email, WhatsApp base), `legalUrls`, `productionApiUrl`, `riderName`, `comboName` |

The fallback coordinates must match the backend's `BRANCH_FALLBACK_LAT/LNG`. Riders, ETAs and the route proxy all
start from that point, so the app's kitchen pin and the map picker's default centre must start there too.

## 2. App identity and store listing

| Platform | File | What to change |
| --- | --- | --- |
| Android | `android-native/app/src/main/res/values/strings.xml` | `app_name`, `widget_description`, shortcut labels |
| Android | `android-native/app/build.gradle.kts` | `applicationId`, release `DEFAULT_API_URL`, `versionCode` / `versionName` |
| iOS / Expo | `app.json` | `name`, `slug`, `scheme`, `ios.bundleIdentifier`, `android.package`, `associatedDomains`, intent filter host, `backgroundColor` |
| iOS / Expo | `app.config.ts` | `name` / `slug` fallbacks, `extra.productionApiUrl`, every `NS…UsageDescription` permission string (they name the brand) |

## 3. App icons

| Platform | File(s) |
| --- | --- |
| Android | `android-native/app/src/main/res/drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `android-native/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` (adaptive icon; background colour in `values/colors.xml`) |
| Android | `android-native/app/src/main/res/drawable/ic_stat_sandos.xml` (notification small icon, white on transparent) |
| iOS / Expo | `assets/icon.png` (1024 × 1024, no transparency), `assets/favicon.png` |
| Expo Android build | `assets/android-icon-foreground.png`, `assets/android-icon-background.png`, `assets/android-icon-monochrome.png` |

## 4. Splash screens

| Platform | File(s) |
| --- | --- |
| Android | `android-native/app/src/main/res/drawable/splash.xml`, `drawable/ic_splash_mark.xml`; Android 12+ splash colours in `values-v31/themes.xml` (`windowSplashScreenBackground`, `windowSplashScreenIconBackgroundColor`) |
| iOS / Expo | `assets/splash-icon.png` and the splash plugin settings in `app.json` |

## 5. Colours

| Platform | File |
| --- | --- |
| Android | `android-native/app/src/main/res/values/colors.xml`, `values-night/` (launcher and splash colours); in-app palette in `ui/theme/Theme.kt` |
| iOS / Expo | `src/theme/tokens.ts` / `ThemeProvider` palette |

## 6. Secrets (never committed)

These stay out of git. Hand them over through the CI secret store or the build machine:

- `android-native/local.properties`: `GOOGLE_MAPS_API_KEY`
- `android-native/keystore.properties` and the release keystore
- `.env` (Expo): `GOOGLE_MAPS_API_KEY`
- GitHub Actions secret `GOOGLE_MAPS_API_KEY`: the CI APK job writes it into `local.properties` only when it is set

## 7. After swapping

1. Android (`android-native/`): `./gradlew testDebugUnitTest lintDebug assembleDebug`. `ColdStartAndBrandTest` pins
   the defaults, so update its expected values to the client's values.
2. iOS (repository root): `npx tsc --noEmit`, `npx jest --ci`, `npx expo config --type public`. Update the expected
   values in `__tests__/v370.coldStart.test.tsx` in the same way.
3. Check the Tamil (த) copy for the old brand name: `i18n/Strings*.kt` and `src/i18n/strings*.ts`.
