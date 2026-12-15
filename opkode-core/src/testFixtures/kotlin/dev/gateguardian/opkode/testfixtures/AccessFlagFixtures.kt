package dev.gateguardian.opkode.testfixtures

import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

/**
 * Classfile fixtures covering overlapping JVM access flags (`ACC_VOLATILE` vs `ACC_BRIDGE`),
 * compile-time constant fields, always-throwing methods, and trivial vs non-trivial `<clinit>`.
 */
object AccessFlagFixtures {
    const val FIELD_FLAGS_SAMPLE: String = "dev/gateguardian/opkode/fixtures/flags/FieldFlagsSample"
    const val GENERIC_BOX: String = "dev/gateguardian/opkode/fixtures/flags/GenericBox"
    const val STRING_BOX: String = "dev/gateguardian/opkode/fixtures/flags/StringBox"
    const val TRIVIAL_CLINIT_SAMPLE: String = "dev/gateguardian/opkode/fixtures/flags/TrivialClinitSample"

    /**
     * Generates a class declaring `public volatile` (`0x0040`), public/private `ConstantValue` fields,
     * and a `public static final Object` field initialized dynamically in `<clinit>`.
     */
    fun fieldFlagsClass(internalName: String = FIELD_FLAGS_SAMPLE): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null)
        emitDefaultConstructor(cw, "java/lang/Object")

        cw.visitField(Opcodes.ACC_PUBLIC or Opcodes.ACC_VOLATILE, "volatileCounter", "I", null, null).visitEnd()
        cw
            .visitField(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                "PUBLIC_CONST_INT",
                "I",
                null,
                42,
            ).visitEnd()
        cw
            .visitField(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                "PUBLIC_CONST_STR",
                "Ljava/lang/String;",
                null,
                "opkode",
            ).visitEnd()
        cw
            .visitField(
                Opcodes.ACC_PRIVATE or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                "PRIVATE_CONST_INT",
                "I",
                null,
                7,
            ).visitEnd()
        cw
            .visitField(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC or Opcodes.ACC_FINAL,
                "NON_COMPILE_CONST",
                "Ljava/lang/Object;",
                null,
                null,
            ).visitEnd()

        val clinit = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null)
        clinit.visitCode()
        clinit.visitTypeInsn(Opcodes.NEW, "java/lang/Object")
        clinit.visitInsn(Opcodes.DUP)
        clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false)
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, internalName, "NON_COMPILE_CONST", "Ljava/lang/Object;")
        clinit.visitInsn(Opcodes.RETURN)
        clinit.visitMaxs(0, 0)
        clinit.visitEnd()

        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Generates an open base class with `public Object value()` for bridge-method subclassing.
     */
    fun genericBaseClass(internalName: String = GENERIC_BOX): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null)
        emitDefaultConstructor(cw, "java/lang/Object")

        val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "value", "()Ljava/lang/Object;", null, null)
        mv.visitCode()
        mv.visitInsn(Opcodes.ACONST_NULL)
        mv.visitInsn(Opcodes.ARETURN)
        mv.visitMaxs(0, 0)
        mv.visitEnd()

        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Generates a subclass of [superInternalName] containing:
     * - `public String value()` returning `"hello"`
     * - `public synthetic bridge Object value()` (`ACC_BRIDGE`, `0x0040`) delegating to `value()Ljava/lang/String;`
     * - `public void alwaysThrows()` throwing `UnsupportedOperationException`
     */
    fun genericBridgeSubClass(
        internalName: String = STRING_BOX,
        superInternalName: String = GENERIC_BOX,
    ): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, superInternalName, null)
        emitDefaultConstructor(cw, superInternalName)

        val real = cw.visitMethod(Opcodes.ACC_PUBLIC, "value", "()Ljava/lang/String;", null, null)
        real.visitCode()
        real.visitLdcInsn("hello")
        real.visitInsn(Opcodes.ARETURN)
        real.visitMaxs(0, 0)
        real.visitEnd()

        val bridge =
            cw.visitMethod(
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SYNTHETIC or Opcodes.ACC_BRIDGE,
                "value",
                "()Ljava/lang/Object;",
                null,
                null,
            )
        bridge.visitCode()
        bridge.visitVarInsn(Opcodes.ALOAD, 0)
        bridge.visitMethodInsn(Opcodes.INVOKEVIRTUAL, internalName, "value", "()Ljava/lang/String;", false)
        bridge.visitInsn(Opcodes.ARETURN)
        bridge.visitMaxs(0, 0)
        bridge.visitEnd()

        val throwsOnly = cw.visitMethod(Opcodes.ACC_PUBLIC, "alwaysThrows", "()V", null, null)
        throwsOnly.visitCode()
        throwsOnly.visitTypeInsn(Opcodes.NEW, "java/lang/UnsupportedOperationException")
        throwsOnly.visitInsn(Opcodes.DUP)
        throwsOnly.visitLdcInsn("not implemented")
        throwsOnly.visitMethodInsn(
            Opcodes.INVOKESPECIAL,
            "java/lang/UnsupportedOperationException",
            "<init>",
            "(Ljava/lang/String;)V",
            false,
        )
        throwsOnly.visitInsn(Opcodes.ATHROW)
        throwsOnly.visitMaxs(0, 0)
        throwsOnly.visitEnd()

        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Generates a class with a trivial no-op `<clinit>` (`RETURN` only).
     */
    fun trivialClinitClass(internalName: String = TRIVIAL_CLINIT_SAMPLE): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null)
        emitDefaultConstructor(cw, "java/lang/Object")

        val clinit = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null)
        clinit.visitCode()
        clinit.visitInsn(Opcodes.RETURN)
        clinit.visitMaxs(0, 0)
        clinit.visitEnd()

        cw.visitEnd()
        return cw.toByteArray()
    }

    private fun emitDefaultConstructor(
        cw: ClassWriter,
        superInternalName: String,
    ) {
        val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
        mv.visitCode()
        mv.visitVarInsn(Opcodes.ALOAD, 0)
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superInternalName, "<init>", "()V", false)
        mv.visitInsn(Opcodes.RETURN)
        mv.visitMaxs(0, 0)
        mv.visitEnd()
    }
}
