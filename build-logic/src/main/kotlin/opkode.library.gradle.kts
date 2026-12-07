import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation
import java.net.URI

plugins {
    id("opkode.kotlin-base")
    id("org.jetbrains.dokka")
    id("org.jetbrains.kotlinx.kover")
    id("opkode.publish")
}

kotlin {
    explicitApi()

    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()
}

dokka {
    dokkaSourceSets.configureEach {
        jdkVersion.set(8)
        sourceLink {
            localDirectory.set(project.file("src/main/kotlin"))
            remoteUrl.set(
                URI("https://github.com/gate-guardian/opkode/blob/main/${project.name}/src/main/kotlin"),
            )
            remoteLineSuffix.set("#L")
        }
    }
}

mavenPublishing {
    configure(
        KotlinJvm(
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
        ),
    )
}
