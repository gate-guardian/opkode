import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("opkode.spotless")
    id("dev.detekt")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.withType<JavaCompile>().configureEach {
    if (name == "compileJava") {
        options.release.set(8)
        options.compilerArgs.add("-Xlint:-options")
    } else {
        options.release.set(17)
    }
}

kotlin {
    compilerOptions {
        apiVersion.set(KotlinVersion.KOTLIN_2_2)
        languageVersion.set(KotlinVersion.KOTLIN_2_2)
        jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
    }
}

tasks.withType<KotlinJvmCompile>().configureEach {
    val main = name == "compileKotlin"
    compilerOptions {
        jvmTarget.set(if (main) JvmTarget.JVM_1_8 else JvmTarget.JVM_17)
        if (main) freeCompilerArgs.add("-Xjdk-release=8")
    }
}

dependencies {
    "testImplementation"(libs.findLibrary("kotest-runner-junit5").get())
    "testImplementation"(libs.findLibrary("kotest-assertions-core").get())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

detekt {
    buildUponDefaultConfig.set(true)
    parallel.set(true)
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}
