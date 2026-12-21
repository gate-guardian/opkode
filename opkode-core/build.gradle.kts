description =
    "Zero-overhead Kotlin JVMS type models, classpath containers, non-reflective class hierarchy resolution, " +
        "and streaming ASM bytecode DSL."

plugins {
    id("opkode.library")
    `java-test-fixtures`
}

dependencies {
    api(libs.asm)

    testFixturesApi(libs.asm)
    testFixturesApi(libs.asm.tree)

    testImplementation(projects.opkodeUtil)
}
