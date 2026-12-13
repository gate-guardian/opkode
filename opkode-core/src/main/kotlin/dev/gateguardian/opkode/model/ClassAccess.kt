package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

/**
 * Typed wrapper around JVM `ClassFile.access_flags` (JVMS §4.1).
 *
 * `InnerClasses` attribute entries additionally permit `ACC_PRIVATE`, `ACC_PROTECTED`, and
 * `ACC_STATIC`; those use [InnerClassAccess] instead.
 */
@JvmInline
public value class ClassAccess(
    public val raw: Int,
) {
    public val isPublic: Boolean
        get() = raw.hasAll(Opcodes.ACC_PUBLIC)

    /**
     * Whether `ACC_PUBLIC` is not set (top-level classes have no other visibility flags).
     */
    public val isPackagePrivate: Boolean
        get() = raw.hasNone(Opcodes.ACC_PUBLIC)

    /**
     * The class's visibility; well-formed top-level classes only produce [AccessVisibility.Public]
     * or [AccessVisibility.PackagePrivate].
     */
    public val visibility: AccessVisibility
        get() =
            when {
                raw.hasAll(Opcodes.ACC_PUBLIC) -> AccessVisibility.Public
                raw.hasAll(Opcodes.ACC_PRIVATE) -> AccessVisibility.Private
                raw.hasAll(Opcodes.ACC_PROTECTED) -> AccessVisibility.Protected
                else -> AccessVisibility.PackagePrivate
            }

    public val isFinal: Boolean
        get() = raw.hasAll(Opcodes.ACC_FINAL)

    public val isSuper: Boolean
        get() = raw.hasAll(Opcodes.ACC_SUPER)

    public val isInterface: Boolean
        get() = raw.hasAll(Opcodes.ACC_INTERFACE)

    public val isAbstract: Boolean
        get() = raw.hasAll(Opcodes.ACC_ABSTRACT)

    public val isSynthetic: Boolean
        get() = raw.hasAll(Opcodes.ACC_SYNTHETIC)

    public val isAnnotation: Boolean
        get() = raw.hasAll(Opcodes.ACC_ANNOTATION)

    public val isEnum: Boolean
        get() = raw.hasAll(Opcodes.ACC_ENUM)

    public val isModule: Boolean
        get() = raw.hasAll(Opcodes.ACC_MODULE)

    public val isRecord: Boolean
        get() = raw.hasAll(Opcodes.ACC_RECORD)

    public val isDeprecated: Boolean
        get() = raw.hasAll(Opcodes.ACC_DEPRECATED)

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: ClassAccess): ClassAccess = ClassAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: ClassAccess): ClassAccess = ClassAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: ClassAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: ClassAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: ClassAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: ClassAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("ClassAccess", raw, CLASS_FLAGS)

    public companion object {
        public val None: ClassAccess = ClassAccess(0)
        public val Public: ClassAccess = ClassAccess(Opcodes.ACC_PUBLIC)
        public val Final: ClassAccess = ClassAccess(Opcodes.ACC_FINAL)
        public val Super: ClassAccess = ClassAccess(Opcodes.ACC_SUPER)
        public val Interface: ClassAccess = ClassAccess(Opcodes.ACC_INTERFACE)
        public val Abstract: ClassAccess = ClassAccess(Opcodes.ACC_ABSTRACT)
        public val Synthetic: ClassAccess = ClassAccess(Opcodes.ACC_SYNTHETIC)
        public val Annotation: ClassAccess = ClassAccess(Opcodes.ACC_ANNOTATION)
        public val Enum: ClassAccess = ClassAccess(Opcodes.ACC_ENUM)
        public val Module: ClassAccess = ClassAccess(Opcodes.ACC_MODULE)

        /**
         * ASM pseudo-flag — record classes are marked by the Record attribute (§4.7.30), not a
         * JVMS access_flag; ASM synthesizes this bit on read. Write-side no-op.
         */
        public val Record: ClassAccess = ClassAccess(Opcodes.ACC_RECORD)

        /**
         * ASM pseudo-flag — deprecated is a §4.7.15 attribute, not a JVMS access_flag; ASM folds
         * it into the access int on read and back into an attribute on write.
         */
        public val Deprecated: ClassAccess = ClassAccess(Opcodes.ACC_DEPRECATED)

        /**
         * Builds flags by composing the companion constants, e.g. `ClassAccess { Public + Final }`.
         */
        public inline operator fun invoke(block: Companion.() -> ClassAccess): ClassAccess = block()
    }
}

private val CLASS_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.PUBLIC,
        AccessFlag.FINAL,
        AccessFlag.SUPER,
        AccessFlag.INTERFACE,
        AccessFlag.ABSTRACT,
        AccessFlag.SYNTHETIC,
        AccessFlag.ANNOTATION,
        AccessFlag.ENUM,
        AccessFlag.MODULE,
        AccessFlag.RECORD,
        AccessFlag.DEPRECATED,
    )
