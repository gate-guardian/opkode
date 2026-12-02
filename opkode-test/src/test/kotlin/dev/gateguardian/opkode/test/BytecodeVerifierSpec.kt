package dev.gateguardian.opkode.test

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dsl.ClassWriteOptions
import dev.gateguardian.opkode.core.dsl.emitClass
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.hierarchy.ClassHeader
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.cached
import dev.gateguardian.opkode.core.hierarchy.plus
import dev.gateguardian.opkode.testfixtures.AccessFlagFixtures
import dev.gateguardian.opkode.testfixtures.HierarchyFixtures
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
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

            val verified = BytecodeVerifier.verifyBytecode(cw.toByteArray())
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("answer").invoke(null) shouldBe 42
        }

        test("verifies unloaded multi-class inheritance offline using ClassHierarchyResolver without ClassLoader") {
            val baseName = InternalName("dev/gateguardian/opkode/test/offline/Base")
            val subAName = InternalName("dev/gateguardian/opkode/test/offline/SubA")
            val subBName = InternalName("dev/gateguardian/opkode/test/offline/SubB")
            val userName = InternalName("dev/gateguardian/opkode/test/offline/User")

            val baseBytes =
                emitClass(baseName, ClassAccess.Public + ClassAccess.Abstract) {
                    defaultConstructor()
                    abstractMethod("tag", MethodDescriptor.of(TypeDescriptor.String))
                }
            val subABytes =
                emitClass(subAName, superName = baseName) {
                    defaultConstructor()
                    method("tag", MethodDescriptor.of(TypeDescriptor.String)) {
                        push("A")
                        returnValue(TypeDescriptor.String)
                    }
                }
            val subBBytes =
                emitClass(subBName, superName = baseName) {
                    defaultConstructor()
                    method("tag", MethodDescriptor.of(TypeDescriptor.String)) {
                        push("B")
                        returnValue(TypeDescriptor.String)
                    }
                }

            val resolver =
                (
                    ClassHierarchyResolver.fromHeaders(
                        ClassHeader.fromBytes(baseBytes),
                        ClassHeader.fromBytes(subABytes),
                        ClassHeader.fromBytes(subBBytes),
                    ) + ClassHierarchyResolver.ofClassLoader()
                ).cached()

            val userBytes =
                emitClass(userName, options = ClassWriteOptions { this.resolver = resolver }) {
                    method(
                        "select",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Boolean),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParameter(0)
                        ifThenElse(
                            Condition.IsTrue,
                            thenBlock = { construct(subAName) },
                            elseBlock = { construct(subBName) },
                        )
                        invokeVirtual(baseName, "tag", MethodDescriptor.of(TypeDescriptor.String))
                        returnValue(TypeDescriptor.String)
                    }
                }

            // None of these 4 classes are loaded in any ClassLoader; verification relies solely on resolver
            val verified = BytecodeVerifier.verifyBytecode(userBytes, resolver = resolver)
            val classes = InMemoryClassLoader().defineAll(baseBytes, subABytes, subBBytes, verified)
            val userClass = classes.getValue(userName)
            userClass.getMethod("select", Boolean::class.javaPrimitiveType).invoke(null, true) shouldBe "A"
            userClass.getMethod("select", Boolean::class.javaPrimitiveType).invoke(null, false) shouldBe "B"

            // Strict verification without base/sub headers must fail with BytecodeVerificationException
            shouldThrow<BytecodeVerificationException> {
                BytecodeVerifier.verifyBytecode(userBytes, resolver = ClassHierarchyResolver.ofClassLoader())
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
                    BytecodeVerifier.verifyBytecode(cw.toByteArray())
                }
            ex.message.shouldNotBeBlank()
        }

        test("verifies ClassNode and HierarchyFixtures cleanly") {
            val node = ClassNode().also { ClassReader(AccessFlagFixtures.trivialClinitClass()).accept(it, 0) }
            val verified = BytecodeVerifier.verifyClassNode(node)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getConstructor().newInstance()

            val hierarchyResolver =
                ClassHierarchyResolver.fromBytes(HierarchyFixtures.allHierarchyBytes()) +
                    ClassHierarchyResolver.ofClassLoader()
            BytecodeVerifier.verifyBytecode(HierarchyFixtures.samePackageSubClass(), resolver = hierarchyResolver)
            BytecodeVerifier.verifyBytecode(HierarchyFixtures.crossPackageSubClass(), resolver = hierarchyResolver)
        }
    })
