package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

/**
 * Typed wrapper around JVM `field_info.access_flags` (JVMS §4.5).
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

    /**
     * Whether no visibility flag is set.
     */
    public val isPackagePrivate: Boolean
        get() = raw.hasNone(VISIBILITY_MASK)

    /**
     * The field's visibility derived from `ACC_PUBLIC`/`ACC_PRIVATE`/`ACC_PROTECTED`.
     */
    public val visibility: AccessVisibility
        get() =
            when {
                isPublic -> AccessVisibility.Public
                isPrivate -> AccessVisibility.Private
                isProtected -> AccessVisibility.Protected
                else -> AccessVisibility.PackagePrivate
            }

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

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: FieldAccess): FieldAccess = FieldAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: FieldAccess): FieldAccess = FieldAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: FieldAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: FieldAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: FieldAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: FieldAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("FieldAccess", raw, FIELD_FLAGS)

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

        /**
         * ASM pseudo-flag — deprecated is a §4.7.15 attribute, not a JVMS access_flag; ASM folds
         * it into the access int on read and back into an attribute on write.
         */
        public val Deprecated: FieldAccess = FieldAccess(Opcodes.ACC_DEPRECATED)

        /**
         * Builds flags by composing the companion constants, e.g. `FieldAccess { Public + Final }`.
         */
        public inline operator fun invoke(block: Companion.() -> FieldAccess): FieldAccess = block()
    }
}

private val FIELD_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.PUBLIC,
        AccessFlag.PRIVATE,
        AccessFlag.PROTECTED,
        AccessFlag.STATIC,
        AccessFlag.FINAL,
        AccessFlag.VOLATILE,
        AccessFlag.TRANSIENT,
        AccessFlag.SYNTHETIC,
        AccessFlag.ENUM,
        AccessFlag.MANDATED,
        AccessFlag.DEPRECATED,
    )
