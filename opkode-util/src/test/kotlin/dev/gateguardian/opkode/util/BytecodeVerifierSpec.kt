package dev.gateguardian.opkode.util

import dev.gateguardian.opkode.Comparison
import dev.gateguardian.opkode.construct
import dev.gateguardian.opkode.emitClass
import dev.gateguardian.opkode.hierarchy.BadClassFileException
import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.hierarchy.toHierarchy
import dev.gateguardian.opkode.ifThenElse
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.AccessFlagFixtures
import dev.gateguardian.opkode.testfixtures.HierarchyFixtures
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode

class BytecodeVerifierSpec :
    FunSpec({
        test("accepts valid Java 8 bytecode and recomputes frames") {
            val cw = ClassWriter(0)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                "dev/gateguardian/opkode/test/ValidSample",
                null,
                "java/lang/Object",
                null,
            )
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "answer", "()I", null, null)
            mv.visitCode()
            mv.visitIntInsn(Opcodes.BIPUSH, 42)
            mv.visitInsn(Opcodes.IRETURN)
            mv.visitMaxs(1, 0)
            mv.visitEnd()
            cw.visitEnd()

            val verified = BytecodeVerifier.verify(cw.toByteArray())
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("answer").invoke(null) shouldBe 42
        }

        test("verifies unloaded multi-class inheritance offline using ClassHierarchy without ClassLoader") {
            val baseName = InternalName("dev/gateguardian/opkode/test/offline/Base")
            val subAName = InternalName("dev/gateguardian/opkode/test/offline/SubA")
            val subBName = InternalName("dev/gateguardian/opkode/test/offline/SubB")
            val userName = InternalName("dev/gateguardian/opkode/test/offline/User")

            val baseBytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    emitClass(baseName, ClassAccess.Public + ClassAccess.Abstract) {
                        defaultConstructor()
                        abstractMethod("tag", MethodDescriptor.of(TypeDescriptor.String))
                    }
                    toByteArray()
                }
            val subABytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    emitClass(subAName, superName = baseName) {
                        defaultConstructor()
                        method("tag", MethodDescriptor.of(TypeDescriptor.String)) {
                            push("A")
                            returnValue(TypeDescriptor.String)
                        }
                    }
                    toByteArray()
                }
            val subBBytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    emitClass(subBName, superName = baseName) {
                        defaultConstructor()
                        method("tag", MethodDescriptor.of(TypeDescriptor.String)) {
                            push("B")
                            returnValue(TypeDescriptor.String)
                        }
                    }
                    toByteArray()
                }

            val hierarchy =
                (
                    ClassHierarchyResolver.of(
                        ClassInfo.ofBytes(baseBytes),
                        ClassInfo.ofBytes(subABytes),
                        ClassInfo.ofBytes(subBBytes),
                    ) + ClassHierarchyResolver.Default
                ).cached().toHierarchy()

            val userBytes =
                HierarchyClassWriter(hierarchy).run {
                    emitClass(userName) {
                        method(
                            "select",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Boolean),
                            MethodAccess.Public + MethodAccess.Static,
                        ) {
                            loadParam(0)
                            ifThenElse(
                                Comparison.IsTrue,
                                thenBlock = { construct(subAName) },
                                elseBlock = { construct(subBName) },
                            )
                            invokeVirtual(baseName, "tag", MethodDescriptor.of(TypeDescriptor.String))
                            returnValue(TypeDescriptor.String)
                        }
                    }
                    toByteArray()
                }

            // None of these 4 classes are loaded in any ClassLoader; verification relies solely on hierarchy
            val verified =
                BytecodeVerifier.verify(userBytes, VerificationOptions(hierarchy = hierarchy))
            val classes = InMemoryClassLoader().loadAll(baseBytes, subABytes, subBBytes, verified)
            val userClass = classes.getValue(userName.binaryName)
            userClass.getMethod("select", Boolean::class.javaPrimitiveType).invoke(null, true) shouldBe "A"
            userClass.getMethod("select", Boolean::class.javaPrimitiveType).invoke(null, false) shouldBe "B"

            // Strict verification without base/sub infos must fail with BytecodeVerificationException
            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verify(
                    userBytes,
                    VerificationOptions(hierarchy = ClassHierarchyResolver.ofClassLoader().toHierarchy()),
                )
            }
        }

        test("rejects bytecode with stack underflow or return type mismatch") {
            val cw = ClassWriter(0)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                "dev/gateguardian/opkode/test/BrokenSample",
                null,
                "java/lang/Object",
                null,
            )
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "broken", "()I", null, null)
            mv.visitCode()
            mv.visitInsn(Opcodes.IRETURN)
            mv.visitMaxs(1, 0)
            mv.visitEnd()
            cw.visitEnd()

            val ex =
                shouldThrow<BytecodeVerificationException> {
                    BytecodeVerifier.verify(cw.toByteArray())
                }
            ex.message.shouldNotBeBlank()
        }

        test("verifies ClassNode and HierarchyFixtures cleanly") {
            val node = ClassNode().also { ClassReader(AccessFlagFixtures.trivialClinitClass()).accept(it, 0) }
            val verified = BytecodeVerifier.verify(node)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getConstructor().newInstance()

            val hierarchy =
                (
                    ClassHierarchyResolver.ofBytes(HierarchyFixtures.allHierarchyBytes()) +
                        ClassHierarchyResolver.Default
                ).toHierarchy()
            val fixtureOptions = VerificationOptions(hierarchy = hierarchy)
            BytecodeVerifier.verify(HierarchyFixtures.samePackageSubClass(), fixtureOptions)
            BytecodeVerifier.verify(HierarchyFixtures.crossPackageSubClass(), fixtureOptions)
        }

        test("VerificationOptions enforces minVersion/maxVersion and allows configured legacy attributes") {
            val java17Bytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    emitClass(
                        InternalName("dev/gateguardian/opkode/test/V17Class"),
                        version = ClassVersion.Java17,
                    ) {
                        defaultConstructor()
                    }
                    toByteArray()
                }
            BytecodeVerifier.verify(
                java17Bytes,
                VerificationOptions(minVersion = ClassVersion.Java17, maxVersion = ClassVersion.Java17),
            )
            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verify(java17Bytes, VerificationOptions(maxVersion = ClassVersion.Java8))
            }
            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verify(
                    ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                        emitClass(
                            InternalName("dev/gateguardian/opkode/test/V8Class"),
                            version = ClassVersion.Java8,
                        ) {
                            defaultConstructor()
                        }
                        toByteArray()
                    },
                    VerificationOptions(minVersion = ClassVersion.Java11),
                )
            }
            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verify(
                    ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                        emitClass(
                            InternalName("dev/gateguardian/opkode/test/V8Preview"),
                            version = ClassVersion.Java8.withPreview(),
                        ) {
                            defaultConstructor()
                        }
                        toByteArray()
                    },
                    VerificationOptions(maxVersion = ClassVersion.Java8),
                )
            }

            // Java 8 classfiles retaining PermittedSubclasses, NestHost/NestMembers, and Record attributes
            // (authored via raw ClassWriter calls — the builder's version gates reject them now)
            val sealedDowngraded =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    visit(
                        Opcodes.V1_8,
                        Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER or Opcodes.ACC_ABSTRACT,
                        "dev/gateguardian/opkode/test/SealedJava8",
                        null,
                        "java/lang/Object",
                        null,
                    )
                    visitNestHost("dev/gateguardian/opkode/test/OuterHost")
                    visitNestMember("dev/gateguardian/opkode/test/NestedChild")
                    visitPermittedSubclass("dev/gateguardian/opkode/test/AllowedSub")
                    visitRecordComponent("x", "I", null).visitEnd()
                    val mv =
                        visitMethod(
                            Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
                            "doubleIt",
                            "(I)I",
                            null,
                            null,
                        )
                    mv.visitCode()
                    mv.visitVarInsn(Opcodes.ILOAD, 0)
                    mv.visitInsn(Opcodes.ICONST_2)
                    mv.visitInsn(Opcodes.IMUL)
                    mv.visitInsn(Opcodes.IRETURN)
                    mv.visitMaxs(0, 0)
                    mv.visitEnd()
                    visitEnd()
                    toByteArray()
                }

            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verify(sealedDowngraded)
            }

            val legacyAttrOptions =
                VerificationOptions(
                    maxVersion = ClassVersion.Java8,
                    allowedLegacyAttributes =
                        setOf(
                            ClassAttribute.PermittedSubclasses,
                            ClassAttribute.NestMate,
                            ClassAttribute.Record,
                        ),
                )
            val verified = sealedDowngraded.verify(legacyAttrOptions)
            val cn = ClassNode().also { ClassReader(verified).accept(it, 0) }
            cn.permittedSubclasses shouldBe listOf("dev/gateguardian/opkode/test/AllowedSub")
            cn.nestHostClass shouldBe "dev/gateguardian/opkode/test/OuterHost"
            cn.nestMembers shouldBe listOf("dev/gateguardian/opkode/test/NestedChild")
            cn.recordComponents.map { it.name } shouldBe listOf("x")

            // Method stack/data-flow errors must still be caught when legacy attributes are allowed
            val brokenSealedCw = ClassWriter(0)
            brokenSealedCw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                "dev/gateguardian/opkode/test/BrokenSealedJava8",
                null,
                "java/lang/Object",
                null,
            )
            brokenSealedCw.visitPermittedSubclass("dev/gateguardian/opkode/test/AllowedSub")
            val brokenMv =
                brokenSealedCw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "bad", "()I", null, null)
            brokenMv.visitCode()
            brokenMv.visitInsn(Opcodes.IRETURN)
            brokenMv.visitMaxs(1, 0)
            brokenMv.visitEnd()
            brokenSealedCw.visitEnd()

            shouldThrow<BytecodeVerificationException> {
                brokenSealedCw.toByteArray().verify(
                    VerificationOptions(
                        maxVersion = ClassVersion.Java8,
                        allowedLegacyAttributes = setOf(ClassAttribute.PermittedSubclasses),
                    ),
                )
            }
        }

        test("VerificationOptions respects lenient() hierarchy and skipBadClassFiles") {
            val missingA = InternalName("dev/gateguardian/opkode/test/MissingBranchA")
            val missingB = InternalName("dev/gateguardian/opkode/test/MissingBranchB")
            val bytes =
                ClassWriter(ClassWriter.COMPUTE_MAXS).run {
                    emitClass(
                        InternalName("dev/gateguardian/opkode/test/LenientVerified"),
                    ) {
                        method(
                            "pick",
                            MethodDescriptor.of(TypeDescriptor.Object, TypeDescriptor.Boolean),
                            MethodAccess.Public + MethodAccess.Static,
                        ) {
                            loadParam(0)
                            ifThenElse(
                                Comparison.IsTrue,
                                thenBlock = { construct(missingA) },
                                elseBlock = { construct(missingB) },
                            )
                            returnValue(TypeDescriptor.Object)
                        }
                    }
                    toByteArray()
                }

            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verify(bytes)
            }

            BytecodeVerifier.verify(
                bytes,
                VerificationOptions(hierarchy = ClassHierarchyResolver.ofClassLoader().toHierarchy(lenient = true)),
            )

            val corruptHierarchy =
                (
                    ClassHierarchyResolver.ofBytes(mapOf(missingA to byteArrayOf(1, 2, 3))) +
                        ClassHierarchyResolver.Default
                ).toHierarchy(lenient = true)

            val corruptEx =
                shouldThrow<BytecodeVerificationException> {
                    BytecodeVerifier.verify(bytes, VerificationOptions(hierarchy = corruptHierarchy))
                }
            (corruptEx.cause is BadClassFileException).shouldBeTrue()

            val recorded = ArrayList<BadClassFileException>()
            BytecodeVerifier.verify(
                bytes,
                VerificationOptions(hierarchy = corruptHierarchy.skipBadClassFiles { recorded.add(it) }),
            )
            recorded.any { it.className == missingA }.shouldBeTrue()
        }

        test("diagnose collects multi-phase errors for ByteArray and ClassNode without aborting on first failure") {
            val validBytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    emitClass(InternalName("dev/gateguardian/opkode/test/DiagClean")) {
                        defaultConstructor()
                    }
                    toByteArray()
                }
            validBytes.diagnose().shouldBeEmpty()

            val brokenName = InternalName("dev/gateguardian/opkode/test/DiagBroken")
            val cw = ClassWriter(0)
            cw.visit(
                Opcodes.V17,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                brokenName.value,
                null,
                "java/lang/Object",
                null,
            )
            val m1 = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "badOne", "()I", null, null)
            m1.visitCode()
            m1.visitInsn(Opcodes.IRETURN)
            m1.visitMaxs(1, 0)
            m1.visitEnd()

            val m2 =
                cw.visitMethod(
                    Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
                    "badTwo",
                    "()Ljava/lang/String;",
                    null,
                    null,
                )
            m2.visitCode()
            m2.visitInsn(Opcodes.ICONST_0)
            m2.visitInsn(Opcodes.ARETURN)
            m2.visitMaxs(1, 0)
            m2.visitEnd()
            cw.visitEnd()

            val brokenBytes = cw.toByteArray()
            val diagOptions = VerificationOptions.Legacy.copy(maxVersion = ClassVersion.Java8)
            val diags = brokenBytes.diagnose(diagOptions)
            diags.shouldHaveSize(3)
            diags[0].phase shouldBe VerificationPhase.Header
            diags[0].owner shouldBe brokenName

            val dfDiags = diags.filter { it.phase == VerificationPhase.DataFlow }
            dfDiags.shouldHaveSize(2)
            dfDiags[0].methodName shouldBe "badOne"
            dfDiags[0].methodDescriptor shouldBe MethodDescriptor.of(TypeDescriptor.Int)
            dfDiags[0].instructionIndex.shouldNotBeNull()
            dfDiags[1].methodName shouldBe "badTwo"
            dfDiags[1].methodDescriptor shouldBe MethodDescriptor.of(TypeDescriptor.String)
            dfDiags[1].instructionIndex.shouldNotBeNull()

            val brokenNode = ClassNode().also { ClassReader(brokenBytes).accept(it, 0) }
            val nodeDiags = brokenNode.diagnose(diagOptions)
            nodeDiags.shouldHaveSize(3)

            val corruptDiags = byteArrayOf(1, 2, 3).diagnose()
            corruptDiags.shouldHaveSize(1)
            corruptDiags[0].phase shouldBe VerificationPhase.Header
        }
    })
