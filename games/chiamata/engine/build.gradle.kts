plugins {
    id("circolo.kotlin.library")
}

dependencies {
    api(project(":core:engine"))
    // Values, ranking and the trick are those of Briscola.
    api(project(":games:briscola:engine"))
}
