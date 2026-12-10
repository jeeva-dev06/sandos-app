# Sandos Customer

Native Android ordering app (`com.sandos.app`, v2.1.0) in Kotlin and Jetpack Compose, with English and Tamil.

## Run

Open this folder in Android Studio and press **Run**. `local.properties` must point at the Android SDK, for example `sdk.dir=C\:\\Android\\Sdk`.

The app talks to `http://192.168.1.6:8000` by default. To use another server, open **Profile** and tap the version number five times.

## Build and test

```powershell
$env:ANDROID_HOME = "C:\Android\Sdk"
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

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
