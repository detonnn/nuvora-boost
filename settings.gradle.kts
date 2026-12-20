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

rootProject.name = "NuvoraBoost"

include(
    ":app",
    ":core",
    ":domain",
    ":data",
    ":features:dashboard",
    ":features:ram",
    ":features:storage",
    ":features:battery",
    ":features:apps",
    ":features:gaming",
    ":features:analyzer",
    ":features:history",
    ":features:settings"
)
