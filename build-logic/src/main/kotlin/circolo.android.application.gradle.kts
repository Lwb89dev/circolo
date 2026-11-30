// Applicazione Android con Compose. Kotlin è integrato in AGP 9.
import com.android.build.api.dsl.ApplicationExtension

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
fun version(name: String) = libs.findVersion(name).get().requiredVersion.toInt()
fun lib(name: String) = libs.findLibrary(name).get()

extensions.configure<ApplicationExtension> {
    compileSdk = version("compileSdk")
    defaultConfig.minSdk = version("minSdk")
    defaultConfig.targetSdk = version("targetSdk")
    compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    compileOptions.targetCompatibility = JavaVersion.VERSION_17
    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    "implementation"(platform(lib("androidx-compose-bom")))
    "implementation"(lib("androidx-compose-ui"))
    "implementation"(lib("androidx-compose-foundation"))
    "implementation"(lib("androidx-compose-material3"))
    "implementation"(lib("androidx-compose-ui-tooling-preview"))
    "debugImplementation"(lib("androidx-compose-ui-tooling"))
    "debugImplementation"(lib("androidx-compose-ui-test-manifest"))
    "testImplementation"(platform(lib("androidx-compose-bom")))
    "testImplementation"(lib("androidx-compose-ui-test-junit4"))
}

tasks.withType<Test>().configureEach {
    systemProperty("circolo.repoRoot", rootProject.layout.projectDirectory.asFile.absolutePath)
}
