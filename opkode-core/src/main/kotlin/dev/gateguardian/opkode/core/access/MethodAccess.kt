package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

/**
 * Zero-overhead wrapper around JVM method access flags (`ACC_*`).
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

    public val isPackagePrivate: Boolean
        get() = raw.hasNone(VISIBILITY_MASK)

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

    public operator fun plus(other: MethodAccess): MethodAccess = MethodAccess(raw or other.raw)

    public operator fun minus(other: MethodAccess): MethodAccess = MethodAccess(raw and other.raw.inv())

    public operator fun contains(flag: MethodAccess): Boolean = raw.hasAll(flag.raw)

    public fun hasAny(mask: MethodAccess): Boolean = raw.hasAny(mask.raw)

    public fun hasNone(mask: MethodAccess): Boolean = raw.hasNone(mask.raw)

    override fun toString(): String = formatAccessFlags("MethodAccess", raw, METHOD_FLAG_NAMES)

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
        public val Deprecated: MethodAccess = MethodAccess(Opcodes.ACC_DEPRECATED)

        public inline operator fun invoke(block: Companion.() -> MethodAccess): MethodAccess = block()
    }
}

private val METHOD_FLAG_NAMES: List<Pair<Int, String>> =
    listOf(
        Opcodes.ACC_PUBLIC to "PUBLIC",
        Opcodes.ACC_PRIVATE to "PRIVATE",
        Opcodes.ACC_PROTECTED to "PROTECTED",
        Opcodes.ACC_STATIC to "STATIC",
        Opcodes.ACC_FINAL to "FINAL",
        Opcodes.ACC_SYNCHRONIZED to "SYNCHRONIZED",
        Opcodes.ACC_BRIDGE to "BRIDGE",
        Opcodes.ACC_VARARGS to "VARARGS",
        Opcodes.ACC_NATIVE to "NATIVE",
        Opcodes.ACC_ABSTRACT to "ABSTRACT",
        Opcodes.ACC_STRICT to "STRICT",
        Opcodes.ACC_SYNTHETIC to "SYNTHETIC",
        Opcodes.ACC_MANDATED to "MANDATED",
        Opcodes.ACC_DEPRECATED to "DEPRECATED",
    )
