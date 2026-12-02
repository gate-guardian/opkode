package dev.gateguardian.opkode.core.descriptor

/**
 * Classification of JVM computational and field/return types, aligned with JDK `java.lang.classfile.TypeKind`.
 */
public enum class TypeKind(
    public val slotSize: Int,
    public val descriptor: String?,
) {
    Boolean(slotSize = 1, descriptor = "Z"),
    Byte(slotSize = 1, descriptor = "B"),
    Char(slotSize = 1, descriptor = "C"),
    Short(slotSize = 1, descriptor = "S"),
    Int(slotSize = 1, descriptor = "I"),
    Long(slotSize = 2, descriptor = "J"),
    Float(slotSize = 1, descriptor = "F"),
    Double(slotSize = 2, descriptor = "D"),
    Reference(slotSize = 1, descriptor = null),
    Void(slotSize = 0, descriptor = "V"),
    ;

    /**
     * Whether this kind represents one of the eight JVM primitive value types (`Z`, `B`, `C`, `S`, `I`, `J`, `F`, `D`).
     */
    public val isPrimitive: Boolean
        get() = this != Reference && this != Void

    /**
     * Whether this kind represents a numeric primitive (`byte`, `char`, `short`, `int`, `long`, `float`, `double`).
     */
    public val isNumeric: Boolean
        get() = isPrimitive && this != Boolean

    /**
     * Whether this kind represents an integral primitive (`byte`, `char`, `short`, `int`, `long`).
     */
    public val isIntegral: Boolean
        get() = this == Byte || this == Char || this == Short || this == Int || this == Long

    /**
     * Whether this kind represents a floating-point primitive (`float`, `double`).
     */
    public val isFloatingPoint: Boolean
        get() = this == Float || this == Double

    /**
     * Whether this kind is a sub-int primitive (`boolean`, `byte`, `char`, `short`) widened to `int` on the JVM stack.
     */
    public val isSubword: Boolean
        get() = this == Boolean || this == Byte || this == Char || this == Short

    /**
     * Returns the canonical [TypeDescriptor] for primitive or `Void` kinds, or `null` for [Reference].
     */
    public fun toTypeDescriptorOrNull(): TypeDescriptor? = descriptor?.let(::TypeDescriptor)
}
