import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val defaultSupabaseUrl = (localProps.getProperty("supabase.url") ?: "").trim().replace("\"", "\\\"")
val defaultSupabaseAnonKey = (localProps.getProperty("supabase.anonKey") ?: "").trim().replace("\"", "\\\"")
val googleWebClientId = (localProps.getProperty("google.webClientId") ?: "").trim().replace("\"", "\\\"")

val signingProps = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val relStorePath = signingProps.getProperty("storeFile") ?: System.getenv("SIGNING_KEYSTORE_PATH") ?: ""
val relStoreFile = if (relStorePath.isNotBlank()) rootProject.file(relStorePath) else null
val relStorePassword = signingProps.getProperty("storePassword") ?: System.getenv("SIGNING_STORE_PASSWORD") ?: ""
val relKeyAlias = signingProps.getProperty("keyAlias") ?: System.getenv("SIGNING_KEY_ALIAS") ?: ""
val relKeyPassword = signingProps.getProperty("keyPassword") ?: System.getenv("SIGNING_KEY_PASSWORD") ?: ""

android {
    namespace = "com.vibemusic.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vibemusic.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1002003
        versionName = "1.2.3"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        buildConfigField("String", "DEFAULT_SUPABASE_URL", "\"$defaultSupabaseUrl\"")
        buildConfigField("String", "DEFAULT_SUPABASE_ANON_KEY", "\"$defaultSupabaseAnonKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    signingConfigs {
        if (relStoreFile != null && relStoreFile.exists() && relStorePassword.isNotBlank() && relKeyAlias.isNotBlank()) {
            create("release") {
                storeFile = relStoreFile
                storePassword = relStorePassword
                keyAlias = relKeyAlias
                keyPassword = relKeyPassword.ifBlank { relStorePassword }
            }
        }
    }

    buildTypes {
        // Separate install identity prevents a staging APK from replacing the production app.
        create("staging") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            resValue("string", "app_name", "VibeMusic STAGING")
            matchingFallbacks += listOf("debug")
        }

        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.palette.ktx)

    // Media3
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Networking & Images
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    // yt-dlp on Android
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    // Native Google Sign-In
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    testImplementation(libs.junit)
}
