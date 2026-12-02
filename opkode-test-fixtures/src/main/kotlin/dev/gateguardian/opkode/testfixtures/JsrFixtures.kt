package dev.gateguardian.opkode.testfixtures

import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode

/**
 * Programmatically constructed Java 5 (`V1_5`) classfile fixtures containing `JSR`/`RET` subroutines
 * that modern `javac` can no longer emit, used for testing JSR inlining and legacy class handling.
 */
object JsrFixtures {
    const val DEFAULT_INTERNAL_NAME: String = "dev/gateguardian/opkode/fixtures/jsr/LegacyJsrSample"

    /**
     * Builds a Java 5 class containing:
     * - `public static int computeWithJsr(int x)` (invokes a `JSR` subroutine twice to return `x + 20`)
     * - `public static int tryFinallyJsr(boolean shouldThrow)` (try/finally via `JSR`/`RET`)
     */
    fun simpleJsrBytes(internalName: String = DEFAULT_INTERNAL_NAME): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_MAXS)
        cw.visit(
            Opcodes.V1_5,
            Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
            internalName,
            null,
            "java/lang/Object",
            null,
        )

        emitDefaultConstructor(cw)
        emitComputeWithJsr(cw)
        emitTryFinallyJsr(cw)

        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Returns [simpleJsrBytes] parsed into an ASM [ClassNode].
     */
    fun simpleJsrClassNode(internalName: String = DEFAULT_INTERNAL_NAME): ClassNode =
        ClassNode().also { node ->
            org.objectweb.asm
                .ClassReader(simpleJsrBytes(internalName))
                .accept(node, 0)
        }

    private fun emitDefaultConstructor(cw: ClassWriter) {
        val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
        mv.visitCode()
        mv.visitVarInsn(Opcodes.ALOAD, 0)
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
        mv.visitInsn(Opcodes.RETURN)
        mv.visitMaxs(0, 0)
        mv.visitEnd()
    }

    private fun emitComputeWithJsr(cw: ClassWriter) {
        val mv =
            cw.visitMethod(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
                "computeWithJsr",
                "(I)I",
                null,
                null,
            )
        val subroutine = Label()
        mv.visitCode()
        mv.visitJumpInsn(Opcodes.JSR, subroutine)
        mv.visitJumpInsn(Opcodes.JSR, subroutine)
        mv.visitVarInsn(Opcodes.ILOAD, 0)
        mv.visitInsn(Opcodes.IRETURN)

        mv.visitLabel(subroutine)
        mv.visitVarInsn(Opcodes.ASTORE, 1)
        mv.visitIincInsn(0, 10)
        mv.visitVarInsn(Opcodes.RET, 1)
        mv.visitMaxs(0, 0)
        mv.visitEnd()
    }

    private fun emitTryFinallyJsr(cw: ClassWriter) {
        val mv =
            cw.visitMethod(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
                "tryFinallyJsr",
                "(Z)I",
                null,
                null,
            )
        val tryStart = Label()
        val tryEnd = Label()
        val catchAll = Label()
        val normalPath = Label()
        val finallySub = Label()

        mv.visitCode()
        mv.visitTryCatchBlock(tryStart, tryEnd, catchAll, null)

        mv.visitInsn(Opcodes.ICONST_0)
        mv.visitVarInsn(Opcodes.ISTORE, 1)

        mv.visitLabel(tryStart)
        mv.visitVarInsn(Opcodes.ILOAD, 0)
        mv.visitJumpInsn(Opcodes.IFEQ, normalPath)
        mv.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException")
        mv.visitInsn(Opcodes.DUP)
        mv.visitLdcInsn("boom")
        mv.visitMethodInsn(
            Opcodes.INVOKESPECIAL,
            "java/lang/IllegalStateException",
            "<init>",
            "(Ljava/lang/String;)V",
            false,
        )
        mv.visitInsn(Opcodes.ATHROW)

        mv.visitLabel(normalPath)
        mv.visitIntInsn(Opcodes.BIPUSH, 42)
        mv.visitVarInsn(Opcodes.ISTORE, 1)
        mv.visitJumpInsn(Opcodes.JSR, finallySub)
        mv.visitLabel(tryEnd)
        mv.visitVarInsn(Opcodes.ILOAD, 1)
        mv.visitInsn(Opcodes.IRETURN)

        mv.visitLabel(catchAll)
        mv.visitVarInsn(Opcodes.ASTORE, 2)
        mv.visitJumpInsn(Opcodes.JSR, finallySub)
        mv.visitVarInsn(Opcodes.ALOAD, 2)
        mv.visitInsn(Opcodes.ATHROW)

        mv.visitLabel(finallySub)
        mv.visitVarInsn(Opcodes.ASTORE, 3)
        mv.visitIincInsn(1, 1)
        mv.visitVarInsn(Opcodes.RET, 3)

        mv.visitMaxs(0, 0)
        mv.visitEnd()
    }
}
