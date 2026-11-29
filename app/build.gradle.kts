plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.nova"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.nova"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    buildTypes {
        release {
            isMinifyEnabled = false   // JNA/Vosk use reflection; keep it simple and safe
            signingConfig = signingConfigs.getByName("debug")   // sideloading only
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.alphacephei:vosk-android:0.3.75")   // Apache 2.0, offline, no key
    implementation("net.java.dev.jna:jna:5.18.1@aar")
}
