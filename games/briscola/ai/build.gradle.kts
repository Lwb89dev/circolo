plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":games:briscola:engine"))
    api(project(":core:ai"))
}
