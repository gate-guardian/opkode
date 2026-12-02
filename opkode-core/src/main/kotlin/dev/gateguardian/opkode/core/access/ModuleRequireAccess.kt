package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM `Module.requires` directive flags (JVMS §4.7.25).
 */
@JvmInline
public value class ModuleRequireAccess(
    public val raw: Int,
) {
    public val isTransitive: Boolean
        get() = raw.hasAll(Opcodes.ACC_TRANSITIVE)

    public val isStaticPhase: Boolean
        get() = raw.hasAll(Opcodes.ACC_STATIC_PHASE)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    public operator fun plus(other: ModuleRequireAccess): ModuleRequireAccess = ModuleRequireAccess(raw or other.raw)

    public operator fun minus(other: ModuleRequireAccess): ModuleRequireAccess =
        ModuleRequireAccess(raw and other.raw.inv())

    public operator fun contains(flag: ModuleRequireAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: ModuleRequireAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: ModuleRequireAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("ModuleRequireAccess", raw, MODULE_REQUIRE_FLAG_NAMES)

    public companion object {
        public val None: ModuleRequireAccess = ModuleRequireAccess(0)
        public val Transitive: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_TRANSITIVE)
        public val StaticPhase: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_STATIC_PHASE)
        public val Synthetic: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_MANDATED)

        public inline operator fun invoke(block: Companion.() -> ModuleRequireAccess): ModuleRequireAccess = block()
    }
}

private val MODULE_REQUIRE_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_TRANSITIVE to "TRANSITIVE",
        Opcodes.ACC_STATIC_PHASE to "STATIC_PHASE",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_MANDATED to "MANDATED",
    )
