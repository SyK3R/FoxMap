plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    defaultConfig { externalNativeBuild { cmake { targets += "mousegrab" } } }
    packaging { jniLibs { useLegacyPackaging = true } }
    namespace = "com.syker.foxmap"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.syker.foxmap"
        minSdk = 29 // Android 10+
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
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

    buildFeatures {
        viewBinding = true
        aidl = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")

    // Shizuku: injeção de comandos de shell privilegiado sem root
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // Serialização da MappingProfile em JSON
    implementation("com.google.code.gson:gson:2.11.0")
}
