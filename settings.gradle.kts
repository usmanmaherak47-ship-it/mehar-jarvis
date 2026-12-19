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

rootProject.name = "MeharJarvisAI"

include(
    ":app",
    ":core",
    ":core-security",
    ":core-network",
    ":core-database",
    ":ai-gemini",
    ":voice-engine",
    ":speech-recognition",
    ":owner-memory",
    ":agent-engine",
    ":phone-automation",
    ":screen-vision",
    ":browser",
    ":dashboard",
    ":integrations",
    ":settings"
)
