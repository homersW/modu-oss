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
    }
}

rootProject.name = "modu"

include(":app")

include(":core:model")
include(":core:database")
include(":core:data")
include(":core:designsystem")
include(":core:storage")

include(":parser:txt")
include(":parser:epub")
include(":engine:archive")
include(":engine:reader")

include(":feature:bookshelf")
include(":feature:reader")
include(":feature:settings")
include(":feature:backup")
