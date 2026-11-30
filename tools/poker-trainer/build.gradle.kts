plugins {
    id("circolo.kotlin.library")
    application
}

dependencies {
    implementation(project(":games:poker:ai"))
}

application {
    mainClass.set("io.github.lwb89dev.circolo.trainer.TrainerKt")
    applicationDefaultJvmArgs = listOf("-Xmx6g", "-XX:+UseParallelGC")
}
