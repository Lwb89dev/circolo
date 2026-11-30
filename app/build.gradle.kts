plugins {
    id("circolo.android.application")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo"

    defaultConfig {
        // Provvisorio: da confermare prima della prima pubblicazione, poi non cambia più.
        applicationId = "io.github.lwb89dev.circolo"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // F-Droid: niente blocco cifrato delle dipendenze dentro l'APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:persistence"))
    implementation(project(":games:scopa:ui"))
    implementation(project(":features:home"))
    implementation(project(":features:onboarding"))
    implementation(project(":features:collection"))
    implementation(project(":features:statistics"))
    implementation(project(":features:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
