plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.sobran"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.sobran"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    // data: empty (Russian) or with my data (English); edition: Sobran or Sobran Ultra (its own app, installs beside Sobran)
    flavorDimensions += listOf("data", "edition")
    productFlavors {
        create("clean") {
            dimension = "data"
        }
        create("personal") {
            dimension = "data"
            applicationIdSuffix = ".me"
        }
        create("standard") {
            dimension = "edition"
            buildConfigField("boolean", "ULTRA", "false")
        }
        create("ultra") {
            dimension = "edition"
            applicationIdSuffix = ".ultra"
            buildConfigField("boolean", "ULTRA", "true")
            // text recognition ships native code: phones (arm64) and the emulator (x86_64) only, to keep the app small
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    // Tiny web server for the PC version (serves the page and the data over Wi-Fi)
    implementation("org.nanohttpd:nanohttpd:2.3.1")

    // ----- Sobran Ultra -----
    implementation("androidx.biometric:biometric:1.1.0")                          // app lock (fingerprint / face / PIN)
    implementation("com.google.zxing:core:3.5.3")                                 // QR labels for places
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")    // scan a label, no camera permission
    implementation("androidx.glance:glance-appwidget:1.1.1")                      // home-screen widget
    "ultraImplementation"("cz.adaptech.tesseract4android:tesseract4android:4.8.0") // Russian + English text recognition, offline
}
