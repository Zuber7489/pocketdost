import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

fun loadEnvValue(key: String, defaultValue: String = ""): String {
    val envFile = rootProject.file(".env")
    if (envFile.exists()) {
        val props = Properties()
        envFile.inputStream().use { props.load(it) }
        val v = props.getProperty(key)?.trim()
        if (!v.isNullOrEmpty()) return v
    }
    val localPropsFile = rootProject.file("local.properties")
    if (localPropsFile.exists()) {
        val props = Properties()
        localPropsFile.inputStream().use { props.load(it) }
        val v = props.getProperty(key)?.trim()
        if (!v.isNullOrEmpty()) return v
    }
    return System.getenv(key) ?: defaultValue
}

android {
    namespace = "com.pocketdost.kiki"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pocketdost.kiki"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        val apiKey = loadEnvValue("GEMINI_API_KEY", "")
        val liveModel = loadEnvValue("GEMINI_LIVE_MODEL", "gemini-3.8-live")
        val textModel = loadEnvValue("GEMINI_TEXT_MODEL", "gemini-2.5-flash")

        buildConfigField("String", "GEMINI_API_KEY", "\"$apiKey\"")
        buildConfigField("String", "GEMINI_LIVE_MODEL", "\"$liveModel\"")
        buildConfigField("String", "GEMINI_TEXT_MODEL", "\"$textModel\"")
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    // Rive runtime for Kiki character animation
    implementation(libs.rive.android)
    implementation(libs.androidx.startup.runtime)

    // Offline on-device "Kiki" wake-word spotting
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))

    // Networking & JSON for Gemini Live WebSocket + REST
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
