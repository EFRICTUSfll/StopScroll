plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

/** Lit une propriété Gradle (-PNOM=valeur) ou, à défaut, une variable d'environnement. */
fun prop(name: String, default: String = ""): String =
    (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: default

/** Met une valeur entre guillemets pour un champ BuildConfig. */
fun q(s: String): String = '"' + s.replace('"', '\'') + '"'

// Identifiants de TEST fournis par Google : utilisés uniquement en debug (ou si rien n'est configuré)
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBanner = "ca-app-pub-3940256099942544/9214589741"
val testRewarded = "ca-app-pub-3940256099942544/5224354917"
val testInterstitial = "ca-app-pub-3940256099942544/1033173712"

// Clé de signature : fournie uniquement par l'environnement (jamais dans le dépôt)
val releaseKeystore: String? = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.stopscroll.app"
    // Niveau d'API cible : 34 pour l'instant. Passer à 36 exige AGP 8.9.1 et Gradle 8.11.1
    // (voir docs/publishing.md, section 5, avant de publier sur Google Play).
    compileSdk = 34

    defaultConfig {
        applicationId = "com.stopscroll.app"
        minSdk = 29
        targetSdk = 34
        versionCode = prop("VERSION_CODE", "4").toInt()
        versionName = prop("VERSION_NAME", "1.3.0")

        // Informations légales : à renseigner (variables du dépôt) avant la publication
        buildConfigField("String", "PUBLISHER_NAME", q(prop("PUBLISHER_NAME")))
        buildConfigField("String", "PUBLISHER_ADDRESS", q(prop("PUBLISHER_ADDRESS")))
        buildConfigField("String", "SUPPORT_EMAIL", q(prop("SUPPORT_EMAIL")))
        buildConfigField(
            "String", "PRIVACY_URL",
            q(prop("PRIVACY_URL", "https://github.com/EFRICTUSfll/StopScroll/blob/main/docs/privacy-policy.fr.md"))
        )
        buildConfigField(
            "String", "TERMS_URL",
            q(prop("TERMS_URL", "https://github.com/EFRICTUSfll/StopScroll/blob/main/docs/terms.fr.md"))
        )
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("String", "ADMOB_BANNER_ID", q(testBanner))
            buildConfigField("String", "ADMOB_REWARDED_ID", q(testRewarded))
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", q(testInterstitial))
            // Identifiant haché de ton appareil de test (affiché dans Logcat par le SDK de consentement)
            buildConfigField("String", "UMP_TEST_DEVICE", q(prop("UMP_TEST_DEVICE")))
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Identifiants réels : variables d'environnement ADMOB_* (secrets du dépôt)
            manifestPlaceholders["admobAppId"] = prop("ADMOB_APP_ID", testAppId)
            buildConfigField("String", "ADMOB_BANNER_ID", q(prop("ADMOB_BANNER_ID", testBanner)))
            buildConfigField("String", "ADMOB_REWARDED_ID", q(prop("ADMOB_REWARDED_ID", testRewarded)))
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", q(prop("ADMOB_INTERSTITIAL_ID", testInterstitial)))
            buildConfigField("String", "UMP_TEST_DEVICE", q(""))
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.0.0")
}
