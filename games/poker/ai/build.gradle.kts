plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":games:poker:engine"))
    api(project(":core:ai"))
}
