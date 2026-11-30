plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":games:tressette:engine"))
    api(project(":core:ai"))
}
