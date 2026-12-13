package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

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
