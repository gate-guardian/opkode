package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM `Module` declaration flags (JVMS §4.7.25).
 */
@JvmInline
public value class ModuleAccess(
    public val raw: Int,
) {
    public val isOpen: Boolean
        get() = raw.hasAll(Opcodes.ACC_OPEN)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    public operator fun plus(other: ModuleAccess): ModuleAccess = ModuleAccess(raw or other.raw)

    public operator fun minus(other: ModuleAccess): ModuleAccess = ModuleAccess(raw and other.raw.inv())

    public operator fun contains(flag: ModuleAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: ModuleAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: ModuleAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("ModuleAccess", raw, MODULE_FLAG_NAMES)

    public companion object {
        public val None: ModuleAccess = ModuleAccess(0)
        public val Open: ModuleAccess = ModuleAccess(Opcodes.ACC_OPEN)
        public val Synthetic: ModuleAccess = ModuleAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleAccess = ModuleAccess(Opcodes.ACC_MANDATED)

        public inline operator fun invoke(block: Companion.() -> ModuleAccess): ModuleAccess = block()
    }
}

private val MODULE_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_OPEN to "OPEN",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_MANDATED to "MANDATED",
    )
