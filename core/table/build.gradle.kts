plugins {
    id("circolo.android.compose")
    id("circolo.serialization")
}

android {
    namespace = "io.github.lwb89dev.circolo.table"
    resourcePrefix = "table_"
}

dependencies {
    api(project(":core:ai"))
    api(project(":core:design"))
    api(project(":core:persistence"))
    api(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
}
