pluginManagement {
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
        ivy {
            url = uri("https://github.com/chris-straka/ccez-lang-core/releases/download")
            patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("uk.ccez", "words-client") }
        }
        ivy {
            url = uri("https://github.com/chris-straka/ccez-words-android/releases/download")
            patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeModule("uk.ccez", "words-offline") }
        }
    }
}
rootProject.name = "ccez-launcher"
include(":app")
include(":macrobenchmark")
