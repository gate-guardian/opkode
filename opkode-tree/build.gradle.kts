description =
    "ASM Tree API analysis, instruction traversal, and declarative pattern rewriting for Opkode."

plugins {
    id("opkode.library")
}

dependencies {
    api(projects.opkodeCore)
    api(libs.asm.tree)

    testImplementation(projects.opkodeUtil)
    testImplementation(testFixtures(projects.opkodeCore))
}
