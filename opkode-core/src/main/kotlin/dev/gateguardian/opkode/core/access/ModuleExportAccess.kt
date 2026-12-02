package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM `Module.exports` directive flags (JVMS §4.7.25).
 */
@JvmInline
public value class ModuleExportAccess(
    public val raw: Int,
) {
    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    public operator fun plus(other: ModuleExportAccess): ModuleExportAccess = ModuleExportAccess(raw or other.raw)

    public operator fun minus(other: ModuleExportAccess): ModuleExportAccess =
        ModuleExportAccess(raw and other.raw.inv())

    public operator fun contains(flag: ModuleExportAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: ModuleExportAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: ModuleExportAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("ModuleExportAccess", raw, MODULE_EXPORT_FLAG_NAMES)

    public companion object {
        public val None: ModuleExportAccess = ModuleExportAccess(0)
        public val Synthetic: ModuleExportAccess = ModuleExportAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleExportAccess = ModuleExportAccess(Opcodes.ACC_MANDATED)

        public inline operator fun invoke(block: Companion.() -> ModuleExportAccess): ModuleExportAccess = block()
    }
}

private val MODULE_EXPORT_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_MANDATED to "MANDATED",
    )
