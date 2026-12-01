plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The app reads the same azkar.json as the Telegram bot, at the top of the repo.
val azkarAssets = layout.buildDirectory.dir("generated/azkarAssets")
val copyAzkar by tasks.registering(Copy::class) {
    from(rootProject.file("../azkar.json"))
    into(azkarAssets)
}

android {
    namespace = "com.azkar.band"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.azkar.band"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
    }

    // One fixed key so each new APK installs over the old one. It only signs
    // this personal sideloaded app; it is not a Play Store key.
    signingConfigs {
        create("shared") {
            storeFile = file("azkar-band.keystore")
            storePassword = "azkarband"
            keyAlias = "azkarband"
            keyPassword = "azkarband"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("shared")
        }
    }
    sourceSets["main"].assets.srcDir(azkarAssets)
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

tasks.named("preBuild") { dependsOn(copyAzkar) }
