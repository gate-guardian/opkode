description = "Zero-overhead Kotlin JVMS type models and streaming ASM bytecode DSL."

plugins {
    id("opkode.library")
}

dependencies {
    api(libs.asm)

    testImplementation(projects.opkodeUtil)
    testImplementation(projects.opkodeTestFixtures)
}
