// Modulo Kotlin/JVM puro: nessuna dipendenza da Android (portabile su desktop).
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    `java-library`
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// Nomi univoci: ":core:engine" e ":games:scopa:engine" produrrebbero due "engine.jar".
val uniqueName = path.removePrefix(":").replace(':', '-')

base.archivesName.set(uniqueName)

kotlin {
    compilerOptions {
        moduleName.set(uniqueName)
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    "testImplementation"(libs.findLibrary("junit").get())
    "testImplementation"(libs.findLibrary("kotest-property").get())
    "testImplementation"(libs.findLibrary("kotlinx-coroutines-test").get())
}

tasks.withType<Test>().configureEach {
    systemProperty("circolo.repoRoot", rootProject.layout.projectDirectory.asFile.absolutePath)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
