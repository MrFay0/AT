plugins {
    id("com.android.application")
}

android {
    namespace = "com.asfi.telecom.admin"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.asfitelecom.admjly"
        minSdk = 16
        targetSdk = 36
        versionCode = (project.findProperty("appVersionCode") as? String)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("appVersionName") as? String)?.takeIf { it.isNotBlank() } ?: "1.0.0"

        // Firebase project configuration (matches firebase-applet-config.json)
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"mystical-yardage-7drm3\"")
        buildConfigField("String", "FIREBASE_DATABASE_ID", "\"ai-studio-asfitelecom-6f95f62e-ff22-442d-a178-60876cb3e496\"")
        buildConfigField("String", "FIREBASE_WEB_API_KEY", "\"AIzaSyCZKbz8BVk14maPuXbD3HYO41ZIOAQnV0M\"")
        buildConfigField("String", "BOOTSTRAPPED_OWNER_EMAIL", "\"mrfay.fahim@gmail.com\"")
        val repoSlug = (project.findProperty("appGithubRepo") as? String)?.takeIf { it.isNotBlank() } ?: "MrFay0/AT"
        buildConfigField("String", "GITHUB_REPO", "\"$repoSlug\"")
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    // Pure Android Framework SDK + Kotlin stdlib (zero minSdk-21/23 dependencies)
    // Guarantees compatibility with Android 4.1.2 (API 16) through Android 16 (API 36)
}
