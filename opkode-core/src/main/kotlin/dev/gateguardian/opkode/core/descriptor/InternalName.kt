@file:JvmName("InternalNames")

package dev.gateguardian.opkode.core.descriptor

import org.objectweb.asm.Type
import kotlin.reflect.KClass

/**
 * Zero-overhead wrapper around a JVM internal class or array name (e.g. `"java/lang/String"` or `"[I"`).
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
     * Converts this internal name into an ASM [Type].
     */
    public fun toAsmType(): Type = Type.getObjectType(value)

    override fun toString(): String = value

    public companion object {
        public val Object: InternalName = InternalName("java/lang/Object")
        public val String: InternalName = InternalName("java/lang/String")
        public val Class: InternalName = InternalName("java/lang/Class")
        public val Throwable: InternalName = InternalName("java/lang/Throwable")
        public val Exception: InternalName = InternalName("java/lang/Exception")
        public val RuntimeException: InternalName = InternalName("java/lang/RuntimeException")
        public val UnsupportedOperationException: InternalName =
            InternalName("java/lang/UnsupportedOperationException")
        public val Cloneable: InternalName = InternalName("java/lang/Cloneable")
        public val Serializable: InternalName = InternalName("java/io/Serializable")
        public val Record: InternalName = InternalName("java/lang/Record")
        public val Enum: InternalName = InternalName("java/lang/Enum")
        public val Annotation: InternalName = InternalName("java/lang/annotation/Annotation")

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
         * Returns the [InternalName] for a non-primitive [Class].
         */
        public fun of(clazz: Class<*>): InternalName {
            require(!clazz.isPrimitive) {
                "Primitive class '${clazz.name}' has no InternalName; use TypeDescriptor.of(...) instead."
            }
            return InternalName(Type.getInternalName(clazz))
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
                "ASM Type '${asmType.descriptor}' is not an object or array type."
            }
            return InternalName(asmType.internalName)
        }
    }
}

/**
 * Returns the [InternalName] for this [KClass] (boxing primitive Kotlin types).
 */
public val KClass<*>.internalName: InternalName
    get() = InternalName.of(this)

/**
 * Converts this object or array ASM [Type] into an [InternalName].
 */
public fun Type.toInternalName(): InternalName = InternalName.of(this)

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
