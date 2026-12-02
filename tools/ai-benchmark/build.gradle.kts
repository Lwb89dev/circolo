plugins {
    id("circolo.kotlin.library")
    application
}

dependencies {
    implementation(project(":games:scopa:ai"))
    implementation(project(":games:briscola:ai"))
    implementation(project(":games:tressette:ai"))
    implementation(project(":games:setteemezzo:ai"))
    implementation(project(":games:scala40:ai"))
    implementation(project(":games:burraco:ai"))
    implementation(project(":games:chiamata:ai"))
    implementation(project(":games:poker:ai"))
    implementation(libs.kotlinx.serialization.json)
}

application {
    mainClass.set("io.github.lwb89dev.circolo.benchmark.BenchmarkKt")
    applicationDefaultJvmArgs = listOf("-Xmx2g")
}
