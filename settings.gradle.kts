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

rootProject.name = "circolo"

include(":app")

include(":core:cards")
include(":core:engine")
include(":core:ai")
include(":core:design")
include(":core:audio")
include(":core:persistence")
include(":core:table")
include(":core:nostr")
include(":core:account")
include(":core:multiplayer")

include(":games:scopa:engine")
include(":games:scopa:ai")
include(":games:scopa:ui")
include(":games:briscola:engine")
include(":games:briscola:ai")
include(":games:briscola:ui")
include(":games:tressette:engine")
include(":games:tressette:ai")
include(":games:tressette:ui")
include(":games:setteemezzo:engine")
include(":games:setteemezzo:ai")
include(":games:setteemezzo:ui")
include(":games:scala40:engine")
include(":games:scala40:ai")
include(":games:scala40:ui")
include(":games:burraco:engine")
include(":games:burraco:ai")
include(":games:burraco:ui")
include(":games:chiamata:engine")
include(":games:chiamata:ai")
include(":games:chiamata:ui")
include(":games:poker:engine")
include(":games:poker:ai")
include(":games:poker:ui")
include(":games:mahjong")
include(":games:mercante")
include(":games:board")
include(":games:dama")
include(":games:scacchi")
include(":games:backgammon")

include(":features:home")
include(":features:onboarding")
include(":features:collection")
include(":features:statistics")
include(":features:settings")
include(":features:online")

include(":tools:ai-benchmark")
include(":tools:poker-trainer")
include(":tools:relay-probe")
