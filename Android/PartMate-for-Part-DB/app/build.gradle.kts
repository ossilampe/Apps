import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Upload-Schlüssel für Google Play, derselbe wie beim Copilot, bewusst außerhalb des Projekts. Fehlt er, bleibt die Store-Datei unsigniert.
val keyDir = rootDir.resolveSibling("energie-cockpit-schluessel")
val keyInfo = Properties().apply { keyDir.resolve("schluessel.properties").takeIf { it.exists() }?.reader()?.use(::load) }
val local = Properties().apply { rootDir.resolve("local.properties").takeIf { it.exists() }?.reader()?.use(::load) }

android {
    namespace = "de.ossilampe.bauteile"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "de.ossilampe.bauteile"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "1.5.5"
        buildConfigField("String", "CONTACT_EMAIL", "\"copilot.ossilampe@gmail.com\"")
        // Bezahl-Link für „Entwickler unterstützen“; ändert er sich, muss auch drawable/qr_paypal.xml neu erzeugt werden.
        // Google Play erlaubt das nur ohne Gegenleistung: keine Funktionen, Abzeichen o. Ä. dafür freischalten.
        buildConfigField("String", "THANKS_LINK", "\"https://www.paypal.com/qrcodes/p2pqrc/UPCRG7TTXPNKC\"")
        buildConfigField("String", "DEFAULT_SERVER", "\"\"")
    }
    if (keyInfo.isNotEmpty()) {
        signingConfigs.create("upload") {
            storeFile = keyDir.resolve(keyInfo.getProperty("storeFile"))
            storePassword = keyInfo.getProperty("storePassword")
            keyAlias = keyInfo.getProperty("keyAlias")
            keyPassword = keyInfo.getProperty("storePassword")
        }
        buildTypes.getByName("release") { signingConfig = signingConfigs.getByName("upload") }
    }
    // Ungenutzten Code weglassen; so bleibt die Store-Datei klein
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    // Vorbelegung nur in der eigenen Testversion, siehe partdb.server in local.properties
    buildTypes.getByName("debug") { buildConfigField("String", "DEFAULT_SERVER", "\"${local.getProperty("partdb.server", "")}\"") }
    // Die Sprache ist in der App wählbar, daher müssen immer alle Sprachen mitinstalliert werden
    bundle { language { enableSplit = false } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.11.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("io.github.zxing-cpp:android:3.2.2")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.5.1")
}
