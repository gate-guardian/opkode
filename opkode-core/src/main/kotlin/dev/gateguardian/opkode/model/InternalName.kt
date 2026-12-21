@file:JvmName("InternalNames")

package dev.gateguardian.opkode.model

import org.objectweb.asm.Type
import kotlin.reflect.KClass

/**
 * Typed wrapper around a JVM internal class or array name (e.g. `"java/lang/String"` or `"[I"`).
 *
 * Matches the operand format used by `CONSTANT_Class_info`, `NEW`, `ANEWARRAY`, `CHECKCAST`,
 * `INSTANCEOF`, and method/field owners in ASM.
 */
@JvmInline
public value class InternalName(
    public val value: String,
) {
    init {
        val valid =
            if (value.startsWith('[')) {
                parseNextTypeDescriptor(value, 0, allowVoid = false) == value.length
            } else {
                isValidClassInternalName(value)
            }
        require(valid) { "Invalid JVM internal name: '$value'" }
    }

    /**
     * Whether this internal name represents a JVM array type (starts with `'['`).
     */
    public val isArray: Boolean
        get() = value.startsWith('[')

    /**
     * Dot-separated binary name (e.g. `"java.lang.String"` or `"[Ljava.lang.String;"`).
     */
    public val binaryName: String
        get() = value.replace('/', '.')

    /**
     * Dot-separated package name (e.g. `"java.lang"`), or `""` for default-package and array types.
     */
    public val packageName: String
        get() {
            if (isArray) {
                return ""
            }
            val lastSlash = value.lastIndexOf('/')
            return if (lastSlash > 0) value.substring(0, lastSlash).replace('/', '.') else ""
        }

    /**
     * Simple class name for non-array classes, or [value] for array types.
     */
    public val simpleName: String
        get() {
            if (isArray) {
                return value
            }
            val lastSlash = value.lastIndexOf('/')
            return if (lastSlash >= 0) value.substring(lastSlash + 1) else value
        }

    /**
     * Converts this internal name into a JVM [TypeDescriptor].
     */
    public fun toTypeDescriptor(): TypeDescriptor = if (isArray) TypeDescriptor(value) else TypeDescriptor("L$value;")

    /**
     * Wraps this internal name in [dimensions] array dimensions (returning an array [InternalName]
     * such as `"[Ljava/lang/String;"` or `"[[I"`).
     */
    public fun arrayOf(dimensions: Int = 1): InternalName {
        require(dimensions in 1..MAX_ARRAY_DIMENSIONS) {
            "Array dimensions must be in 1..$MAX_ARRAY_DIMENSIONS, got $dimensions"
        }
        var existing = 0
        while (existing < value.length && value[existing] == '[') {
            existing++
        }
        require(dimensions <= MAX_ARRAY_DIMENSIONS - existing) {
            "Total array dimensions must not exceed $MAX_ARRAY_DIMENSIONS, got ${existing + dimensions}"
        }
        val prefix = "[".repeat(dimensions)
        return if (isArray) InternalName("$prefix$value") else InternalName("${prefix}L$value;")
    }

    /**
     * If this internal name is one of the eight JVM primitive wrapper classes
     * (`java/lang/Boolean` .. `java/lang/Double`), returns the corresponding primitive
     * [TypeDescriptor]; otherwise returns `null` (including for `java/lang/Void`).
     */
    public fun unboxedTypeOrNull(): TypeDescriptor? =
        when (value) {
            "java/lang/Boolean" -> TypeDescriptor.Boolean
            "java/lang/Byte" -> TypeDescriptor.Byte
            "java/lang/Character" -> TypeDescriptor.Char
            "java/lang/Short" -> TypeDescriptor.Short
            "java/lang/Integer" -> TypeDescriptor.Int
            "java/lang/Long" -> TypeDescriptor.Long
            "java/lang/Float" -> TypeDescriptor.Float
            "java/lang/Double" -> TypeDescriptor.Double
            else -> null
        }

    /**
     * Converts this internal name into an ASM [Type].
     */
    public fun toAsmType(): Type = Type.getObjectType(value)

    override fun toString(): String = value

    public companion object {
        public val Object: InternalName = InternalName("java/lang/Object")
        public val String: InternalName = InternalName("java/lang/String")
        public val Class: InternalName = InternalName("java/lang/Class")
        public val Throwable: InternalName = InternalName("java/lang/Throwable")
        public val Record: InternalName = InternalName("java/lang/Record")
        public val Enum: InternalName = InternalName("java/lang/Enum")
        public val Annotation: InternalName = InternalName("java/lang/annotation/Annotation")
        public val Cloneable: InternalName = InternalName("java/lang/Cloneable")
        public val Serializable: InternalName = InternalName("java/io/Serializable")

        /**
         * Creates an [InternalName] from a dot-separated binary class name (e.g. `"java.lang.String"`).
         */
        public fun fromBinaryName(binaryName: String): InternalName {
            require(binaryName.isNotEmpty() && !binaryName.contains('/')) {
                "Invalid binary class name: '$binaryName'"
            }
            return InternalName(binaryName.replace('.', '/'))
        }

        /**
         * Returns the cached [InternalName] for a non-primitive [Class].
         */
        public fun of(clazz: Class<*>): InternalName {
            require(!clazz.isPrimitive) {
                "Primitive class '${clazz.name}' has no InternalName; use TypeDescriptor.of(...) instead"
            }
            return classInternalNameCache.get(clazz)
        }

        /**
         * Returns the [InternalName] for [kClass] (boxing primitive Kotlin types such as `Int::class`
         * to `java/lang/Integer`, matching [of] with a reified type parameter).
         */
        public fun of(kClass: KClass<*>): InternalName = of(kClass.javaObjectType)

        /**
         * Returns the [InternalName] for reified type [T] (boxed for primitive Kotlin types).
         */
        public inline fun <reified T : Any> of(): InternalName = of(T::class.javaObjectType)

        /**
         * Converts an object or array ASM [Type] into an [InternalName].
         */
        public fun of(asmType: Type): InternalName {
            require(asmType.sort == Type.OBJECT || asmType.sort == Type.ARRAY) {
                "ASM Type '${asmType.descriptor}' is not an object or array type"
            }
            return InternalName(asmType.internalName)
        }
    }
}

