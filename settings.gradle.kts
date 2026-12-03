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

rootProject.name = "SavingsTracker"

include(":app")
include(":data")
include(":domain")
include(":ui")

// Gradle project paths stay :app/:data/:domain/:ui; only the folders move.
project(":app").projectDir = file("modules/app")
project(":data").projectDir = file("modules/data")
project(":domain").projectDir = file("modules/domain")
project(":ui").projectDir = file("modules/ui")
