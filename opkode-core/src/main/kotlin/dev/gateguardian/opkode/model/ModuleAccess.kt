package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

/**
 * Typed wrapper around JVM `Module` declaration flags (JVMS §4.7.25).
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

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: ModuleAccess): ModuleAccess = ModuleAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: ModuleAccess): ModuleAccess = ModuleAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: ModuleAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: ModuleAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: ModuleAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: ModuleAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("ModuleAccess", raw, MODULE_FLAGS)

    public companion object {
        public val None: ModuleAccess = ModuleAccess(0)
        public val Open: ModuleAccess = ModuleAccess(Opcodes.ACC_OPEN)
        public val Synthetic: ModuleAccess = ModuleAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleAccess = ModuleAccess(Opcodes.ACC_MANDATED)

        /**
         * Builds flags by composing the companion constants, e.g. `ModuleAccess { Open + Synthetic }`.
         */
        public inline operator fun invoke(block: Companion.() -> ModuleAccess): ModuleAccess = block()
    }
}

private val MODULE_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.OPEN,
        AccessFlag.SYNTHETIC,
        AccessFlag.MANDATED,
    )

/**
 * Typed wrapper around JVM `Module.exports` directive flags (JVMS §4.7.25).
 */
@JvmInline
public value class ModuleExportAccess(
    public val raw: Int,
) {
    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: ModuleExportAccess): ModuleExportAccess = ModuleExportAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: ModuleExportAccess): ModuleExportAccess =
        ModuleExportAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: ModuleExportAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: ModuleExportAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: ModuleExportAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: ModuleExportAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("ModuleExportAccess", raw, MODULE_EXPORT_FLAGS)

    public companion object {
        public val None: ModuleExportAccess = ModuleExportAccess(0)
        public val Synthetic: ModuleExportAccess = ModuleExportAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleExportAccess = ModuleExportAccess(Opcodes.ACC_MANDATED)

        /**
         * Builds flags by composing the companion constants,
         * e.g. `ModuleExportAccess { Synthetic + Mandated }`.
         */
        public inline operator fun invoke(block: Companion.() -> ModuleExportAccess): ModuleExportAccess = block()
    }
}

private val MODULE_EXPORT_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.SYNTHETIC,
        AccessFlag.MANDATED,
    )

/**
 * Typed wrapper around JVM `Module.opens` directive flags (JVMS §4.7.25).
 */
@JvmInline
public value class ModuleOpenAccess(
    public val raw: Int,
) {
    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isMandated: Boolean
        get() = raw.hasAll(Opcodes.ACC_MANDATED)

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: ModuleOpenAccess): ModuleOpenAccess = ModuleOpenAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: ModuleOpenAccess): ModuleOpenAccess = ModuleOpenAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: ModuleOpenAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: ModuleOpenAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: ModuleOpenAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: ModuleOpenAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("ModuleOpenAccess", raw, MODULE_OPEN_FLAGS)

    public companion object {
        public val None: ModuleOpenAccess = ModuleOpenAccess(0)
        public val Synthetic: ModuleOpenAccess = ModuleOpenAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleOpenAccess = ModuleOpenAccess(Opcodes.ACC_MANDATED)

        /**
         * Builds flags by composing the companion constants,
         * e.g. `ModuleOpenAccess { Synthetic + Mandated }`.
         */
        public inline operator fun invoke(block: Companion.() -> ModuleOpenAccess): ModuleOpenAccess = block()
    }
}

private val MODULE_OPEN_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.SYNTHETIC,
        AccessFlag.MANDATED,
    )

/**
 * Typed wrapper around JVM `Module.requires` directive flags (JVMS §4.7.25).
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

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: ModuleRequireAccess): ModuleRequireAccess = ModuleRequireAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: ModuleRequireAccess): ModuleRequireAccess =
        ModuleRequireAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: ModuleRequireAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: ModuleRequireAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: ModuleRequireAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: ModuleRequireAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("ModuleRequireAccess", raw, MODULE_REQUIRE_FLAGS)

    public companion object {
        public val None: ModuleRequireAccess = ModuleRequireAccess(0)
        public val Transitive: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_TRANSITIVE)
        public val StaticPhase: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_STATIC_PHASE)
        public val Synthetic: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_SYNTHETIC)
        public val Mandated: ModuleRequireAccess = ModuleRequireAccess(Opcodes.ACC_MANDATED)

        /**
         * Builds flags by composing the companion constants,
         * e.g. `ModuleRequireAccess { Transitive + StaticPhase }`.
         */
        public inline operator fun invoke(block: Companion.() -> ModuleRequireAccess): ModuleRequireAccess = block()
    }
}

private val MODULE_REQUIRE_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.TRANSITIVE,
        AccessFlag.STATIC_PHASE,
        AccessFlag.SYNTHETIC,
        AccessFlag.MANDATED,
    )
