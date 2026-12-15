pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "opkode"

include(
    ":opkode-core",
    ":opkode-commons",
    ":opkode-tree",
    ":opkode-util",
    ":opkode-bom",
    ":opkode-test-fixtures",
)
