plugins {
    id("com.android.application") version "8.6.1"
}

android {
    namespace = "com.ankitmotion.toolpayload"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ankitmotion.toolpayload"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
}
