plugins {
    id("java-platform")
    id("opkode.publish")
    id("com.diffplug.spotless")
}

description = "Bill of Materials (BOM) aligning all published Opkode module versions."

mavenPublishing {
    configure(
        com.vanniktech.maven.publish
            .JavaPlatform(),
    )
}

dependencies {
    constraints {
        api(projects.opkodeCore)
        api(projects.opkodeCommons)
        api(projects.opkodeTree)
        api(projects.opkodeUtil)
    }
}

spotless {
    kotlinGradle {
        target("*.gradle.kts")
        targetExclude("build/**/*.kts")
        ktlint(libs.versions.ktlint.get())
    }
}
