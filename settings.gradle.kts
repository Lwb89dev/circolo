pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

// Nome provvisorio: l'identità definitiva del progetto non è ancora stata decisa.
rootProject.name = "circolo"

include(":app")

include(":core:cards")
include(":core:engine")
include(":core:ai")
include(":core:design")
include(":core:persistence")

include(":games:scopa:engine")
include(":games:scopa:ai")
include(":games:scopa:ui")

include(":features:home")
include(":features:onboarding")
include(":features:collection")
include(":features:statistics")
include(":features:settings")

include(":tools:ai-benchmark")
