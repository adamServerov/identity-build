import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Public checkout destinations only. Never put merchant credentials in BuildConfig.
fun saleSetting(key: String, env: String) =
    providers.gradleProperty("sobran." + key).orElse(providers.environmentVariable(env)).orNull.orEmpty().trim()

val planPage = saleSetting("buyUrl", "SOBRAN_BUY_URL")
val yearlyPage = saleSetting("yearUrl", "SOBRAN_YEAR_URL")
val lifetimePage = saleSetting("lifetimeUrl", "SOBRAN_LIFETIME_URL")
val supportAddress = saleSetting("supportEmail", "SOBRAN_SUPPORT_EMAIL")
val saleVersion = providers.gradleProperty("sobran.versionCode").orNull?.toInt() ?: 3
require(saleVersion > 1)
val singlePage = planPage.isNotEmpty() && yearlyPage.isEmpty() && lifetimePage.isEmpty()
val twoPages = planPage.isEmpty() && yearlyPage.isNotEmpty() && lifetimePage.isNotEmpty() && yearlyPage != lifetimePage
val destinations = listOf(planPage, yearlyPage, lifetimePage).filter { it.isNotEmpty() }
val checkoutReady = (singlePage || twoPages) &&
    supportAddress.matches(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")) &&
    destinations.all { url ->
        runCatching {
            val uri = URI(url)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
                uri.host.lowercase().let { h -> h !in setOf("localhost", "example.com", "example.org", "example.net") } &&
                !url.contains("...") && url.none { it.isISOControl() }
        }.getOrDefault(false)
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
            if (checkoutReady) {
                buildConfigField("String", "BUY_URL", "\"" + planPage + "\"")
                buildConfigField("String", "YEAR_URL", "\"" + yearlyPage + "\"")
                buildConfigField("String", "LIFETIME_URL", "\"" + lifetimePage + "\"")
                buildConfigField("String", "SUPPORT_EMAIL", "\"" + supportAddress + "\"")
            }
            dimension = "edition"
            versionName = "1.0.1"
            versionCode = saleVersion
            buildConfigField("boolean", "ULTRA", "true")
            buildConfigField("boolean", "REQUIRE_LICENSE", "true")
            buildConfigField("boolean", "PLAY", "false")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
        // Google Play: free edition by design,
        // so this build has no Ultra, no PC version and no mention of either.
        create("play") {
            dimension = "edition"
            versionName = "1.0.1"
            versionCode = saleVersion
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
    defaultConfig {
        listOf("BUY_URL", "YEAR_URL", "LIFETIME_URL").forEach {
            buildConfigField("String", it, "\"\"")
        }
        // who answers for the data and where the full policy is: shown on the Privacy screen
        fun quoted(v: String) = "\"" + v.replace("\\", "").replace("\"", "") + "\""
        buildConfigField("String", "SUPPORT_EMAIL", quoted(supportAddress))
        buildConfigField("String", "DEVELOPER_NAME", quoted(saleSetting("developerName", "SOBRAN_DEVELOPER_NAME")))
        buildConfigField("String", "PRIVACY_URL", quoted(saleSetting("privacyUrl", "SOBRAN_PRIVACY_URL")))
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

// A configured but incomplete checkout must never silently ship.
tasks.matching { it.name == "preCleanStoreReleaseBuild" }.configureEach {
    doFirst {
        if (destinations.isNotEmpty() ||
            providers.gradleProperty("sobran.requireCheckout").orNull == "true") {
            check(checkoutReady) { "Configure one plan page OR two distinct HTTPS plan URLs, plus support email." }
        }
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

configurations.maybeCreate("personalUltraImplementation")
dependencies {
    "personalUltraImplementation"("com.google.mlkit:genai-prompt:1.0.0")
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
