plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.quarkdl"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.quarkdl"
        minSdk = 24
        targetSdk = 35
        versionCode = 12
        versionName = "1.11"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("quarkdl.jks")
            storePassword = "quarkdl123"
            keyAlias = "quarkdl"
            keyPassword = "quarkdl123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.documentfile:documentfile:1.0.1")
}
