description =
    "ASM Tree API analysis, instruction traversal, declarative pattern rewriting, and optional JSR inlining for Opkode."

plugins {
    id("opkode.library")
}

dependencies {
    api(projects.opkodeCore)
    api(projects.opkodeCommons)
    api(libs.asm.tree)
    compileOnly(libs.asm.commons)

    testImplementation(libs.asm.commons)
    testImplementation(projects.opkodeUtil)
    testImplementation(projects.opkodeTestFixtures)
}
