description =
    "Classpath containers, non-reflective class hierarchy resolution, constant-pool dependency scanning, and frame-computing writers for Opkode."

plugins {
    id("opkode.library")
}

dependencies {
    api(projects.opkodeCore)

    testImplementation(projects.opkodeUtil)
    testImplementation(projects.opkodeTestFixtures)
}
