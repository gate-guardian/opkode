plugins {
    id("com.vanniktech.maven.publish")
}

group = providers.gradleProperty("GROUP").get()
version = providers.gradleProperty("VERSION_NAME").get()

mavenPublishing {
    coordinates(group.toString(), project.name, version.toString())
    publishToMavenCentral()

    val hasSigningKey =
        providers.gradleProperty("signingInMemoryKey").isPresent ||
            providers.gradleProperty("signing.keyId").isPresent ||
            providers.environmentVariable("ORG_GRADLE_PROJECT_signingInMemoryKey").isPresent
    if (hasSigningKey) {
        signAllPublications()
    }

    pom {
        name.set(project.name)
        description.set(
            provider {
                project.description ?: "Opkode JVM bytecode library module (${project.name})."
            },
        )
        inceptionYear.set("2026")
        url.set("https://github.com/gate-guardian/opkode")

        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/license/mit")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("gate-guardian")
                name.set("Gate Guardian")
                email.set("me@gateguardian.dev")
                url.set("https://github.com/gate-guardian")
            }
        }

        scm {
            url.set("https://github.com/gate-guardian/opkode")
            connection.set("scm:git:https://github.com/gate-guardian/opkode.git")
            developerConnection.set("scm:git:ssh://git@github.com/gate-guardian/opkode.git")
        }
    }
}
