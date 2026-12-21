package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import dev.gateguardian.opkode.util.VerificationOptions
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode

class BuildClassesSpec :
    FunSpec({
        val pkg = "dev/gateguardian/opkode/dsl/batch"

        fun className(name: String) = InternalName("$pkg/$name")

        test("buildClass emits verifiable bytes computing frames and runs square end-to-end") {
            val bytes =
                buildClass(className("Math")) {
                    defaultConstructor()
                    method(
                        "square",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        val x by param(0)
                        load(x)
                        dup<Int>()
                        mul<Int>()
                        returnValue()
                    }
                }

            val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(bytes))
            clazz.getMethod("square", Int::class.javaPrimitiveType).invoke(null, 7) shouldBe 49
        }

        test("buildClass merges self-referential frames without manual withSelf wiring") {
            val self = className("SelfRef")
            val bytes =
                buildClass(self) {
                    defaultConstructor()
                    method(
                        "pick",
                        MethodDescriptor.of(self.toTypeDescriptor(), TypeDescriptor.Boolean),
                    ) {
                        val b by param(0)
                        load(b)
                        ifThenElse(
                            thenBlock = { loadThis() },
                            elseBlock = {
                                newObject(self)
                                dup()
                                invokeSpecial(self, "<init>", MethodDescriptor.VoidNoArgs)
                            },
                        )
                        returnValue()
                    }
                }

            BytecodeVerifier.verify(bytes)
            ClassReader(bytes).className shouldBe self.value
        }

        test("buildInterface, buildEnum, buildRecord, buildAnnotation and buildModule emit their kinds") {
            val iface = className("KindIface")
            BytecodeVerifier.verify(
                buildInterface(iface) {
                    abstractMethod("id", MethodDescriptor.of(TypeDescriptor.Int))
                }
            )

            val en = className("KindEnum")
            BytecodeVerifier.verify(buildEnum(en) {})

            val rec = className("KindRec")
            BytecodeVerifier.verify(
                buildRecord(rec) {
                    component("x", TypeDescriptor.Int)
                }
            )

            val ann = className("KindAnn")
            BytecodeVerifier.verify(
                buildAnnotation(ann) {
                    abstractMethod("value", MethodDescriptor.of(TypeDescriptor.Int))
                }
            )

            val module = buildModule("dev.gateguardian.testmod") {}
            ClassReader(module).className shouldBe "module-info"

            ClassReader(buildInterface(iface) {}).access and Opcodes.ACC_INTERFACE shouldBe Opcodes.ACC_INTERFACE
        }

        test("buildClasses emits declared classes in build order with batch-priority hierarchy") {
            val base = ClassInfo(className("Base"))
            val derived = ClassInfo(className("Derived"), superName = base.name)
            val sibling = ClassInfo(className("Sibling"), superName = base.name)

            val classes =
                buildClasses(ClassHierarchy.Empty) {
                    declare(base)
                    declare(derived)
                    declare(sibling)

                    // Reverse order: children before the base, each needing declared-only
                    // superclass info for frame merges and verification.
                    buildClass(derived.name, version = ClassVersion.Java17) {
                        defaultConstructor()
                        method(
                            "pick",
                            MethodDescriptor.of(base.name.toTypeDescriptor(), TypeDescriptor.Boolean),
                            MethodAccess.Public + MethodAccess.Static,
                        ) {
                            val b by param(0)
                            load(b)
                            // Merge of Derived and Sibling resolves common super = Base
                            // purely through batch declarations (neither class exists yet).
                            ifThenElse(
                                thenBlock = {
                                    newObject(derived.name)
                                    dup()
                                    invokeSpecial(derived.name, "<init>", MethodDescriptor.VoidNoArgs)
                                },
                                elseBlock = {
                                    newObject(sibling.name)
                                    dup()
                                    invokeSpecial(sibling.name, "<init>", MethodDescriptor.VoidNoArgs)
                                },
                            )
                            returnValue()
                        }
                    }
                    buildClass(sibling.name) { defaultConstructor() }
                    buildClass(base.name) { defaultConstructor() }
                }

            classes.keys.toList() shouldBe listOf(derived.name, sibling.name, base.name)
            val verifyHierarchy = ClassHierarchy.of(ClassHierarchyResolver.of(listOf(base, derived, sibling)))
            val verified = classes.mapValues { (_, bytes) ->
                BytecodeVerifier.verify(bytes, VerificationOptions(hierarchy = verifyHierarchy))
            }
            val loader = InMemoryClassLoader()
            loader.registerAll(*verified.values.toTypedArray())
            val derivedClass = loader.load(derived.name)
            derivedClass.superclass shouldBe loader.load(base.name)
            derivedClass.getMethod("pick", Boolean::class.javaPrimitiveType).invoke(null, true).javaClass shouldBe
                derivedClass
        }

        test("large batches resolve early declarations ahead of the external hierarchy") {
            val parent = className("Parent")
            val left = className("Left")
            val right = className("Right")
            val caller = className("Caller")
            val external = ClassHierarchyResolver.of(ClassInfo(left), ClassInfo(right)).toHierarchy()
            val classes =
                buildClasses(external) {
                    declare(ClassInfo(parent))
                    declare(ClassInfo(left, superName = parent))
                    declare(ClassInfo(right, superName = parent))
                    declare(ClassInfo(caller))
                    repeat(50_000) { declare(ClassInfo(className("Unused$it"))) }
                    buildClass(caller) { emitPick(left, right, parent) }
                    buildClass(parent)
                    buildClass(left)
                    buildClass(right)
                }
            verifyPick(classes, caller, left, right, parent)
        }

        test("record merges use the emitted superclass in either build order") {
            val left = className("LeftRecord")
            val right = className("RightRecord")
            val caller = className("RecordCaller")
            for (callerFirst in listOf(true, false)) {
                var calls = 0
                val classes = buildClasses {
                    declare(ClassInfo.ofRecord(left))
                    declare(ClassInfo.ofRecord(right))
                    declare(ClassInfo(caller))

                    fun buildCaller() {
                        buildClass(caller, ClassVersion.Java17) {
                            calls++
                            emitPick(left, right, InternalName.Record)
                        }
                    }
                    if (callerFirst) buildCaller()
                    buildRecord(left)
                    buildRecord(right)
                    if (!callerFirst) buildCaller()
                }
                calls shouldBe 1
                verifyPick(classes, caller, left, right, InternalName.Record)
            }
        }

        test("buildClasses supports interfaces, enums and records from declared headers") {
            val iface = ClassInfo.ofInterface(className("BatchIface"))
            val en = ClassInfo.ofEnum(className("BatchEnum"))
            val rec = ClassInfo.ofRecord(className("BatchRec"))

            val classes =
                buildClasses(ClassHierarchy.Empty) {
                    declare(iface)
                    declare(en)
                    declare(rec)
                    buildInterface(iface.name) {
                        abstractMethod("id", MethodDescriptor.of(TypeDescriptor.Int))
                    }
                    buildEnum(en.name) {}
                    buildRecord(rec.name, version = ClassVersion.Java17) {
                        component("x", TypeDescriptor.Int)
                    }
                }

            classes.keys.toList() shouldBe listOf(iface.name, en.name, rec.name)
            classes.values.forEach { BytecodeVerifier.verify(it) }
            ClassReader(classes.getValue(iface.name)).access and Opcodes.ACC_INTERFACE shouldBe Opcodes.ACC_INTERFACE
            ClassReader(classes.getValue(en.name)).access and Opcodes.ACC_ENUM shouldBe Opcodes.ACC_ENUM
            val recNode = ClassNode().also { ClassReader(classes.getValue(rec.name)).accept(it, ClassReader.SKIP_CODE) }
            recNode.recordComponents.map { it.name } shouldBe listOf("x")
        }

        test("specialized declarations match emitted headers and reject conflicting builds before the body") {
            val record = ClassInfo.ofRecord(className("Point"), listOf(InternalName.Serializable))
            val enum = ClassInfo.ofEnum(className("Color"))
            val annotation = ClassInfo.ofAnnotation(className("Marker"))
            val classes = buildClasses {
                declare(record)
                declare(enum)
                declare(annotation)
                shouldThrow<IllegalArgumentException> {
                    buildEnum(record.name) { error("Conflicting builder must fail before emission") }
                }
                buildRecord(record.name)
                buildEnum(enum.name)
                buildAnnotation(annotation.name)
            }

            for (info in listOf(record, enum, annotation)) {
                val node = ClassNode()
                ClassReader(classes.getValue(info.name)).accept(node, ClassReader.SKIP_CODE)
                node.access shouldBe info.access.raw
                node.superName shouldBe info.superName?.value
                node.interfaces shouldBe info.interfaces.map { it.value }
            }
        }

        test("batch declarations fix the class kind before any body is emitted") {
            val plain = ClassInfo(className("Plain"))
            val record = ClassInfo.ofBytes(buildRecord(className("ExistingRecord")) {})
            record.access.isRecord shouldBe false
            val classes = buildClasses {
                declare(plain)
                declare(record)
                shouldThrow<IllegalArgumentException> { buildRecord(plain.name) { error("Wrong kind") } }
                shouldThrow<IllegalArgumentException> { buildInterface(plain.name) }
                shouldThrow<IllegalArgumentException> { buildEnum(plain.name) }
                shouldThrow<IllegalArgumentException> { buildAnnotation(plain.name) }
                shouldThrow<IllegalArgumentException> { buildClass(record.name) }
                buildClass(plain.name)
                buildRecord(record.name)
            }
            classes.keys.toList() shouldBe listOf(plain.name, record.name)
        }

        test("specialized builders reject conflicting superclasses and annotation interfaces") {
            val child = ClassInfo.ofRecord(className("Child")).copy(superName = className("Base"))
            val annotation = ClassInfo.ofAnnotation(className("Marker"))
            val marker = annotation.copy(interfaces = listOf(InternalName.Serializable))
            buildClasses {
                declare(child)
                declare(marker)
                shouldThrow<IllegalArgumentException> { buildRecord(child.name) }
                shouldThrow<IllegalArgumentException> { buildAnnotation(marker.name) }
            }
        }

        test("buildClasses rejects undeclared builds, duplicate declares and outputs, and late declares") {
            val a = ClassInfo(className("A"))
            val b = ClassInfo(className("B"))

            shouldThrow<IllegalArgumentException> {
                buildClasses(ClassHierarchy.Empty) {
                    buildClass(a.name) {}
                }
            }

            shouldThrow<IllegalArgumentException> {
                buildClasses(ClassHierarchy.Empty) {
                    declare(a)
                    declare(a)
                }
            }

            shouldThrow<IllegalArgumentException> {
                buildClasses(ClassHierarchy.Empty) {
                    declare(a)
                    buildClass(a.name) {}
                    buildClass(a.name) {}
                }
            }

            shouldThrow<IllegalStateException> {
                buildClasses(ClassHierarchy.Empty) {
                    declare(a)
                    buildClass(a.name) {}
                    declare(b)
                }
            }
        }

        test("buildClasses resolves mutual references between batch classes") {
            val a = ClassInfo(className("MutA"))
            val b = ClassInfo(className("MutB"))

            val classes =
                buildClasses(ClassHierarchy.Empty) {
                    declare(a)
                    declare(b)
                    buildClass(a.name) {
                        defaultConstructor()
                        method("peer", MethodDescriptor.of(b.name.toTypeDescriptor())) {
                            newObject(b.name)
                            dup()
                            invokeSpecial(b.name, "<init>", MethodDescriptor.VoidNoArgs)
                            returnValue()
                        }
                    }
                    buildClass(b.name) {
                        defaultConstructor()
                        field("peer", a.name.toTypeDescriptor(), FieldAccess.Public)
                    }
                }

            val loader = InMemoryClassLoader()
            loader.registerAll(*classes.values.map(BytecodeVerifier::verify).toTypedArray())
            val aClass = loader.load(a.name)
            aClass.getMethod("peer").invoke(aClass.getDeclaredConstructor().newInstance()).javaClass shouldBe
                loader.load(b.name)
        }

        test("buildClass honors a supplied hierarchy for external supertypes") {
            val external = ClassInfo(className("External"))
            val hierarchy = ClassHierarchy.of(ClassHierarchyResolver.of(external))
            val bytes =
                buildClass(
                    className("UsesExternal"),
                    superName = external.name,
                    hierarchy = hierarchy,
                ) {
                    defaultConstructor()
                }
            BytecodeVerifier.verify(bytes)
            ClassReader(bytes).superName shouldBe external.name.value
        }
    })

private fun ClassBuilder.emitPick(
    left: InternalName,
    right: InternalName,
    parent: InternalName,
) {
    method(
        "pick",
        MethodDescriptor.of(
            parent.toTypeDescriptor(),
            TypeDescriptor.Boolean,
            left.toTypeDescriptor(),
            right.toTypeDescriptor(),
        ),
        MethodAccess.Public + MethodAccess.Static,
    ) {
        loadParam(0)
        ifThenElse(thenBlock = { loadParam(1) }, elseBlock = { loadParam(2) })
        returnValue()
    }
}

private fun verifyPick(
    classes: Map<InternalName, ByteArray>,
    caller: InternalName,
    left: InternalName,
    right: InternalName,
    parent: InternalName,
) {
    val loader = InMemoryClassLoader()
    loader.registerAll(*classes.values.toTypedArray())
    val owner = loader.load(caller)
    val method = owner.getMethod("pick", Boolean::class.javaPrimitiveType, loader.load(left), loader.load(right))
    InternalName.of(method.returnType) shouldBe parent
    method.invoke(null, true, null, null) shouldBe null
}
