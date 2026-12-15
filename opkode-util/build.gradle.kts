description =
    "Non-reflective bytecode verification, disassembly, and in-memory class loading utilities for ASM and Opkode."

plugins {
    id("opkode.library")
}

dependencies {
    api(projects.opkodeCore)
    api(libs.asm.util)
    api(libs.asm.tree)

    testImplementation(testFixtures(projects.opkodeCore))
}
