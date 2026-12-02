package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM `MethodParameters` entry access flags (JVMS §4.7.24).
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

    public operator fun plus(other: ParameterAccess): ParameterAccess = ParameterAccess(raw or other.raw)

    public operator fun minus(other: ParameterAccess): ParameterAccess = ParameterAccess(raw and other.raw.inv())

    public operator fun contains(flag: ParameterAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: ParameterAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: ParameterAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("ParameterAccess", raw, PARAMETER_FLAG_NAMES)

    public companion object {
        public val None: ParameterAccess = ParameterAccess(0)
        public val Final: ParameterAccess = ParameterAccess(Opcodes.ACC_FINAL)
        public val Synthetic: ParameterAccess = ParameterAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ParameterAccess = ParameterAccess(Opcodes.ACC_MANDATED)

        public inline operator fun invoke(block: Companion.() -> ParameterAccess): ParameterAccess = block()
    }
}

private val PARAMETER_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_FINAL to "FINAL",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_MANDATED to "MANDATED",
    )
