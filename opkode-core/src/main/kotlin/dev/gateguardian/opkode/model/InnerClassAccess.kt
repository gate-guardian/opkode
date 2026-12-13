package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

/**
 * Typed wrapper around JVM `InnerClasses` attribute entry access flags (JVMS §4.7.6).
 *
 * Unlike top-level [ClassAccess], nested types may legally carry `ACC_PRIVATE`, `ACC_PROTECTED`,
 * and `ACC_STATIC`.
 */
@JvmInline
public value class InnerClassAccess(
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
     * The nested type's visibility derived from `ACC_PUBLIC`/`ACC_PRIVATE`/`ACC_PROTECTED`.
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

    /**
     * Combines these flags with [other] (bitwise OR).
     */
    public operator fun plus(other: InnerClassAccess): InnerClassAccess = InnerClassAccess(raw or other.raw)

    /**
     * Returns these flags without [other]'s bits.
     */
    public operator fun minus(other: InnerClassAccess): InnerClassAccess = InnerClassAccess(raw and other.raw.inv())

    /**
     * Checks whether all bits of [flag] are set.
     */
    public operator fun contains(flag: InnerClassAccess): Boolean = raw.hasAll(flag.raw)

    /**
     * Checks whether all of [flags] are set.
     */
    public fun hasAll(flags: InnerClassAccess): Boolean = raw.hasAll(flags.raw)

    /**
     * Checks whether any of [flags] is set.
     */
    public fun hasAny(flags: InnerClassAccess): Boolean = raw.hasAny(flags.raw)

    /**
     * Checks whether none of [flags] is set.
     */
    public fun hasNone(flags: InnerClassAccess): Boolean = raw.hasNone(flags.raw)

    override fun toString(): String = formatAccessFlags("InnerClassAccess", raw, INNER_CLASS_FLAGS)

    public companion object {
        public val None: InnerClassAccess = InnerClassAccess(0)
        public val Public: InnerClassAccess = InnerClassAccess(Opcodes.ACC_PUBLIC)
        public val Private: InnerClassAccess = InnerClassAccess(Opcodes.ACC_PRIVATE)
        public val Protected: InnerClassAccess = InnerClassAccess(Opcodes.ACC_PROTECTED)
        public val Static: InnerClassAccess = InnerClassAccess(Opcodes.ACC_STATIC)
        public val Final: InnerClassAccess = InnerClassAccess(Opcodes.ACC_FINAL)
        public val Interface: InnerClassAccess = InnerClassAccess(Opcodes.ACC_INTERFACE)
        public val Abstract: InnerClassAccess = InnerClassAccess(Opcodes.ACC_ABSTRACT)
        public val Synthetic: InnerClassAccess = InnerClassAccess(Opcodes.ACC_SYNTHETIC)
        public val Annotation: InnerClassAccess = InnerClassAccess(Opcodes.ACC_ANNOTATION)
        public val Enum: InnerClassAccess = InnerClassAccess(Opcodes.ACC_ENUM)

        /**
         * Builds flags by composing the companion constants, e.g. `InnerClassAccess { Private + Static }`.
         */
        public inline operator fun invoke(block: Companion.() -> InnerClassAccess): InnerClassAccess = block()
    }
}

private val INNER_CLASS_FLAGS: List<AccessFlag> =
    listOf(
        AccessFlag.PUBLIC,
        AccessFlag.PRIVATE,
        AccessFlag.PROTECTED,
        AccessFlag.STATIC,
        AccessFlag.FINAL,
        AccessFlag.INTERFACE,
        AccessFlag.ABSTRACT,
        AccessFlag.SYNTHETIC,
        AccessFlag.ANNOTATION,
        AccessFlag.ENUM,
    )
