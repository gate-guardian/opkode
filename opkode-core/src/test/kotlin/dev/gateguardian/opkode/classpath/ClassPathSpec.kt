package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.toHierarchy
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.util.jar.Attributes
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ClassPathSpec :
    FunSpec({
        test("ClassVersion.currentRuntime returns Java 8 or newer") {
            (ClassVersion.currentRuntime() >= ClassVersion.Java8).shouldBeTrue()
        }

        test("ClassFileSource factories, TCCL default, + composition, and hierarchy bridges") {
            val fooName = InternalName("example/src/Foo")
            val barName = InternalName("example/src/Bar")
            val fooBytes = generateStubClass(fooName)
            val barBytes = generateStubClass(barName, superName = fooName)

            ClassFileSource.Empty.readBytes(fooName).shouldBeNull()
            ClassFileSource.Empty.openStream(fooName).shouldBeNull()
            (ClassFileSource.Empty + ClassFileSource.Empty) shouldBeSameInstanceAs ClassFileSource.Empty

            val bytesSource = ClassFileSource.ofBytes(mapOf(fooName to fooBytes))
            (ClassFileSource.Empty + bytesSource) shouldBeSameInstanceAs bytesSource
            (bytesSource + ClassFileSource.Empty) shouldBeSameInstanceAs bytesSource
            bytesSource.readBytes(fooName).shouldNotBeNull()
            bytesSource.readBytes(InternalName("[I")).shouldBeNull()
            bytesSource.openStream(fooName)?.use { it.readBytes().size } shouldBe fooBytes.size

            var closed = false
            val streamSource =
                ClassFileSource.ofStream { name ->
                    if (name == barName) {
                        object : ByteArrayInputStream(barBytes) {
                            override fun close() {
                                closed = true
                                super.close()
                            }
                        }
                    } else {
                        null
                    }
                }
            val combined = bytesSource + streamSource
            combined.readBytes(barName).shouldNotBeNull()
            closed.shouldBeTrue()

            val hierarchy = combined.toHierarchy()
            hierarchy.isSubTypeOf(barName, fooName).shouldBeTrue()
            combined.toHierarchy(lenient = true).isLenient.shouldBeTrue()

            // TCCL default resolution and null fallback
            val tcclName = InternalName("example/src/TcclOnly")
            val tcclBytes = generateStubClass(tcclName)
            val customLoader =
                object : ClassLoader(ClassFileSource::class.java.classLoader) {
                    override fun getResourceAsStream(name: String): InputStream? =
                        if (name ==
                            "${tcclName.value}.class"
                        ) {
                            ByteArrayInputStream(tcclBytes)
                        } else {
                            super.getResourceAsStream(name)
                        }
                }
            val previous = Thread.currentThread().contextClassLoader
            try {
                Thread.currentThread().contextClassLoader = customLoader
                ClassFileSource.ofClassLoader().readBytes(tcclName).shouldNotBeNull()
                Thread.currentThread().contextClassLoader = null
                ClassFileSource.ofClassLoader().readBytes(InternalName.String).shouldNotBeNull()
                ClassFileSource.ofClassLoader(null).readBytes(tcclName).shouldBeNull()
                ClassFileSource.ofClassLoader(null).readBytes(InternalName.String).shouldNotBeNull()
            } finally {
                Thread.currentThread().contextClassLoader = previous
            }
        }

        test("ClassPath.ofDirectory and ClassFileSource.ofDirectory enumerate classes and guard traversal") {
            val fooName = InternalName("example/disk/Foo")
            val fooBytes = generateStubClass(fooName)
            val tempDir = Files.createTempDirectory("opkode-cp-dir")
            try {
                val fooPath = tempDir.resolve("example/disk/Foo.class")
                val modInfoPath = tempDir.resolve("module-info.class")
                val metaPath = tempDir.resolve("META-INF/versions/17/example/disk/Ignored.class")
                Files.createDirectories(fooPath.parent)
                Files.createDirectories(metaPath.parent)
                Files.write(fooPath, fooBytes)
                Files.write(modInfoPath, generateStubClass(InternalName("module-info")))
                Files.write(metaPath, fooBytes)

                ClassFileSource.ofDirectory(tempDir).readBytes(fooName).shouldNotBeNull()
                ClassFileSource.ofDirectory(tempDir).readBytes(InternalName("[I")).shouldBeNull()

                ClassPath.ofDirectory(tempDir).use { cp ->
                    cp.readBytes(fooName).shouldNotBeNull()
                    cp.entries().shouldContainExactlyInAnyOrder(fooName)
                }
            } finally {
                tempDir.toFile().deleteRecursively()
            }
        }

        test("ClassPath.ofJar and ClassFileSource.ofZipFile honor Multi-Release JAR (JEP 238)") {
            val multiName = InternalName("example/mr/Multi")
            val v17OnlyName = InternalName("example/mr/V17Only")
            val baseSuper = InternalName("example/mr/BaseParent")
            val v17Super = InternalName("example/mr/V17Parent")
            val v21Super = InternalName("example/mr/V21Parent")

            val mrJarPath = Files.createTempFile("opkode-mrjar", ".jar")
            try {
                val manifest =
                    Manifest().apply {
                        mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
                        mainAttributes.putValue("Multi-Release", "true")
                    }
                ZipOutputStream(Files.newOutputStream(mrJarPath)).use { zos ->
                    zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                    manifest.write(zos)
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("${multiName.value}.class"))
                    zos.write(generateStubClass(multiName, superName = baseSuper))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("META-INF/versions/17/${multiName.value}.class"))
                    zos.write(generateStubClass(multiName, superName = v17Super))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("META-INF/versions/17/${v17OnlyName.value}.class"))
                    zos.write(generateStubClass(v17OnlyName))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("META-INF/versions/21/${multiName.value}.class"))
                    zos.write(generateStubClass(multiName, superName = v21Super))
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry("META-INF/versions/21/module-info.class"))
                    zos.write(generateStubClass(InternalName("module-info")))
                    zos.closeEntry()
                }

                ClassPath.ofJar(mrJarPath, targetVersion = ClassVersion.Java8).use { cp8 ->
                    ClassInfo.ofBytes(cp8.readBytes(multiName)!!).superName shouldBe baseSuper
                    cp8.readBytes(v17OnlyName).shouldBeNull()
                    cp8.entries().shouldContainExactlyInAnyOrder(multiName)
                }
                ClassPath.ofJar(mrJarPath, targetVersion = ClassVersion.Java17).use { cp17 ->
                    ClassInfo.ofBytes(cp17.readBytes(multiName)!!).superName shouldBe v17Super
                    cp17.readBytes(v17OnlyName).shouldNotBeNull()
                    cp17.entries().shouldContainExactlyInAnyOrder(multiName, v17OnlyName)
                }
                ClassPath.ofJar(mrJarPath, targetVersion = ClassVersion.Java21).use { cp21 ->
                    ClassInfo.ofBytes(cp21.readBytes(multiName)!!).superName shouldBe v21Super
                }
                ZipFile(mrJarPath.toFile()).use { zip ->
                    val zipSrc = ClassFileSource.ofZipFile(zip, targetVersion = ClassVersion.Java17)
                    ClassInfo.ofBytes(zipSrc.readBytes(multiName)!!).superName shouldBe v17Super
                    zipSrc.readBytes(InternalName("[Ljava/lang/String;")).shouldBeNull()
                }
            } finally {
                Files.deleteIfExists(mrJarPath)
            }
        }

        test("ClassPath.ofJmod reads classes/ entries from .jmod archives") {
            val jmodClass = InternalName("example/jmod/ModClass")
            val jmodPath = Files.createTempFile("opkode-mod", ".jmod")
            try {
                ZipOutputStream(Files.newOutputStream(jmodPath)).use { zos ->
                    zos.putNextEntry(ZipEntry("classes/${jmodClass.value}.class"))
                    zos.write(generateStubClass(jmodClass))
                    zos.closeEntry()
                    zos.putNextEntry(ZipEntry("classes/module-info.class"))
                    zos.write(generateStubClass(InternalName("module-info")))
                    zos.closeEntry()
                }
                ClassPath.ofJmod(jmodPath).use { cp ->
                    cp.readBytes(jmodClass).shouldNotBeNull()
                    cp.readBytes(InternalName("[I")).shouldBeNull()
                    cp.entries().shouldContainExactlyInAnyOrder(jmodClass)
                }
            } finally {
                Files.deleteIfExists(jmodPath)
            }

            val javaBaseJmod = Paths.get(System.getProperty("java.home"), "jmods", "java.base.jmod")
            if (Files.isRegularFile(javaBaseJmod)) {
                ClassPath.ofJmod(javaBaseJmod).use { baseJmod ->
                    ClassInfo.ofBytes(baseJmod.readBytes(InternalName.String)!!).name shouldBe InternalName.String
                }
            }
        }

        test("ClassPath.ofJrt and ofJdkHome resolve platform classes without closing default jrt:/") {
            ClassPath.ofJrt().use { jrt ->
                ClassInfo.ofBytes(jrt.readBytes(InternalName.String)!!).name shouldBe InternalName.String
                ClassInfo.ofBytes(jrt.readBytes(InternalName.Record)!!).name shouldBe InternalName.Record
                jrt.readBytes(InternalName("does/not/Exist")).shouldBeNull()
                val entries = jrt.entries()
                entries shouldContain InternalName.String
                entries.contains(InternalName("module-info")).shouldBeFalse()
            }

            // Second open proves close() did not close the shared default jrt:/ filesystem
            ClassPath.ofJrt().use { jrt2 ->
                jrt2.readBytes(InternalName.Object).shouldNotBeNull()
            }

            val javaHome = Paths.get(System.getProperty("java.home"))
            ClassPath.ofJdkHome(javaHome).use { jdk ->
                jdk.readBytes(InternalName.String).shouldNotBeNull()
            }

            // Synthetic JDK 8 layout (jre/lib/rt.jar + extra.jar)
            val fakeJdk8 = Files.createTempDirectory("opkode-jdk8")
            try {
                val jreLib = fakeJdk8.resolve("jre/lib")
                Files.createDirectories(jreLib)
                val rtClass = InternalName("java/lang/FakeRt")
                val extClass = InternalName("javax/FakeExt")
                writeSingleClassJar(jreLib.resolve("rt.jar"), rtClass)
                writeSingleClassJar(jreLib.resolve("ext.jar"), extClass)

                ClassPath.of(fakeJdk8).use { cp ->
                    cp.readBytes(rtClass).shouldNotBeNull()
                    cp.readBytes(extClass).shouldNotBeNull()
                    cp.entries().shouldContainExactlyInAnyOrder(rtClass, extClass)
                }
            } finally {
                fakeJdk8.toFile().deleteRecursively()
            }
        }

        test("ClassPath.ofJdkRelease reads ct.sym historical platform stubs") {
            val ctSym = Paths.get(System.getProperty("java.home"), "lib", "ct.sym")
            if (Files.isRegularFile(ctSym)) {
                ClassPath.ofJdkRelease(ClassVersion.Java8).use { jdk8 ->
                    ClassInfo.ofBytes(jdk8.readBytes(InternalName.String)!!).name shouldBe InternalName.String
                    jdk8.readBytes(InternalName.Record).shouldBeNull()
                    jdk8.entries() shouldContain InternalName.String
                }
                ClassPath.ofJdkRelease(ClassVersion.Java17).use { jdk17 ->
                    ClassInfo.ofBytes(jdk17.readBytes(InternalName.Record)!!).superName shouldBe InternalName.Object
                }
            }
        }

        test("ClassPath.of auto-detects mixed paths, combines with +, and cleans up on error") {
            ClassPath.of() shouldBeSameInstanceAs ClassPath.Empty
            (ClassPath.Empty + ClassPath.Empty) shouldBeSameInstanceAs ClassPath.Empty

            val dirClass = InternalName("example/mix/DirOnly")
            val jarClass = InternalName("example/mix/JarOnly")
            val dir = Files.createTempDirectory("opkode-mix-dir")
            val jar = Files.createTempFile("opkode-mix-jar", ".jar")
            try {
                val dirFile = dir.resolve("${dirClass.value}.class")
                Files.createDirectories(dirFile.parent)
                Files.write(dirFile, generateStubClass(dirClass))
                writeSingleClassJar(jar, jarClass)

                ClassPath.of(dir, jar).use { combined ->
                    combined.readBytes(dirClass).shouldNotBeNull()
                    combined.readBytes(jarClass).shouldNotBeNull()
                    combined.entries().shouldContainExactlyInAnyOrder(dirClass, jarClass)
                }

                shouldThrow<IllegalArgumentException> {
                    ClassPath.of(jar, dir.resolve("missing.jar"))
                }
            } finally {
                dir.toFile().deleteRecursively()
                Files.deleteIfExists(jar)
            }
        }
    })

private fun generateStubClass(
    name: InternalName,
    superName: InternalName = InternalName.Object,
): ByteArray {
    val cw = ClassWriter(0)
    cw.visit(
        Opcodes.V1_8,
        (ClassAccess.Public + ClassAccess.Super).raw,
        name.value,
        null,
        superName.value,
        null,
    )
    cw.visitEnd()
    return cw.toByteArray()
}

private fun writeSingleClassJar(
    jarPath: java.nio.file.Path,
    className: InternalName,
) {
    ZipOutputStream(Files.newOutputStream(jarPath)).use { zos ->
        zos.putNextEntry(ZipEntry("${className.value}.class"))
        zos.write(generateStubClass(className))
        zos.closeEntry()
    }
}
