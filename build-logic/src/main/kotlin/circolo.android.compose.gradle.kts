// Libreria Android con Jetpack Compose e test UI su JVM (Robolectric).
plugins {
    id("circolo.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
fun lib(name: String) = libs.findLibrary(name).get()

extensions.configure<com.android.build.api.dsl.LibraryExtension> {
    buildFeatures.compose = true
}

dependencies {
    "implementation"(platform(lib("androidx-compose-bom")))
    "implementation"(lib("androidx-compose-ui"))
    "implementation"(lib("androidx-compose-foundation"))
    "implementation"(lib("androidx-compose-material3"))
    "implementation"(lib("androidx-compose-ui-tooling-preview"))
    "implementation"(lib("androidx-lifecycle-runtime-compose"))
    "debugImplementation"(lib("androidx-compose-ui-tooling"))
    "debugImplementation"(lib("androidx-compose-ui-test-manifest"))
    "testImplementation"(platform(lib("androidx-compose-bom")))
    "testImplementation"(lib("androidx-compose-ui-test-junit4"))
    "testImplementation"(lib("robolectric"))
}
