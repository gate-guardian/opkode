@file:JvmName("TypeDescriptors")

package dev.gateguardian.opkode.model

import org.objectweb.asm.Type
import kotlin.reflect.KClass

/**
 * Typed wrapper around a JVM field or return type descriptor (JVMS §4.3.2).
 */
@JvmInline
public value class TypeDescriptor(
    public val value: String,
) {
    init {
        require(parseNextTypeDescriptor(value, 0, allowVoid = true) == value.length) {
            "Invalid JVM type descriptor: '$value'"
        }
    }

    /**
     * JVMS computational and field/return type classification.
     */
    public val kind: TypeKind
        get() =
            when (value[0]) {
                'V' -> TypeKind.Void
                'Z' -> TypeKind.Boolean
                'C' -> TypeKind.Char
                'B' -> TypeKind.Byte
                'S' -> TypeKind.Short
                'I' -> TypeKind.Int
                'F' -> TypeKind.Float
                'J' -> TypeKind.Long
                'D' -> TypeKind.Double
                else -> TypeKind.Reference
            }

    /**
     * Number of local variable / operand stack slots occupied by a value of this type (`0`, `1`, or `2`).
     */
    public val slotSize: Int
        get() = slotSizeForDescriptorChar(value[0])

    public val isVoid: Boolean
        get() = value == "V"

    public val isPrimitive: Boolean
        get() = value.length == 1 && value[0] != 'V'

    public val isReference: Boolean
        get() = value[0] == 'L' || value[0] == '['

    public val isObject: Boolean
        get() = value[0] == 'L'

    public val isArray: Boolean
        get() = value[0] == '['

    /**
     * Number of array dimensions (`0` if not an array).
     */
    public val arrayDimensions: Int
        get() {
            var count = 0
            while (count < value.length && value[count] == '[') {
                count++
            }
            return count
        }

    /**
     * Returns the immediate component type of an array descriptor (stripping one `'['`).
     */
    public fun componentType(): TypeDescriptor {
        require(isArray) { "Descriptor '$value' is not an array type." }
        return TypeDescriptor(value.substring(1))
    }

    /**
     * Returns the innermost element type of an array descriptor (stripping all leading `'['`).
     */
    public fun elementType(): TypeDescriptor {
        require(isArray) { "Descriptor '$value' is not an array type." }
        return TypeDescriptor(value.substring(arrayDimensions))
    }

    /**
     * Wraps this non-void type descriptor in [dimensions] array dimensions.
     */
    public fun arrayOf(dimensions: Int = 1): TypeDescriptor {
        require(!isVoid) { "Cannot form an array of void ('V')." }
        require(dimensions in 1..MAX_ARRAY_DIMENSIONS) {
            "Array dimensions must be in 1..$MAX_ARRAY_DIMENSIONS, got $dimensions."
        }
        val existing = arrayDimensions
        require(dimensions <= MAX_ARRAY_DIMENSIONS - existing) {
            "Total array dimensions must not exceed $MAX_ARRAY_DIMENSIONS, got ${existing + dimensions}."
        }
        return TypeDescriptor("[".repeat(dimensions) + value)
    }

    /**
     * Converts an object or array descriptor into an [InternalName].
     */
    public fun toInternalName(): InternalName =
        when (value[0]) {
            'L' -> InternalName(value.substring(1, value.length - 1))
            '[' -> InternalName(value)
            else -> throw IllegalArgumentException("Descriptor '$value' does not represent a reference type.")
        }

    /**
     * If this descriptor is one of the eight JVM primitive types (`Z`, `B`, `C`, `S`, `I`, `J`,
     * `F`, `D`), returns its boxed wrapper [InternalName]; otherwise returns `null` (including
     * for `V`).
     */
    public fun boxedInternalNameOrNull(): InternalName? = kind.wrapperInternalName

    /**
     * If this descriptor is one of the eight JVM primitive types, returns its boxed wrapper
     * [TypeDescriptor]; otherwise returns `null` (including for `V`).
     */
    public fun boxedTypeOrNull(): TypeDescriptor? =
        when (value[0]) {
            'Z' -> BOXED_BOOLEAN
            'B' -> BOXED_BYTE
            'C' -> BOXED_CHAR
            'S' -> BOXED_SHORT
            'I' -> BOXED_INT
            'J' -> BOXED_LONG
            'F' -> BOXED_FLOAT
            'D' -> BOXED_DOUBLE
            else -> null
        }

    /**
     * If this descriptor is one of the eight JVM primitive wrapper types (`Ljava/lang/Boolean;`
     * .. `Ljava/lang/Double;`), returns the unboxed primitive [TypeDescriptor]; otherwise returns
     * `null` (including for `Ljava/lang/Void;`).
     */
    public fun unboxedTypeOrNull(): TypeDescriptor? =
        when (value) {
            "Ljava/lang/Boolean;" -> Boolean
            "Ljava/lang/Byte;" -> Byte
            "Ljava/lang/Character;" -> Char
            "Ljava/lang/Short;" -> Short
            "Ljava/lang/Integer;" -> Int
            "Ljava/lang/Long;" -> Long
            "Ljava/lang/Float;" -> Float
            "Ljava/lang/Double;" -> Double
            else -> null
        }

    /**
     * Converts this descriptor into an ASM [Type].
     */
    public fun toAsmType(): Type = Type.getType(value)

    override fun toString(): String = value

    public companion object {
        public val Void: TypeDescriptor = TypeDescriptor("V")
        public val Boolean: TypeDescriptor = TypeDescriptor("Z")
        public val Char: TypeDescriptor = TypeDescriptor("C")
        public val Byte: TypeDescriptor = TypeDescriptor("B")
        public val Short: TypeDescriptor = TypeDescriptor("S")
        public val Int: TypeDescriptor = TypeDescriptor("I")
        public val Float: TypeDescriptor = TypeDescriptor("F")
        public val Long: TypeDescriptor = TypeDescriptor("J")
        public val Double: TypeDescriptor = TypeDescriptor("D")
        public val Object: TypeDescriptor = TypeDescriptor("Ljava/lang/Object;")
        public val String: TypeDescriptor = TypeDescriptor("Ljava/lang/String;")
        public val Class: TypeDescriptor = TypeDescriptor("Ljava/lang/Class;")
        public val Throwable: TypeDescriptor = TypeDescriptor("Ljava/lang/Throwable;")

        /**
         * Returns the cached [TypeDescriptor] for [clazz].
         */
        public fun of(clazz: Class<*>): TypeDescriptor =
            if (clazz.isPrimitive) {
                primitiveTypeDescriptorOrNull(clazz)!!
            } else {
                classTypeDescriptorCache.get(clazz)
            }

        /**
         * Returns the [TypeDescriptor] for [kClass].
         */
        public fun of(kClass: KClass<*>): TypeDescriptor = of(kClass.java)

        /**
         * Returns the [TypeDescriptor] for reified type [T], preserving primitive vs boxed distinction
         * for nullable types (e.g. `Int` -> `I`, `Int?` -> `Ljava/lang/Integer;`).
         *
         * Note: `TypeDescriptor.of<Unit>()` returns `Lkotlin/Unit;` because Kotlin `Unit` is a JVM
         * reference type. Use [TypeDescriptor.Void] for JVM `void` (`V`).
         */
        public inline fun <reified T> of(): TypeDescriptor = ofReified(T::class.java, isNullable = null is T)

        @PublishedApi
        @JvmSynthetic
        internal fun ofReified(
            clazz: Class<*>,
            isNullable: Boolean,
        ): TypeDescriptor =
            when {
                clazz.isPrimitive -> {
                    val primitive = primitiveTypeDescriptorOrNull(clazz)!!
                    if (isNullable) {
                        primitive.boxedTypeOrNull() ?: VOID_BOXED_DESCRIPTOR
                    } else {
                        primitive
                    }
                }

                !isNullable -> {
                    unboxWrapperDescriptor(clazz) ?: classTypeDescriptorCache.get(clazz)
                }

                else -> {
                    classTypeDescriptorCache.get(clazz)
                }
            }

        /**
         * Converts a non-method ASM [Type] into a [TypeDescriptor].
         */
        public fun of(asmType: Type): TypeDescriptor {
            require(asmType.sort != Type.METHOD) {
                "ASM Type '${asmType.descriptor}' is a method descriptor; use MethodDescriptor.of(...) instead."
            }
            return TypeDescriptor(asmType.descriptor)
        }

        /**
         * Returns an array [TypeDescriptor] with [dimensions] over reified element type [T].
         */
        public inline fun <reified T> arrayOf(dimensions: Int = 1): TypeDescriptor = of<T>().arrayOf(dimensions)

        /**
         * Creates a [TypeDescriptor] from a JVM internal class or array name (e.g. `"java/lang/String"`
         * or `"[I"`).
         */
        public fun fromInternalName(internalName: String): TypeDescriptor =
            InternalName(internalName).toTypeDescriptor()

        /**
         * Creates a [TypeDescriptor] from a dot-separated binary class or array name (e.g.
         * `"java.lang.String"`).
         */
        public fun fromBinaryName(binaryName: String): TypeDescriptor =
            InternalName.fromBinaryName(binaryName).toTypeDescriptor()
    }
}

