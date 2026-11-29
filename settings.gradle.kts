pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "TMM-Droid-Ultimate"

include(":app")
include(":core:model")
include(":core:database")
include(":core:vfs")
include(":core:mediainfo")
include(":core:nfo")
include(":core:scraper")
include(":core:renamer")
include(":core:subtitles")
include(":core:sync")
include(":core:server")
include(":core:ui")
include(":feature:movies")
include(":feature:moviesets")
include(":feature:tvshows")
include(":feature:renamer")
include(":feature:tasks")
include(":feature:settings")
