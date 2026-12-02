package dev.gateguardian.opkode.testfixtures

import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

/**
 * Classfile fixtures covering super-constructor visibility boundaries across same-package,
 * cross-package, and private-only superclass hierarchies.
 */
object HierarchyFixtures {
    const val PRIVATE_ONLY_SUPER: String = "dev/gateguardian/opkode/fixtures/hierarchy/PrivateOnlySuper"
    const val MULTI_VISIBILITY_SUPER: String = "dev/gateguardian/opkode/fixtures/hierarchy/MultiVisibilitySuper"
    const val SAME_PACKAGE_SUB: String = "dev/gateguardian/opkode/fixtures/hierarchy/SamePackageSub"
    const val CROSS_PACKAGE_SUB: String = "dev/gateguardian/opkode/fixtures/other/CrossPackageSub"

    /**
     * Generates a superclass whose sole constructor is `private <init>()`.
     */
    fun privateOnlyCtorSuperClass(internalName: String = PRIVATE_ONLY_SUPER): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null)
        emitSimpleConstructor(cw, Opcodes.ACC_PRIVATE, "()V", "java/lang/Object")
        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Generates a superclass exposing constructors at all four JVM visibility levels:
     * - `private <init>()`
     * - package-private `<init>(int)`
     * - `protected <init>(String)`
     * - `public <init>(int, String)`
     */
    fun multiVisibilitySuperClass(internalName: String = MULTI_VISIBILITY_SUPER): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null)
        emitSimpleConstructor(cw, Opcodes.ACC_PRIVATE, "()V", "java/lang/Object")
        emitSimpleConstructor(cw, 0, "(I)V", "java/lang/Object")
        emitSimpleConstructor(cw, Opcodes.ACC_PROTECTED, "(Ljava/lang/String;)V", "java/lang/Object")
        emitSimpleConstructor(cw, Opcodes.ACC_PUBLIC, "(ILjava/lang/String;)V", "java/lang/Object")
        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Generates a subclass in the same package as [superInternalName] delegating to the
     * package-private `<init>(int)` super constructor.
     */
    fun samePackageSubClass(
        internalName: String = SAME_PACKAGE_SUB,
        superInternalName: String = MULTI_VISIBILITY_SUPER,
    ): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, superInternalName, null)
        val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
        mv.visitCode()
        mv.visitVarInsn(Opcodes.ALOAD, 0)
        mv.visitInsn(Opcodes.ICONST_1)
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superInternalName, "<init>", "(I)V", false)
        mv.visitInsn(Opcodes.RETURN)
        mv.visitMaxs(0, 0)
        mv.visitEnd()
        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Generates a subclass in a different package from [superInternalName] delegating to the
     * `protected <init>(String)` super constructor.
     */
    fun crossPackageSubClass(
        internalName: String = CROSS_PACKAGE_SUB,
        superInternalName: String = MULTI_VISIBILITY_SUPER,
    ): ByteArray {
        val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, internalName, null, superInternalName, null)
        val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
        mv.visitCode()
        mv.visitVarInsn(Opcodes.ALOAD, 0)
        mv.visitLdcInsn("opkode")
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superInternalName, "<init>", "(Ljava/lang/String;)V", false)
        mv.visitInsn(Opcodes.RETURN)
        mv.visitMaxs(0, 0)
        mv.visitEnd()
        cw.visitEnd()
        return cw.toByteArray()
    }

    /**
     * Returns all default hierarchy fixture bytecodes ready for batch loading.
     */
    fun allHierarchyBytes(): List<ByteArray> =
        listOf(
            privateOnlyCtorSuperClass(),
            multiVisibilitySuperClass(),
            samePackageSubClass(),
            crossPackageSubClass(),
        )

    private fun emitSimpleConstructor(
        cw: ClassWriter,
        access: Int,
        descriptor: String,
        superInternalName: String,
    ) {
        val mv = cw.visitMethod(access, "<init>", descriptor, null, null)
        mv.visitCode()
        mv.visitVarInsn(Opcodes.ALOAD, 0)
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superInternalName, "<init>", "()V", false)
        mv.visitInsn(Opcodes.RETURN)
        mv.visitMaxs(0, 0)
        mv.visitEnd()
    }
}
