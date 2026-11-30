plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":games:scala40:engine"))
    api(project(":core:ai"))
}