/**
 * Returns the [TypeDescriptor] for this [KClass].
 */
public val KClass<*>.typeDescriptor: TypeDescriptor
    get() = TypeDescriptor.of(this)

/**
 * Converts this non-method ASM [Type] into a [TypeDescriptor].
 */
public fun Type.toTypeDescriptor(): TypeDescriptor = TypeDescriptor.of(this)

private val BOXED_BOOLEAN: TypeDescriptor = TypeDescriptor("Ljava/lang/Boolean;")
private val BOXED_CHAR: TypeDescriptor = TypeDescriptor("Ljava/lang/Character;")
private val BOXED_BYTE: TypeDescriptor = TypeDescriptor("Ljava/lang/Byte;")
private val BOXED_SHORT: TypeDescriptor = TypeDescriptor("Ljava/lang/Short;")
private val BOXED_INT: TypeDescriptor = TypeDescriptor("Ljava/lang/Integer;")
private val BOXED_FLOAT: TypeDescriptor = TypeDescriptor("Ljava/lang/Float;")
private val BOXED_LONG: TypeDescriptor = TypeDescriptor("Ljava/lang/Long;")
private val BOXED_DOUBLE: TypeDescriptor = TypeDescriptor("Ljava/lang/Double;")
private val VOID_BOXED_DESCRIPTOR: TypeDescriptor = TypeDescriptor("Ljava/lang/Void;")

