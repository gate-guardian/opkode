plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    id("opkode.spotless")
    alias(libs.plugins.dokka)
    alias(libs.plugins.kover)
}

group = providers.gradleProperty("GROUP").get()

version = providers.gradleProperty("VERSION_NAME").get()

val libraries = listOf(projects.opkodeCore, projects.opkodeTree, projects.opkodeUtil)
val publishedModules = libraries + projects.opkodeBom

dependencies {
    for (library in libraries) {
        dokka(library)
        kover(library)
    }
}

dokka {
    moduleName.set("opkode")
    moduleVersion.set(providers.gradleProperty("VERSION_NAME"))
    dokkaPublications.html {
        outputDirectory.set(layout.buildDirectory.dir("dokka/html"))
    }
}

kover {
    reports {
        total {
            xml {
                onCheck = false
            }
            html {
                onCheck = false
            }
        }
    }
}

spotless {
    kotlin { target("build-logic/src/**/*.kt") }
    kotlinGradle { target("*.gradle.kts", "build-logic/*.gradle.kts", "build-logic/src/**/*.gradle.kts") }
}

tasks.register("buildDocs") {
    group = "documentation"
    description = "Generate aggregated Dokka HTML API documentation."
    dependsOn(":dokkaGeneratePublicationHtml")
}

tasks.register("coverageReport") {
    group = "verification"
    description = "Generate aggregated Kover HTML and XML coverage reports."
    dependsOn(":koverHtmlReport", ":koverXmlReport")
}

tasks.register("verifyAll") {
    group = "verification"
    description = "Run all checks, aggregated Dokka HTML generation, and Kover XML coverage reporting."
    dependsOn("check", publishedModules.map { "${it.path}:check" })
    dependsOn(":dokkaGeneratePublicationHtml", ":koverXmlReport")
}

tasks.register<Exec>("installGitHooks") {
    group = "opkode"
    description = "Configure Git to use repository-managed hooks in .githooks/."
    commandLine("git", "config", "core.hooksPath", ".githooks")
}

val privateRepoUrl =
    providers
        .gradleProperty("privateRepoUrl")
        .orElse(providers.environmentVariable("PRIVATE_MAVEN_URL"))
        .orNull
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

tasks.register("publishToPrivateRepository") {
    group = "publishing"
    description = "Publish all public modules and BOM to the configured private Maven repository."
    if (privateRepoUrl != null) {
        dependsOn(publishedModules.map { "${it.path}:publishAllPublicationsToPrivateRepository" })
    } else {
        doLast {
            throw GradleException(
                "Private repository URL is not configured. " +
                    "Provide -PprivateRepoUrl=<url>, ORG_GRADLE_PROJECT_privateRepoUrl, or PRIVATE_MAVEN_URL."
            )
        }
    }
}
