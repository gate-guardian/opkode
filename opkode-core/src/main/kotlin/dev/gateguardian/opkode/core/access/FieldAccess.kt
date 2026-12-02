package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM field access flags (`ACC_*`).
 *
 * Isolates field-specific flags such as `ACC_VOLATILE` (`0x0040`) and `ACC_TRANSIENT` (`0x0080`)
 * from overlapping method flags.
 */
@JvmInline
public value class FieldAccess(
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

    public val isVolatile: Boolean
        get() = raw.hasAll(Opcodes.ACC_VOLATILE)

    public val isTransient: Boolean
        get() = raw.hasAll(Opcodes.ACC_TRANSIENT)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isEnum: Boolean
        get() = raw.hasAll(Opcodes.ACC_ENUM)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    public val isDeprecated: Boolean
        get() = raw.hasAll(Opcodes.ACC_DEPRECATED)

    public operator fun plus(other: FieldAccess): FieldAccess = FieldAccess(raw or other.raw)

    public operator fun minus(other: FieldAccess): FieldAccess = FieldAccess(raw and other.raw.inv())

    public operator fun contains(flag: FieldAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: FieldAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: FieldAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("FieldAccess", raw, FIELD_FLAG_NAMES)

    public companion object {
        public val None: FieldAccess = FieldAccess(0)
        public val Public: FieldAccess = FieldAccess(Opcodes.ACC_PUBLIC)
        public val Private: FieldAccess = FieldAccess(Opcodes.ACC_PRIVATE)
        public val Protected: FieldAccess = FieldAccess(Opcodes.ACC_PROTECTED)
        public val Static: FieldAccess = FieldAccess(Opcodes.ACC_STATIC)
        public val Final: FieldAccess = FieldAccess(Opcodes.ACC_FINAL)
        public val Volatile: FieldAccess = FieldAccess(Opcodes.ACC_VOLATILE)
        public val Transient: FieldAccess = FieldAccess(Opcodes.ACC_TRANSIENT)
        public val Synthetic: FieldAccess = FieldAccess(Opcodes.ACC_SYNTHETIC)
        public val Enum: FieldAccess = FieldAccess(Opcodes.ACC_ENUM)
        public val Mandated: FieldAccess = FieldAccess(Opcodes.ACC_MANDATED)
        public val Deprecated: FieldAccess = FieldAccess(Opcodes.ACC_DEPRECATED)

        public inline operator fun invoke(block: Companion.() -> FieldAccess): FieldAccess = block()
    }
}

private val FIELD_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_PUBLIC to "PUBLIC",
        Opcodes.ACC_PRIVATE to "PRIVATE",
        Opcodes.ACC_PROTECTED to "PROTECTED",
        Opcodes.ACC_STATIC to "STATIC",
        Opcodes.ACC_FINAL to "FINAL",
        Opcodes.ACC_VOLATILE to "VOLATILE",
        Opcodes.ACC_TRANSIENT to "TRANSIENT",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_ENUM to "ENUM",
        Opcodes.ACC_MANDATED to "MANDATED",
        Opcodes.ACC_DEPRECATED to "DEPRECATED",
    )
