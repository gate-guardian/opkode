description = "ASM Tree API analysis, instruction traversal, JSR inlining, and class hierarchy utilities."

plugins {
    id("opkode.library")
}

dependencies {
    api(projects.opkodeCore)
    api(libs.asm.tree)
    implementation(libs.asm.commons)

    testImplementation(projects.opkodeTest)
    testImplementation(projects.opkodeTestFixtures)
}
