// Android library. Kotlin is built into AGP 9 (no kotlin-android plugin).
import com.android.build.api.dsl.LibraryExtension

plugins {
    id("com.android.library")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
fun version(name: String) = libs.findVersion(name).get().requiredVersion.toInt()

extensions.configure<LibraryExtension> {
    compileSdk = version("compileSdk")
    defaultConfig.minSdk = version("minSdk")
    compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    compileOptions.targetCompatibility = JavaVersion.VERSION_17
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    "testImplementation"(libs.findLibrary("junit").get())
}

tasks.withType<Test>().configureEach {
    systemProperty("circolo.repoRoot", rootProject.layout.projectDirectory.asFile.absolutePath)
}
