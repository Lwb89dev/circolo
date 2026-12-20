import java.util.Properties

plugins {
    id("circolo.android.application")
    id("circolo.serialization")
}

val releaseSigningFile = rootProject.file("keystore.properties")
val releaseSigning = Properties().apply {
    if (releaseSigningFile.isFile) releaseSigningFile.inputStream().use(::load)
}

android {
    namespace = "io.github.lwb89dev.circolo"

    defaultConfig {
        // Identity on Zapstore: it never changes after the first release.
        applicationId = "app.circolo40.apk"
        versionCode = 9
        versionName = "0.6.0"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (releaseSigningFile.isFile) {
            create("release") {
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile") ?: error("Missing storeFile in keystore.properties"))
                storePassword = releaseSigning.getProperty("storePassword") ?: error("Missing storePassword in keystore.properties")
                keyAlias = releaseSigning.getProperty("keyAlias") ?: error("Missing keyAlias in keystore.properties")
                keyPassword = releaseSigning.getProperty("keyPassword") ?: error("Missing keyPassword in keystore.properties")
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigningFile.isFile) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // No encrypted dependency block inside the APK: its content stays verifiable.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:audio"))
    implementation(project(":core:persistence"))
    implementation(project(":core:account"))
    implementation(project(":games:scopa:ui"))
    implementation(project(":games:briscola:ui"))
    implementation(project(":games:tressette:ui"))
    implementation(project(":games:setteemezzo:ui"))
    implementation(project(":games:scala40:ui"))
    implementation(project(":games:burraco:ui"))
    implementation(project(":games:chiamata:ui"))
    implementation(project(":games:poker:ui"))
    implementation(project(":games:mahjong"))
    implementation(project(":games:mercante"))
    implementation(project(":games:dama"))
    implementation(project(":games:scacchi"))
    implementation(project(":games:backgammon"))
    implementation(project(":features:home"))
    implementation(project(":features:onboarding"))
    implementation(project(":features:collection"))
    implementation(project(":features:statistics"))
    implementation(project(":features:settings"))
    implementation(project(":features:online"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
    // A whole game over relays that live in memory.
    testImplementation(testFixtures(project(":core:nostr")))
}