/** JVM internal name of [T], using the boxed class for primitive Kotlin types. */
public inline fun <reified T : Any> name(): InternalName = InternalName.of<T>()

/**
 * Returns the [InternalName] for this [KClass] (boxing primitive Kotlin types).
 */
public val KClass<*>.internalName: InternalName
    get() = InternalName.of(this)

/**
 * Converts this object or array ASM [Type] into an [InternalName].
 */
public fun Type.toInternalName(): InternalName = InternalName.of(this)

@PublishedApi
internal fun InternalName.requireClassName(context: String): InternalName {
    require(!isArray) { "$context cannot be an array type ('$value')" }
    return this
}

internal fun isValidClassInternalName(
    value: String,
    start: Int = 0,
    end: Int = value.length,
): Boolean {
    var valid = start < end && value[start] != '/' && value[end - 1] != '/'
    var prevSlash = false
    var index = start
    while (valid && index < end) {
        val ch = value[index]
        if (isForbiddenInternalChar(ch) || (ch == '/' && prevSlash)) {
            valid = false
        } else {
            prevSlash = ch == '/'
            index++
        }
    }
    return valid
}

private fun isForbiddenInternalChar(ch: Char): Boolean = ch == '.' || ch == ';' || ch == '['

private val classInternalNameCache: ClassValue<InternalName> =
    object : ClassValue<InternalName>() {
        override fun computeValue(type: Class<*>): InternalName = InternalName(Type.getInternalName(type))
    }
