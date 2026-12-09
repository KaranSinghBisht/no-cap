plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.no_cap.telegram"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
        ndk { abiFilters += "arm64-v8a" } // TDLib is built for arm64 only: Seeker and the Apple Silicon emulator
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.annotation) // TDLib's generated TdApi.java uses @IntDef and @Nullable
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
}
