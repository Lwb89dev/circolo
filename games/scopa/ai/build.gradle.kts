plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":games:scopa:engine"))
    api(project(":core:ai"))
}
