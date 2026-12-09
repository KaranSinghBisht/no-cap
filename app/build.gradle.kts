import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { stream -> load(stream) }
}

// Release signing comes from the environment (set by CI), never from a file in the repo.
// Local release builds stay unsigned until all four variables are present.
val releaseSigningConfigured =
    System.getenv("ANDROID_KEYSTORE_PATH").orEmpty().isNotBlank() &&
        System.getenv("ANDROID_KEYSTORE_PASSWORD").orEmpty().isNotBlank() &&
        System.getenv("ANDROID_KEY_ALIAS").orEmpty().isNotBlank() &&
        System.getenv("ANDROID_KEY_PASSWORD").orEmpty().isNotBlank()

android {
    namespace = "com.no_cap"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.no_cap"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("int", "TG_TEST_API_ID", "0")
        buildConfigField("String", "TG_TEST_API_HASH", "\"\"")
    }

    signingConfigs {
        // Release signing comes from the environment (set by CI), never from a file in the repo.
        create("release") {
            val ksPath = System.getenv("ANDROID_KEYSTORE_PATH")
            val ksPass = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            val ksAlias = System.getenv("ANDROID_KEY_ALIAS")
            val keyPass = System.getenv("ANDROID_KEY_PASSWORD")
            if (!ksPath.isNullOrBlank() && !ksPass.isNullOrBlank() && !ksAlias.isNullOrBlank() && !keyPass.isNullOrBlank()) {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = ksAlias
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        // Debug builds talk to Telegram's *test* servers only. The ID and hash come from local.properties
        // (gitignored): tdlib.testApiId and tdlib.testApiHash. Release builds get ours from the server.
        debug {
            // 10.0.2.2 is the Mac, seen from the emulator.
            buildConfigField("String", "API_BASE", "\"http://10.0.2.2:8787\"")
            buildConfigField("int", "TG_TEST_API_ID", localProperties.getProperty("tdlib.testApiId", "0"))
            buildConfigField("String", "TG_TEST_API_HASH", "\"${localProperties.getProperty("tdlib.testApiHash", "")}\"")
        }
        release {
            // Empty by default: the app then shows "server not configured". Set with -Pnocap.apiBase=https://...
            val apiBase = providers.gradleProperty("nocap.apiBase").orElse("").get()
            buildConfigField("String", "API_BASE", "\"$apiBase\"")
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(project(":core"))
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation(project(":telegram"))
    implementation(libs.androidx.work.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
