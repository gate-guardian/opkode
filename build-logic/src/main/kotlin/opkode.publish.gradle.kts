plugins {
    id("maven-publish")
    id("com.vanniktech.maven.publish")
}

group = providers.gradleProperty("GROUP").get()
version = providers.gradleProperty("VERSION_NAME").get()

mavenPublishing {
    coordinates(group.toString(), project.name, version.toString())
    publishToMavenCentral(automaticRelease = true)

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

val privateRepoUrl =
    providers
        .gradleProperty("privateRepoUrl")
        .orElse(providers.environmentVariable("PRIVATE_MAVEN_URL"))
        .orNull
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

if (privateRepoUrl != null) {
    val privateRepoUsername =
        providers
            .gradleProperty("privateRepoUsername")
            .orElse(providers.environmentVariable("PRIVATE_MAVEN_USERNAME"))
            .orNull
            ?.takeIf { it.isNotBlank() }
    val privateRepoPassword =
        providers
            .gradleProperty("privateRepoPassword")
            .orElse(providers.environmentVariable("PRIVATE_MAVEN_PASSWORD"))
            .orNull
            ?.takeIf { it.isNotBlank() }
    val allowInsecure =
        providers
            .gradleProperty("privateRepoAllowInsecureProtocol")
            .orElse(providers.environmentVariable("PRIVATE_MAVEN_ALLOW_INSECURE_PROTOCOL"))
            .map { it.equals("true", ignoreCase = true) }
            .orElse(false)
            .get()

    publishing {
        repositories {
            maven {
                name = "private"
                url = uri(privateRepoUrl)
                isAllowInsecureProtocol = allowInsecure
                if (privateRepoUsername != null || privateRepoPassword != null) {
                    credentials {
                        username = privateRepoUsername
                        password = privateRepoPassword
                    }
                }
            }
        }
    }
}
