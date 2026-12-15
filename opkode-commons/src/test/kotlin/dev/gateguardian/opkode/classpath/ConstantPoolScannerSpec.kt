package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.buildClass
import dev.gateguardian.opkode.buildModule
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.Handles
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.ModuleRequireAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import java.nio.file.Files
import java.util.Comparator

class ConstantPoolScannerSpec :
    FunSpec({
        test("ConstantPoolScanner extracts classes, fields, methods, descriptors, and unwraps arrays") {
            val hostName = InternalName("example/scan/ScannerHost")
            val targetName = InternalName("example/scan/TargetBean")
            val ifaceName = InternalName("example/scan/RunnableApi")
            val paramTypeName = InternalName("example/scan/ArgType")
            val arrayElemName = InternalName("example/scan/ElemType")
            val bsmOwner = InternalName("example/scan/BsmFactory")
            val listName = InternalName.of<List<*>>()

            val fieldRef = FieldRef(targetName, "count", TypeDescriptor.Int)
            val virtualMethod =
                MethodRef(
                    targetName,
                    "compute",
                    MethodDescriptor.of(TypeDescriptor.String, paramTypeName.toTypeDescriptor()),
                )
            val ifaceMethod = MethodRef(ifaceName, "run", MethodDescriptor.VoidNoArgs, isInterface = true)
            val bsmHandle =
                Handles.invokeStatic(
                    bsmOwner,
                    "bsm",
                    MethodDescriptor.of(
                        TypeDescriptor.Object,
                        TypeDescriptor.Object,
                        TypeDescriptor.String,
                        TypeDescriptor.Object,
                    ),
                )

            val bytes =
                ClassWriter(0).run {
                    buildClass(hostName, interfaces = listOf(listName)) {
                        field("items", TypeDescriptor.arrayOf<String>(), FieldAccess.Private)
                        field("primArr", TypeDescriptor("[I"), FieldAccess.Private)
                        method(
                            "exercise",
                            MethodDescriptor.of(TypeDescriptor.Void, arrayElemName.toTypeDescriptor().arrayOf(2)),
                        ) {
                            getField(fieldRef)
                            pop()
                            newArray(arrayElemName.toTypeDescriptor())
                            pop()
                            newArray(TypeDescriptor.Int)
                            pop()
                            invokeVirtual(virtualMethod)
                            pop()
                            invokeInterface(ifaceMethod)
                            invokeDynamic(
                                "dynCall",
                                MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int),
                                bsmHandle,
                            )
                            pop()
                            returnVoid()
                        }
                    }
                    toByteArray()
                }

            val deps = ConstantPoolScanner.scan(bytes)
            deps.className shouldBe hostName
            deps.referencedClasses.contains(hostName) shouldBe false
            deps.referencedClasses shouldContain targetName
            deps.referencedClasses shouldContain ifaceName
            deps.referencedClasses shouldContain paramTypeName
            deps.referencedClasses shouldContain arrayElemName
            deps.referencedClasses shouldContain bsmOwner
            deps.referencedClasses shouldContain listName
            deps.referencedClasses shouldContain InternalName.String
            deps.referencedClasses shouldContain InternalName.Object
            deps.fieldRefs shouldContain fieldRef
            deps.methodRefs shouldContain virtualMethod
            deps.methodRefs shouldContain ifaceMethod

            // Equals / hashCode / toString contract
            val deps2 = ConstantPoolScanner.scan(bytes)
            deps shouldBe deps2
            deps.hashCode() shouldBe deps2.hashCode()
            deps.toString().contains("ScannerHost") shouldBe true
        }

        test("ConstantPoolScanner scans module-info modules/packages and ClassFileSource/ClassPath helpers") {
            val moduleBytes =
                ClassWriter(0).run {
                    buildModule("example.scanner.mod", version = "1.0") {
                        requires("java.logging", ModuleRequireAccess.None)
                        exports("example/scanner/api")
                    }
                    toByteArray()
                }
            val moduleDeps = ConstantPoolScanner.scan(moduleBytes)
            moduleDeps.className shouldBe InternalName("module-info")
            moduleDeps.referencedModules shouldContain "java.logging"
            moduleDeps.referencedPackages shouldContain "example/scanner/api"

            val aName = InternalName("example/cp/Alpha")
            val bName = InternalName("example/cp/Beta")
            val aBytes =
                ClassWriter(0).run {
                    buildClass(aName) { defaultConstructor() }
                    toByteArray()
                }
            val bBytes =
                ClassWriter(0).run {
                    buildClass(bName, superName = aName) { defaultConstructor() }
                    toByteArray()
                }

            val src = ClassFileSource.ofBytes(mapOf(aName to aBytes))
            src.scanDependencies(aName).shouldNotBeNull().referencedClasses shouldContain InternalName.Object
            src.scanDependencies(bName).shouldBeNull()

            val dir = Files.createTempDirectory("opkode-scan-cp")
            try {
                listOf(aName to aBytes, bName to bBytes).forEach { (n, b) ->
                    val p = dir.resolve("${n.value}.class")
                    Files.createDirectories(p.parent)
                    Files.write(p, b)
                }
                ClassPath.ofDirectory(dir).use { cp ->
                    val allDeps = cp.scanAllDependencies()
                    allDeps.keys.shouldContainExactlyInAnyOrder(aName, bName)
                    allDeps.getValue(bName).referencedClasses shouldContain aName
                }
            } finally {
                Files.walk(dir).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }

            ClassPath.ofJrt().use { jrt ->
                val stringDeps = jrt.scanDependencies(InternalName.String).shouldNotBeNull()
                stringDeps.referencedClasses shouldContain InternalName.Object
            }
        }
    })
