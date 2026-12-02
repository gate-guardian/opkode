description =
    "Non-reflective bytecode verification, in-memory class loading, and disassembly utilities for ASM and Opkode."

plugins {
    id("opkode.library")
}

dependencies {
    api(projects.opkodeCore)
    api(libs.asm.util)
    api(libs.asm.tree)

    testImplementation(projects.opkodeTestFixtures)
}
