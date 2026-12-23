plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.waterreminder"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.waterreminder"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // Optional release signing. Provide these as environment variables
    // (never commit a keystore): WR_KEYSTORE, WR_KEYSTORE_PASSWORD, WR_KEY_ALIAS, WR_KEY_PASSWORD
    val keystorePath = System.getenv("WR_KEYSTORE")
    if (keystorePath != null) {
        signingConfigs {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("WR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("WR_KEY_ALIAS")
                keyPassword = System.getenv("WR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = true
    }
}

// Intentionally no third-party runtime dependencies: smaller attack surface, nothing to audit.
dependencies {
    testImplementation("junit:junit:4.13.2")
}
