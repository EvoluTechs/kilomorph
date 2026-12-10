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
        versionCode = 35
        versionName = "0.27.0-alpha.1"

        // Connexion Strava (vide = mode démo) : identifiant public de l'appli développeur Strava
        // et adresse du serveur Kilomorph qui garde le Client Secret. Le CI les fournit par
        // variables d'environnement ; sinon valeurs de gradle.properties.
        fun cfg(env: String, prop: String): String =
            System.getenv(env)?.trim()?.takeIf { it.isNotEmpty() }
                ?: (project.findProperty(prop) as String?)?.trim() ?: ""
        buildConfigField("String", "STRAVA_CLIENT_ID", "\"${cfg("STRAVA_CLIENT_ID", "kilomorph.stravaClientId")}\"")
        buildConfigField("String", "SERVER_URL", "\"${cfg("KILOMORPH_SERVER_URL", "kilomorph.serverUrl").trimEnd('/')}\"")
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
        // Clé d'envoi Google Play (« upload key ») : fournie par le CI (secrets GitHub), jamais dans le dépôt.
        // Google signe ensuite l'app avec sa propre clé (signature d'application Play).
        val uploadStore = System.getenv("KILOMORPH_UPLOAD_KEYSTORE")
        if (uploadStore != null && file(uploadStore).exists()) {
            create("upload") {
                storeFile = file(uploadStore)
                storePassword = System.getenv("KILOMORPH_UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("KILOMORPH_UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("KILOMORPH_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Version publiée : code optimisé et réduit (R8), ressources inutiles retirées.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sans clé d'envoi (build local), signée avec la clé de test pour rester installable.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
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
