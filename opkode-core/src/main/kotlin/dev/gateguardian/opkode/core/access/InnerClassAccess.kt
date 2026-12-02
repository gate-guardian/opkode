package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM `InnerClasses` attribute entry access flags (JVMS §4.7.6).
 *
 * Unlike top-level [ClassAccess], nested types may legally carry `ACC_PRIVATE`, `ACC_PROTECTED`,
 * and `ACC_STATIC`.
 */
@JvmInline
public value class InnerClassAccess(
    public val raw: Int,
) {
    public val isPublic: Boolean
        get() = raw.hasAll(Opcodes.ACC_PUBLIC)

    public val isPrivate: Boolean
        get() = raw.hasAll(Opcodes.ACC_PRIVATE)

    public val isProtected: Boolean
        get() = raw.hasAll(Opcodes.ACC_PROTECTED)

    public val isPackagePrivate: Boolean
        get() = raw.hasNone(VISIBILITY_MASK)

    public val isStatic: Boolean
        get() = raw.hasAll(Opcodes.ACC_STATIC)

    public val isFinal: Boolean
        get() = raw.hasAll(Opcodes.ACC_FINAL)

    public val isInterface: Boolean
        get() = raw.hasAll(Opcodes.ACC_INTERFACE)

    public val isAbstract: Boolean
        get() = raw.hasAll(Opcodes.ACC_ABSTRACT)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isAnnotation: Boolean
        get() = raw.hasAll(Opcodes.ACC_ANNOTATION)

    public val isEnum: Boolean
        get() = raw.hasAll(Opcodes.ACC_ENUM)

    public operator fun plus(other: InnerClassAccess): InnerClassAccess = InnerClassAccess(raw or other.raw)

    public operator fun minus(other: InnerClassAccess): InnerClassAccess = InnerClassAccess(raw and other.raw.inv())

    public operator fun contains(flag: InnerClassAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: InnerClassAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: InnerClassAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("InnerClassAccess", raw, INNER_CLASS_FLAG_NAMES)

    public companion object {
        public val None: InnerClassAccess = InnerClassAccess(0)
        public val Public: InnerClassAccess = InnerClassAccess(Opcodes.ACC_PUBLIC)
        public val Private: InnerClassAccess = InnerClassAccess(Opcodes.ACC_PRIVATE)
        public val Protected: InnerClassAccess = InnerClassAccess(Opcodes.ACC_PROTECTED)
        public val Static: InnerClassAccess = InnerClassAccess(Opcodes.ACC_STATIC)
        public val Final: InnerClassAccess = InnerClassAccess(Opcodes.ACC_FINAL)
        public val Interface: InnerClassAccess = InnerClassAccess(Opcodes.ACC_INTERFACE)
        public val Abstract: InnerClassAccess = InnerClassAccess(Opcodes.ACC_ABSTRACT)
        public val Synthetic: InnerClassAccess = InnerClassAccess(Opcodes.ACC_SYNTHETIC)
        public val Annotation: InnerClassAccess = InnerClassAccess(Opcodes.ACC_ANNOTATION)
        public val Enum: InnerClassAccess = InnerClassAccess(Opcodes.ACC_ENUM)

        public inline operator fun invoke(block: Companion.() -> InnerClassAccess): InnerClassAccess = block()
    }
}

private val INNER_CLASS_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_PUBLIC to "PUBLIC",
        Opcodes.ACC_PRIVATE to "PRIVATE",
        Opcodes.ACC_PROTECTED to "PROTECTED",
        Opcodes.ACC_STATIC to "STATIC",
        Opcodes.ACC_FINAL to "FINAL",
        Opcodes.ACC_INTERFACE to "INTERFACE",
        Opcodes.ACC_ABSTRACT to "ABSTRACT",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_ANNOTATION to "ANNOTATION",
        Opcodes.ACC_ENUM to "ENUM",
    )
