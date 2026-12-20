import java.security.KeyStore

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    // TODO_FIREBASE: reemplaza app/google-services.json por el archivo real de Firebase Console.
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.auraplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.auraplayer"
        minSdk = 26
        targetSdk = 35
        versionCode = 251
        versionName = "6.5.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("daveConfig") {
            val keystoreFile = file("dave.keystore")
            if (keystoreFile.exists()) {
                val detectedAlias = try {
                    val ks = KeyStore.getInstance("PKCS12")
                    keystoreFile.inputStream().use { ks.load(it, "daveplayer".toCharArray()) }
                    ks.aliases().toList().firstOrNull() ?: "davekey"
                } catch (_: Exception) {
                    "davekey"
                }
                storeFile = keystoreFile
                storePassword = "daveplayer"
                keyAlias = detectedAlias
                keyPassword = "daveplayer"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val daveSign = signingConfigs.getByName("daveConfig")
            if (daveSign.storeFile != null) {
                signingConfig = daveSign
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
            val daveSign = signingConfigs.getByName("daveConfig")
            if (daveSign.storeFile != null) {
                signingConfig = daveSign
            }
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    // Media3 (ExoPlayer, Session, UI, Cache & Database)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.database)

    // Coil Image Loading
    implementation(libs.coil.compose)

    // NewPipeExtractor v0.27.1 (latest maintained YouTube/YTMusic extractor) & OkHttp
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Palette API for dynamic album art color extraction
    implementation("androidx.palette:palette-ktx:1.0.0")

    // WorkManager for Automatic Background Update Checks
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // ZXing for Offline QR Code Sharing
    implementation("com.google.zxing:core:3.5.3")

    // Storage Access Framework (SAF) DocumentFile for Android 11+ WhatsApp Statuses
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Firebase Authentication (email/password, anonymous guest, verification, reset)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
