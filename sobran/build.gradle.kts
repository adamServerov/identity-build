plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val sobranBeta = providers.gradleProperty("sobran.freeBeta").orNull == "true"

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
            buildConfigField("boolean", "PERSONAL", "false")
        }
        create("personal") {
            dimension = "data"
            applicationIdSuffix = ".me"
            buildConfigField("boolean", "PERSONAL", "true")
        }
        create("standard") {
            dimension = "edition"
            buildConfigField("boolean", "ULTRA", "false")
            buildConfigField("boolean", "REQUIRE_LICENSE", "false")
            buildConfigField("boolean", "PLAY", "false")
        }
        create("ultra") {
            dimension = "edition"
            applicationIdSuffix = ".ultra"
            buildConfigField("boolean", "ULTRA", "true")
            buildConfigField("boolean", "REQUIRE_LICENSE", "false")
            buildConfigField("boolean", "PLAY", "false")
            // text recognition ships native code: phones (arm64) and the emulator (x86_64) only, to keep the app small
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        // The app for sale: «Собран» with every feature inside; Pro features unlock with a licence key.
        create("store") {
            dimension = "edition"
            versionName = if (sobranBeta) "1.0.1-beta" else "1.0.0"
            versionCode = if (sobranBeta) 2 else 1
            buildConfigField("boolean", "ULTRA", "true")
            buildConfigField("boolean", "REQUIRE_LICENSE", (!sobranBeta).toString())
            buildConfigField("boolean", "PLAY", "false")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
        // Google Play: the free «Собран» only. Play forbids unlocking features with keys paid for elsewhere,
        // so this build has no Ultra, no PC version and no mention of either.
        create("play") {
            dimension = "edition"
            versionName = "1.0.0"
            buildConfigField("boolean", "ULTRA", "false")
            buildConfigField("boolean", "REQUIRE_LICENSE", "false")
            buildConfigField("boolean", "PLAY", "true")
        }
    }
    // the sale app shares Ultra's code, widget and text recognition
    sourceSets {
        getByName("store") {
            java.srcDir("src/ultra/java")
            res.srcDir("src/ultra/res")
            assets.srcDir("src/ultra/assets")
            manifest.srcFile("src/ultra/AndroidManifest.xml")
        }
        // the Play build has the free app's (empty) Ultra stubs
        getByName("play") { java.srcDir("src/standard/java") }
    }
    // where to buy Pro and where to write: set in gradle.properties (sobran.buyUrl, sobran.supportEmail)
    defaultConfig {
        buildConfigField("String", "BUY_URL", "\"" + (project.findProperty("sobran.buyUrl") ?: "") + "\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"" + (project.findProperty("sobran.supportEmail") ?: "") + "\"")
    }
    signingConfigs {
        create("release") {
            // the release key never lives in the repository: CI passes it in from GitHub secrets
            System.getenv("SOBRAN_KEYSTORE")?.let { ks ->
                storeFile = file(ks)
                storePassword = System.getenv("SOBRAN_STORE_PASS")
                keyAlias = "sobran"
                keyPassword = System.getenv("SOBRAN_STORE_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("SOBRAN_KEYSTORE") != null) signingConfig = signingConfigs.getByName("release")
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

// the sale app is the empty Russian build only
androidComponents {
    beforeVariants { v ->
        if (v.productFlavors.contains("data" to "personal") &&
            (v.productFlavors.contains("edition" to "store") || v.productFlavors.contains("edition" to "play"))) v.enable = false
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
    implementation("androidx.glance:glance-appwidget:1.1.1")
    testImplementation("junit:junit:4.13.2")                      // home-screen widget
    "ultraImplementation"("cz.adaptech.tesseract4android:tesseract4android:4.8.0") // Russian + English text recognition, offline
    "storeImplementation"("cz.adaptech.tesseract4android:tesseract4android:4.8.0")
}
