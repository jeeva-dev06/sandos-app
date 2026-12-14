# Sandos Customer

Native Android ordering app (`com.sandos.app`, v3.4.0) in Kotlin and Jetpack Compose, with English and Tamil.

## Run

Open this folder in Android Studio and press **Run**. `local.properties` must point at the Android SDK, for example `sdk.dir=C\:\\Android\\Sdk`.

Debug builds talk to `http://192.168.1.6:8000`; release builds talk to the live server, `https://sandos-backend.onrender.com`. To use another server, open **Profile** and tap the version number five times.

### Google Maps key

The native Google map (tracker and address picker) needs a Maps SDK for Android key. Add it to the root `local.properties`, which is gitignored, or set it as an environment variable:

```properties
GOOGLE_MAPS_API_KEY=your-android-maps-key
```

`MAPS_API_KEY` is read as a fallback name. Never commit the key. Without one the build still works: the tracker shows the OpenStreetMap preview and the address picker offers search only. Route, address and place look-ups always go through the backend's `/api/v1/maps` proxy, so the server's own Google key never reaches the phone.

### Online payment

UPI and card payments use Razorpay Checkout. The app holds no Razorpay key or secret: it reads the key id from `POST /api/v1/payments/razorpay/create-order`, and an order counts as paid only after `POST /api/v1/payments/razorpay/verify` succeeds. A "Test mode" badge shows at checkout while the server uses a `rzp_test_` key.

## Build and test

```powershell
$env:ANDROID_HOME = "C:\Android\Sdk"
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

On Linux or macOS:

```bash
export ANDROID_HOME=$HOME/Android/Sdk
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Android lint in AGP 8.7 cannot read the JDK 25 version string. If `lintDebug` fails with a bare `25.0.x` message, run Gradle on JDK 17 or 21 for that command.

Release builds are signed with the debug key unless a `keystore.properties` file is present (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Use your own key before publishing.

## Layout

| Package | Contents |
|---|---|
| `data` | API models, networking, token refresh, live sockets, storage |
| `domain` | Cart, menu, checkout, tax and deep-link rules |
| `state` | View models |
| `ui` | Theme, components, screens and navigation |
| `i18n` | English and Tamil strings |

The JSON files in `app/src/test/resources` are sample server responses used by the parsing tests.
