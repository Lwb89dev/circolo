// Room con KSP. Gli schemi esportati servono a scrivere e verificare le migrazioni.
plugins {
    id("com.google.devtools.ksp")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    "implementation"(libs.findLibrary("androidx-room-runtime").get())
    "implementation"(libs.findLibrary("androidx-room-ktx").get())
    "ksp"(libs.findLibrary("androidx-room-compiler").get())
}
