import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

/**
 * Phase X: the Bolt Scraper key is read from local.properties (git-ignored) and
 * injected as a BuildConfig field. It is never written into a Kotlin source file.
 *
 * A client-side key is extractable from any APK, so treat this key as
 * rate-limitable, never as a secret worth anything on its own. For production,
 * point BOLTSCRAPER_ENDPOINT at your own backend proxy and keep the key there.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun escapeForBuildConfig(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val boltScraperApiKey: String =
    escapeForBuildConfig((localProperties.getProperty("BOLTSCRAPER_API_KEY") ?: "").trim())

val boltScraperEndpoint: String = escapeForBuildConfig(
    (localProperties.getProperty("BOLTSCRAPER_ENDPOINT")
        ?: "https://boltscraper.com/api/v1/phone/validate").trim()
)

android {
    namespace = "com.quietshield.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.quietshield.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 2
        versionName = "1.1.0"

        // Empty string when no key is configured: the app then runs fully offline.
        buildConfigField("String", "BOLTSCRAPER_API_KEY", "\"$boltScraperApiKey\"")
        buildConfigField("String", "BOLTSCRAPER_ENDPOINT", "\"$boltScraperEndpoint\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Phase X: 30-day on-device cache for cloud lookups.
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Phase X: hard 1-second cap so slow data can never freeze an incoming call.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Local credit counter (each cloud lookup = 0.1 credit).
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
