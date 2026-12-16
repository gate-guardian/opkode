package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

/**
 * Typed wrapper around JVM `method_info.access_flags` (JVMS §4.6).
 *
 * Isolates method-specific flags such as `ACC_SYNCHRONIZED` (`0x0020`), `ACC_BRIDGE` (`0x0040`),
 * and `ACC_VARARGS` (`0x0080`) from overlapping class and field flags.
 */
@JvmInline
public value class MethodAccess(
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
     * The method's visibility derived from `ACC_PUBLIC`/`ACC_PRIVATE`/`ACC_PROTECTED`.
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

    public val isSynchronized: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNCHRONIZED)

    public val isBridge: Boolean
        get() = raw.hasAll(Opcodes.ACC_BRIDGE)

    public val isVarargs: Boolean
        get() = raw.hasAll(Opcodes.ACC_VARARGS)

    public val isNative: Boolean
        get() = raw.hasAll(Opcodes.ACC_NATIVE)

    public val isAbstract: Boolean
        get() = raw.hasAll(Opcodes.ACC_ABSTRACT)

    public val isStrict: Boolean
        get() = raw.hasAll(Opcodes.ACC_STRICT)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    public val isDeprecated: Boolean
        get() = raw.hasAll(Opcodes.ACC_DEPRECATED)

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: MethodAccess): MethodAccess = MethodAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: MethodAccess): MethodAccess = MethodAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: MethodAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: MethodAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: MethodAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: MethodAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("MethodAccess", raw, METHOD_FLAGS)

    public companion object {
        public val None: MethodAccess = MethodAccess(0)
        public val Public: MethodAccess = MethodAccess(Opcodes.ACC_PUBLIC)
        public val Private: MethodAccess = MethodAccess(Opcodes.ACC_PRIVATE)
        public val Protected: MethodAccess = MethodAccess(Opcodes.ACC_PROTECTED)
        public val Static: MethodAccess = MethodAccess(Opcodes.ACC_STATIC)
        public val Final: MethodAccess = MethodAccess(Opcodes.ACC_FINAL)
        public val Synchronized: MethodAccess = MethodAccess(Opcodes.ACC_SYNCHRONIZED)
        public val Bridge: MethodAccess = MethodAccess(Opcodes.ACC_BRIDGE)
        public val Varargs: MethodAccess = MethodAccess(Opcodes.ACC_VARARGS)
        public val Native: MethodAccess = MethodAccess(Opcodes.ACC_NATIVE)
        public val Abstract: MethodAccess = MethodAccess(Opcodes.ACC_ABSTRACT)
        public val Strict: MethodAccess = MethodAccess(Opcodes.ACC_STRICT)
        public val Synthetic: MethodAccess = MethodAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: MethodAccess = MethodAccess(Opcodes.ACC_MANDATED)

        /**
         * ASM pseudo-flag — deprecated is a §4.7.15 attribute, not a JVMS access_flag; ASM folds
         * it into the access int on read and back into an attribute on write.
         */
        public val Deprecated: MethodAccess = MethodAccess(Opcodes.ACC_DEPRECATED)

        /**
         * Builds flags by composing the companion constants, e.g. `MethodAccess { Public + Static }`.
         */
        public inline operator fun invoke(block: Companion.() -> MethodAccess): MethodAccess = block()
    }
}

private val METHOD_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.PUBLIC,
        AccessFlag.PRIVATE,
        AccessFlag.PROTECTED,
        AccessFlag.STATIC,
        AccessFlag.FINAL,
        AccessFlag.SYNCHRONIZED,
        AccessFlag.BRIDGE,
        AccessFlag.VARARGS,
        AccessFlag.NATIVE,
        AccessFlag.ABSTRACT,
        AccessFlag.STRICT,
        AccessFlag.SYNTHETIC,
        AccessFlag.MANDATED,
        AccessFlag.DEPRECATED,
    )

/**
 * Typed wrapper around JVM `MethodParameters` entry access flags (JVMS §4.7.24).
 */
@JvmInline
public value class ParameterAccess(
    public val raw: Int,
) {
    public val isFinal: Boolean
        get() = raw.hasAll(Opcodes.ACC_FINAL)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: ParameterAccess): ParameterAccess = ParameterAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: ParameterAccess): ParameterAccess = ParameterAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: ParameterAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: ParameterAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: ParameterAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: ParameterAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("ParameterAccess", raw, PARAMETER_FLAGS)

    public companion object {
        public val None: ParameterAccess = ParameterAccess(0)
        public val Final: ParameterAccess = ParameterAccess(Opcodes.ACC_FINAL)
        public val Synthetic: ParameterAccess = ParameterAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ParameterAccess = ParameterAccess(Opcodes.ACC_MANDATED)

        /**
         * Builds flags by composing the companion constants, e.g. `ParameterAccess { Final + Synthetic }`.
         */
        public inline operator fun invoke(block: Companion.() -> ParameterAccess): ParameterAccess = block()
    }
}

private val PARAMETER_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.FINAL,
        AccessFlag.SYNTHETIC,
        AccessFlag.MANDATED,
    )
