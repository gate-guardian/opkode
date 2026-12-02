description = "Zero-overhead Kotlin type models and streaming MethodVisitor primitives for ASM."

plugins {
    id("opkode.library")
}

dependencies {
    api(libs.asm)

    testImplementation(projects.opkodeTest)
    testImplementation(projects.opkodeTestFixtures)
}
