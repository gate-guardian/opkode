package dev.gateguardian.opkode.test

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.testfixtures.HierarchyFixtures
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

class InMemoryClassLoaderSpec :
    FunSpec({
        test("defines class, supports InternalName overloads, and invokes method reflectively") {
            val name = InternalName("dev/gateguardian/opkode/test/Greeter")
            val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                name.value,
                null,
                "java/lang/Object",
                null,
            )
            val mv =
                cw.visitMethod(
                    Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
                    "greet",
                    "()Ljava/lang/String;",
                    null,
                    null,
                )
            mv.visitCode()
            mv.visitLdcInsn("hello-opkode")
            mv.visitInsn(Opcodes.ARETURN)
            mv.visitMaxs(0, 0)
            mv.visitEnd()
            cw.visitEnd()

            val bytes = BytecodeVerifier.verifyBytecode(cw.toByteArray())
            val loader = InMemoryClassLoader()
            loader.register(name, bytes)
            val clazz = loader.load(name)
            clazz.getMethod("greet").invoke(null) shouldBe "hello-opkode"

            shouldThrow<IllegalArgumentException> {
                loader.register(InternalName("dev/gateguardian/opkode/test/WrongName"), bytes)
            }
            shouldThrow<IllegalStateException> {
                val otherCw = ClassWriter(0)
                otherCw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name.value, null, "java/lang/Object", null)
                otherCw.visitEnd()
                loader.register(name, otherCw.toByteArray())
            }
        }

        test("loads cross-package hierarchy together via defineAll and loadAll") {
            val loader = InMemoryClassLoader()
            val loaded =
                loader.defineAll(
                    HierarchyFixtures.multiVisibilitySuperClass(),
                    HierarchyFixtures.samePackageSubClass(),
                    HierarchyFixtures.crossPackageSubClass(),
                )

            val sameSub = InternalName(HierarchyFixtures.SAME_PACKAGE_SUB)
            val crossSub = InternalName(HierarchyFixtures.CROSS_PACKAGE_SUB)
            loaded shouldContainKey sameSub
            loaded shouldContainKey crossSub

            loaded.getValue(sameSub).getConstructor().newInstance()
            loaded.getValue(crossSub).getConstructor().newInstance()
        }

        test("triggers JVM VerifyError for malformed class bytecode") {
            val cw = ClassWriter(0)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                "dev/gateguardian/opkode/test/InvalidVerifyError",
                null,
                "java/lang/Object",
                null,
            )
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "bad", "()I", null, null)
            mv.visitCode()
            mv.visitLdcInsn("not-an-int")
            mv.visitInsn(Opcodes.IRETURN)
            mv.visitMaxs(1, 0)
            mv.visitEnd()
            cw.visitEnd()

            val loader = InMemoryClassLoader()
            shouldThrow<VerifyError> {
                loader.defineAndVerify(cw.toByteArray())
            }
        }
    })
