plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":games:burraco:engine"))
    api(project(":core:ai"))
}
