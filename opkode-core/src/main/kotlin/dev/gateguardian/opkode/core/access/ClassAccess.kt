package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM class access flags (`ACC_*`).
 */
@JvmInline
public value class ClassAccess(
    public val raw: Int,
) {
    public val isPublic: Boolean
        get() = raw.hasAll(Opcodes.ACC_PUBLIC)

    public val isPackagePrivate: Boolean
        get() = raw.hasNone(Opcodes.ACC_PUBLIC)

    public val isFinal: Boolean
        get() = raw.hasAll(Opcodes.ACC_FINAL)

    public val isSuper: Boolean
        get() = raw.hasAll(Opcodes.ACC_SUPER)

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

    public val isModule: Boolean
        get() = raw.hasAll(Opcodes.ACC_MODULE)

    public val isRecord: Boolean
        get() = raw.hasAll(Opcodes.ACC_RECORD)

    public val isDeprecated: Boolean
        get() = raw.hasAll(Opcodes.ACC_DEPRECATED)

    public operator fun plus(other: ClassAccess): ClassAccess = ClassAccess(raw or other.raw)

    public operator fun minus(other: ClassAccess): ClassAccess = ClassAccess(raw and other.raw.inv())

    public operator fun contains(flag: ClassAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: ClassAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: ClassAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("ClassAccess", raw, CLASS_FLAG_NAMES)

    public companion object {
        public val None: ClassAccess = ClassAccess(0)
        public val Public: ClassAccess = ClassAccess(Opcodes.ACC_PUBLIC)
        public val Final: ClassAccess = ClassAccess(Opcodes.ACC_FINAL)
        public val Super: ClassAccess = ClassAccess(Opcodes.ACC_SUPER)
        public val Interface: ClassAccess = ClassAccess(Opcodes.ACC_INTERFACE)
        public val Abstract: ClassAccess = ClassAccess(Opcodes.ACC_ABSTRACT)
        public val Synthetic: ClassAccess = ClassAccess(Opcodes.ACC_SYNTHETIC)
        public val Annotation: ClassAccess = ClassAccess(Opcodes.ACC_ANNOTATION)
        public val Enum: ClassAccess = ClassAccess(Opcodes.ACC_ENUM)
        public val Module: ClassAccess = ClassAccess(Opcodes.ACC_MODULE)
        public val Record: ClassAccess = ClassAccess(Opcodes.ACC_RECORD)
        public val Deprecated: ClassAccess = ClassAccess(Opcodes.ACC_DEPRECATED)

        public inline operator fun invoke(block: Companion.() -> ClassAccess): ClassAccess = block()
    }
}

private val CLASS_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_PUBLIC to "PUBLIC",
        Opcodes.ACC_FINAL to "FINAL",
        Opcodes.ACC_SUPER to "SUPER",
        Opcodes.ACC_INTERFACE to "INTERFACE",
        Opcodes.ACC_ABSTRACT to "ABSTRACT",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_ANNOTATION to "ANNOTATION",
        Opcodes.ACC_ENUM to "ENUM",
        Opcodes.ACC_MODULE to "MODULE",
        Opcodes.ACC_RECORD to "RECORD",
        Opcodes.ACC_DEPRECATED to "DEPRECATED",
    )
