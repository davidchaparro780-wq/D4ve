import java.security.KeyStore

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

android {
    namespace = "com.auraplayer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.auraplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = 311
        versionName = "8.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("daveConfig") {
            // La firma de release SOLO se configura con secretos explícitos
            // (variables de entorno o gradle properties). Nunca se usa un keystore
            // versionado en el repo ni una contraseña por defecto.
            val keystoreFromEnv = System.getenv("DAVE_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }?.let { file(it) }
            val keystoreFromProp = providers.gradleProperty("dave.keystore.file").orNull
                ?.takeIf { it.isNotBlank() }?.let { file(it) }
            val storePass = System.getenv("DAVE_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
                ?: providers.gradleProperty("dave.keystore.password").orNull?.takeIf { it.isNotBlank() }
            val keystoreFile = listOfNotNull(keystoreFromEnv, keystoreFromProp)
                .firstOrNull { it.exists() && storePass != null }
            if (keystoreFile != null && storePass != null) {
                val keyPass = System.getenv("DAVE_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
                    ?: providers.gradleProperty("dave.key.password").orNull?.takeIf { it.isNotBlank() }
                    ?: storePass
                val explicitAlias = System.getenv("DAVE_KEY_ALIAS")?.takeIf { it.isNotBlank() }
                    ?: providers.gradleProperty("dave.key.alias").orNull?.takeIf { it.isNotBlank() }
                val detectedAlias = explicitAlias ?: try {
                    val ks = runCatching { KeyStore.getInstance("PKCS12") }.getOrElse { KeyStore.getInstance("JKS") }
                    keystoreFile.inputStream().use { ks.load(it, storePass.toCharArray()) }
                    ks.aliases().toList().firstOrNull() ?: "davekey"
                } catch (_: Exception) {
                    try {
                        val ks = KeyStore.getInstance("JKS")
                        keystoreFile.inputStream().use { ks.load(it, storePass.toCharArray()) }
                        ks.aliases().toList().firstOrNull() ?: "davekey"
                    } catch (_: Exception) {
                        "davekey"
                    }
                }
                storeFile = keystoreFile
                storePassword = storePass
                keyAlias = detectedAlias
                keyPassword = keyPass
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
            // Debug usa la firma de depuración estándar de Android, separada de release.
            isDebuggable = true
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
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = true
        baseline = file("lint-baseline.xml")
        // Las versiones se actualizan por grupos controlados tras validar compileSdk 36
        // en release/v8.0.0; Dependabot no aplica saltos mayores automáticos.
        disable += setOf("GradleDependency")
        // UseKtx es una sugerencia de modernización de AndroidX KTX introducida en
        // Lint 8.13; aplicarla tocaría cientos de llamadas y áreas protegidas sin
        // beneficio funcional. Se revisa en un PR dedicado junto a la actualización
        // controlada de dependencias.
        disable += setOf("UseKtx")
        // targetSdk 36 (Android 16) es la base aprobada de v8.0.0. En runners con
        // plataformas más recientes Lint sugiere subir otra vez; se revisará en un
        // PR de migración posterior.
        disable += setOf("OldTargetApi")
        xmlReport = true
        htmlReport = true
        textReport = true
    }
}

ktlint {
    android = true
    ignoreFailures = false
    baseline = file("ktlint-baseline.xml")
    filter {
        exclude("**/build/**")
        include("**/src/**/*.kt")
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("detekt.yml"))
    baseline = file("detekt-baseline.xml")
    parallel = true
    source.setFrom(
        "src/main/java",
        "src/test/java",
        "src/testDebug/java",
        "src/androidTest/java",
    )
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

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
    implementation(libs.newpipe.extractor)
    implementation(libs.okhttp)

    // Palette API for dynamic album art color extraction
    implementation(libs.androidx.palette.ktx)

    // WorkManager for Automatic Background Update Checks
    implementation(libs.androidx.work.runtime.ktx)

    // Baseline Profiles para arranque más rápido (v7.5.0)
    implementation(libs.androidx.profileinstaller)

    // ZXing for Offline QR Code Sharing
    implementation(libs.zxing.core)

    // Storage Access Framework (SAF) DocumentFile for Android 11+ WhatsApp Statuses
    implementation(libs.androidx.documentfile)

    // DataStore Preferences para el estado del Hub con migración desde SharedPreferences (v7.6.6)
    implementation(libs.androidx.datastore.preferences)

    // Firebase Authentication, Firestore, Analytics & Crashlytics (BoM 33.7.0)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    // App Check: Play Integrity en release; proveedor de depuración solo en builds debug.
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    // Unit Testing
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.ui.test.manifest)

    // Pruebas instrumentadas (se ejecutan en dispositivo/emulador con ADB)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
}

// Firestore 25.1.1 (BoM 33.7.0) espera protobuf-javalite 3.25.x y protolite-well-known-types 18.x.
// NewPipeExtractor v0.27.1 arrastra protobuf-javalite 4.36.2, que rompe los campos generados de
// Firestore en runtime (NoSuchFieldException seconds_). Forzamos el stack compatible de Firebase.
configurations.all {
    resolutionStrategy {
        force("com.google.protobuf:protobuf-javalite:3.25.9")
        force("com.google.firebase:protolite-well-known-types:18.0.0")
    }
}