private val classTypeDescriptorCache: ClassValue<TypeDescriptor> =
    object : ClassValue<TypeDescriptor>() {
        override fun computeValue(type: Class<*>): TypeDescriptor = TypeDescriptor(Type.getDescriptor(type))
    }

private fun primitiveTypeDescriptorOrNull(clazz: Class<*>): TypeDescriptor? =
    when (clazz) {
        Boolean::class.javaPrimitiveType -> TypeDescriptor.Boolean
        Char::class.javaPrimitiveType -> TypeDescriptor.Char
        Byte::class.javaPrimitiveType -> TypeDescriptor.Byte
        Short::class.javaPrimitiveType -> TypeDescriptor.Short
        Int::class.javaPrimitiveType -> TypeDescriptor.Int
        Float::class.javaPrimitiveType -> TypeDescriptor.Float
        Long::class.javaPrimitiveType -> TypeDescriptor.Long
        Double::class.javaPrimitiveType -> TypeDescriptor.Double
        java.lang.Void.TYPE -> TypeDescriptor.Void
        else -> null
    }

private fun unboxWrapperDescriptor(clazz: Class<*>): TypeDescriptor? =
    when (clazz) {
        Boolean::class.javaObjectType -> TypeDescriptor.Boolean
        Char::class.javaObjectType -> TypeDescriptor.Char
        Byte::class.javaObjectType -> TypeDescriptor.Byte
        Short::class.javaObjectType -> TypeDescriptor.Short
        Int::class.javaObjectType -> TypeDescriptor.Int
        Float::class.javaObjectType -> TypeDescriptor.Float
        Long::class.javaObjectType -> TypeDescriptor.Long
        Double::class.javaObjectType -> TypeDescriptor.Double
        else -> null
    }

internal fun slotSizeForDescriptorChar(firstChar: Char): Int =
    when (firstChar) {
        'V' -> 0
        'J', 'D' -> 2
        else -> 1
    }

internal const val MAX_ARRAY_DIMENSIONS: Int = 255

internal fun parseNextTypeDescriptor(
    desc: String,
    startIndex: Int,
    allowVoid: Boolean,
): Int {
    var index = startIndex
    var dimensions = 0
    while (index < desc.length && desc[index] == '[' && dimensions <= MAX_ARRAY_DIMENSIONS) {
        dimensions++
        index++
    }
    return if (dimensions > MAX_ARRAY_DIMENSIONS || index >= desc.length) {
        -1
    } else {
        parseTypeAtom(desc, index, allowVoid && dimensions == 0)
    }
}

private fun parseTypeAtom(
    desc: String,
    index: Int,
    allowVoid: Boolean,
): Int =
    when (desc[index]) {
        'V' -> {
            if (allowVoid) index + 1 else -1
        }

        'Z', 'C', 'B', 'S', 'I', 'F', 'J', 'D' -> {
            index + 1
        }

        'L' -> {
            val semi = desc.indexOf(';', startIndex = index + 1)
            if (semi > index + 1 && isValidClassInternalName(desc, index + 1, semi)) semi + 1 else -1
        }

        else -> {
            -1
        }
    }

/**
 * Classification of JVM computational and field/return types, aligned with JDK `java.lang.classfile.TypeKind`.
 */
public enum class TypeKind(
    public val slotSize: Int,
    public val descriptor: String?,
    public val wrapperInternalName: InternalName? = null,
) {
    Boolean(slotSize = 1, descriptor = "Z", wrapperInternalName = InternalName("java/lang/Boolean")),
    Byte(slotSize = 1, descriptor = "B", wrapperInternalName = InternalName("java/lang/Byte")),
    Char(slotSize = 1, descriptor = "C", wrapperInternalName = InternalName("java/lang/Character")),
    Short(slotSize = 1, descriptor = "S", wrapperInternalName = InternalName("java/lang/Short")),
    Int(slotSize = 1, descriptor = "I", wrapperInternalName = InternalName("java/lang/Integer")),
    Long(slotSize = 2, descriptor = "J", wrapperInternalName = InternalName("java/lang/Long")),
    Float(slotSize = 1, descriptor = "F", wrapperInternalName = InternalName("java/lang/Float")),
    Double(slotSize = 2, descriptor = "D", wrapperInternalName = InternalName("java/lang/Double")),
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
