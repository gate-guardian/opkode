package dev.gateguardian.opkode.core

import dev.gateguardian.opkode.core.emit.BytecodeDsl
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

class CoreScaffoldSpec :
    FunSpec({
        test("BytecodeDsl carries DslMarker meta-annotation") {
            val annotations = mutableListOf<Pair<String, Boolean>>()
            val classBytes =
                BytecodeDsl::class.java
                    .getResourceAsStream("/dev/gateguardian/opkode/core/emit/BytecodeDsl.class")!!
                    .use { it.readBytes() }
            ClassReader(classBytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visitAnnotation(
                        descriptor: String,
                        visible: Boolean,
                    ): AnnotationVisitor? {
                        annotations += descriptor to visible
                        return null
                    }
                },
                ClassReader.SKIP_CODE or ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES,
            )
            annotations shouldContain ("Lkotlin/DslMarker;" to false)
        }

        test("opkode-core has ASM on compile classpath and verifies with opkode-test") {
            val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                "dev/gateguardian/opkode/core/SmokeSample",
                null,
                "java/lang/Object",
                null,
            )
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "id", "(I)I", null, null)
            mv.visitCode()
            mv.visitVarInsn(Opcodes.ILOAD, 0)
            mv.visitInsn(Opcodes.IRETURN)
            mv.visitMaxs(0, 0)
            mv.visitEnd()
            cw.visitEnd()

            val verified = BytecodeVerifier.verifyBytecode(cw.toByteArray())
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("id", Int::class.javaPrimitiveType).invoke(null, 99) shouldBe 99
        }
    })
