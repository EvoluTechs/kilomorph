plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.evolutechs.kilomorph"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.evolutechs.kilomorph"
        minSdk = 26 // Health Connect et SceneView
        targetSdk = 36
        versionCode = 13
        versionName = "0.12.0"

        // Identifiant public de l'appli développeur Strava (vide = mode démo).
        val stravaClientId = (project.findProperty("STRAVA_CLIENT_ID") as String?)
            ?: System.getenv("STRAVA_CLIENT_ID") ?: ""
        buildConfigField("String", "STRAVA_CLIENT_ID", "\"$stravaClientId\"")
    }

    // Clé de signature des versions de test, fixe pour pouvoir installer
    // chaque nouvel APK par-dessus l'ancien. Ce n'est PAS la clé de publication Play.
    signingConfigs {
        getByName("debug") {
            storeFile = file("test-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
