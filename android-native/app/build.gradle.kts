import java.io.FileInputStream
import java.util.Properties

// Google Maps key: root local.properties (gitignored) first, then the environment. Never committed.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) FileInputStream(file).use { load(it) }
}

// A value pasted with wrapping quotes, or with stray whitespace, would otherwise reach the manifest as an
// invalid key and leave the Google map blank. Keys are plain [A-Za-z0-9_-], so anything else is dropped.
fun secret(vararg names: String): String = names.firstNotNullOfOrNull { name ->
    (localProperties.getProperty(name) ?: System.getenv(name))
        ?.trim()?.trim('"', '\'')?.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        ?.takeIf { it.isNotEmpty() }
} ?: ""

val googleMapsApiKey = secret("GOOGLE_MAPS_API_KEY", "MAPS_API_KEY")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.sandos.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sandos.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 32
        versionName = "3.4.0"
        buildConfigField("String", "DEFAULT_API_URL", "\"http://192.168.1.6:8000\"")
        // Blank without a key: the tracker then keeps the OpenStreetMap preview and no Google map is created.
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"$googleMapsApiKey\"")
        manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = googleMapsApiKey
    }

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    if (keystorePropertiesFile.exists()) {
        val keystore = Properties().apply { FileInputStream(keystorePropertiesFile).use { load(it) } }
        signingConfigs {
            create("release") {
                keyAlias = keystore["keyAlias"] as String
                keyPassword = keystore["keyPassword"] as String
                storeFile = file(keystore["storeFile"] as String)
                storePassword = keystore["storePassword"] as String
            }
        }
    }

    buildTypes {
        release {
            // Without keystore.properties the release build is signed with the debug key so Run still works.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            buildConfigField("String", "DEFAULT_API_URL", "\"https://sandos-backend.onrender.com\"")
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // Robolectric renders Compose screens on the JVM for the layout / overlap and journey suites.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.maps.compose)
    implementation(libs.razorpay.checkout)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.credentials)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
