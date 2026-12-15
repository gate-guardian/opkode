@file:JvmName("AnnotationValues")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.AnnotationArrayBuilder
import dev.gateguardian.opkode.buildAnnotationArray
import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.Type
import org.objectweb.asm.tree.AnnotationNode
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

public val AnnotationNode.typeDescriptor: TypeDescriptor
    get() = TypeDescriptor(desc)

public val AnnotationNode.internalName: InternalName
    get() = typeDescriptor.toInternalName()

/**
 * Returns all annotation attributes as an ordered [Map].
 */
public fun AnnotationNode.valuesMap(): Map<String, Any> {
    val raw = values ?: return emptyMap()
    val map = LinkedHashMap<String, Any>(raw.size / 2)
    var index = 0
    while (index + 1 < raw.size) {
        val key = raw[index] as String
        val value = raw[index + 1]
        if (value != null) {
            map[key] = value
        }
        index += 2
    }
    return map
}

/**
 * Looks up the raw ASM attribute value for [name] without allocating a [Map].
 */
public fun AnnotationNode.rawValue(name: String = "value"): Any? {
    val raw = values ?: return null
    var index = 0
    var found: Any? = null
    while (found == null && index + 1 < raw.size) {
        if (raw[index] == name) {
            found = raw[index + 1]
        }
        index += 2
    }
    return found
}

public operator fun AnnotationNode.set(
    name: String,
    value: Boolean,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Byte,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Char,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Short,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Int,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Long,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Float,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Double,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: String,
): Unit = setRawValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    values: BooleanArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: ByteArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: CharArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: ShortArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: IntArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: LongArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: FloatArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    values: DoubleArray,
): Unit = setRawValue(name, values.toList())

public operator fun AnnotationNode.set(
    name: String,
    type: TypeDescriptor,
): Unit = setRawValue(name, type.toAsmType())

public operator fun AnnotationNode.set(
    name: String,
    type: InternalName,
): Unit = setRawValue(name, type.toAsmType())

public operator fun AnnotationNode.set(
    name: String,
    constant: EnumConstant,
): Unit = setRawValue(name, arrayOf(constant.type.value, constant.name))

public operator fun AnnotationNode.set(
    name: String,
    constant: Enum<*>,
): Unit = set(name, EnumConstant.of(constant))

public operator fun AnnotationNode.set(
    name: String,
    annotation: AnnotationNode,
): Unit = setRawValue(name, annotation)

/**
 * Sets or replaces an array-valued annotation attribute using [AnnotationArrayBuilder].
 */
@OptIn(ExperimentalContracts::class)
public fun AnnotationNode.setArrayValue(
    name: String,
    block: AnnotationArrayBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(name.isNotEmpty()) { "Annotation attribute name must not be empty." }
    val holder = AnnotationNode(desc)
    val child = holder.visitArray(name)
    child.buildAnnotationArray(block)
    setRawValue(name, holder.values[1]!!)
}

/**
 * Removes the annotation attribute named [name], returning `true` if it was present.
 */
public fun AnnotationNode.removeValue(name: String): Boolean {
    val list = values
    var removed = false
    if (list != null) {
        var index = 0
        while (index + 1 < list.size && !removed) {
            if (list[index] == name) {
                list.removeAt(index + 1)
                list.removeAt(index)
                removed = true
            } else {
                index += 2
            }
        }
    }
    return removed
}

private fun AnnotationNode.setRawValue(
    name: String,
    value: Any,
) {
    require(name.isNotEmpty()) { "Annotation attribute name must not be empty." }
    val list = values ?: ArrayList<Any>().also { values = it }
    var index = 0
    while (index + 1 < list.size) {
        if (list[index] == name) {
            list[index + 1] = value
            return
        }
        index += 2
    }
    list.add(name)
    list.add(value)
}

/**
 * Subscript alias for [rawValue].
 */
public operator fun AnnotationNode.get(name: String): Any? = rawValue(name)

/**
 * Reads annotation attribute [name] typed as [T], or `null` if missing or incompatible.
 *
 * Supports primitives/boxed wrappers, [String], primitive arrays, [TypeDescriptor], [InternalName],
 * ASM [Type], [EnumConstant], [AnnotationNode], and runtime [Enum] classes.
 */
public inline fun <reified T : Any> AnnotationNode.getTyped(name: String = "value"): T? = getTyped(name, T::class.java)

/**
 * Reads list-valued annotation attribute [name] with element type [T], or `null` if missing or
 * incompatible.
 */
public inline fun <reified T : Any> AnnotationNode.getTypedList(name: String = "value"): List<T>? =
    getTypedList(name, T::class.java)

private fun AnnotationNode.getBoolean(name: String): Boolean? = rawValue(name) as? Boolean

private fun AnnotationNode.getByte(name: String): Byte? = rawValue(name) as? Byte

private fun AnnotationNode.getChar(name: String): Char? = rawValue(name) as? Char

private fun AnnotationNode.getShort(name: String): Short? = rawValue(name) as? Short

private fun AnnotationNode.getInt(name: String): Int? = rawValue(name) as? Int

private fun AnnotationNode.getLong(name: String): Long? = rawValue(name) as? Long

private fun AnnotationNode.getFloat(name: String): Float? = rawValue(name) as? Float

private fun AnnotationNode.getDouble(name: String): Double? = rawValue(name) as? Double

private fun AnnotationNode.getString(name: String): String? = rawValue(name) as? String

private fun AnnotationNode.getType(name: String): TypeDescriptor? =
    (rawValue(name) as? Type)?.takeIf { it.sort != Type.METHOD }?.let(TypeDescriptor::of)

private fun AnnotationNode.getEnum(name: String): EnumConstant? = toEnumConstantOrNull(rawValue(name))

private fun AnnotationNode.getAnnotation(name: String): AnnotationNode? = rawValue(name) as? AnnotationNode

private fun AnnotationNode.getBooleanList(name: String): List<Boolean>? =
    when (val raw = rawValue(name)) {
        is BooleanArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Boolean }
        else -> null
    }

private fun AnnotationNode.getByteList(name: String): List<Byte>? =
    when (val raw = rawValue(name)) {
        is ByteArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Byte }
        else -> null
    }

private fun AnnotationNode.getCharList(name: String): List<Char>? =
    when (val raw = rawValue(name)) {
        is CharArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Char }
        else -> null
    }

private fun AnnotationNode.getShortList(name: String): List<Short>? =
    when (val raw = rawValue(name)) {
        is ShortArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Short }
        else -> null
    }

private fun AnnotationNode.getIntList(name: String): List<Int>? =
    when (val raw = rawValue(name)) {
        is IntArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Int }
        else -> null
    }

private fun AnnotationNode.getLongList(name: String): List<Long>? =
    when (val raw = rawValue(name)) {
        is LongArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Long }
        else -> null
    }

private fun AnnotationNode.getFloatList(name: String): List<Float>? =
    when (val raw = rawValue(name)) {
        is FloatArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Float }
        else -> null
    }

private fun AnnotationNode.getDoubleList(name: String): List<Double>? =
    when (val raw = rawValue(name)) {
        is DoubleArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Double }
        else -> null
    }

private fun AnnotationNode.getBooleanArray(name: String): BooleanArray? =
    when (val raw = rawValue(name)) {
        is BooleanArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { BooleanArray(it) }) { arr, idx, item ->
                val v = item as? Boolean ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getByteArray(name: String): ByteArray? =
    when (val raw = rawValue(name)) {
        is ByteArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { ByteArray(it) }) { arr, idx, item ->
                val v = item as? Byte ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getCharArray(name: String): CharArray? =
    when (val raw = rawValue(name)) {
        is CharArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { CharArray(it) }) { arr, idx, item ->
                val v = item as? Char ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getShortArray(name: String): ShortArray? =
    when (val raw = rawValue(name)) {
        is ShortArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { ShortArray(it) }) { arr, idx, item ->
                val v = item as? Short ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getIntArray(name: String): IntArray? =
    when (val raw = rawValue(name)) {
        is IntArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { IntArray(it) }) { arr, idx, item ->
                val v = item as? Int ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getLongArray(name: String): LongArray? =
    when (val raw = rawValue(name)) {
        is LongArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { LongArray(it) }) { arr, idx, item ->
                val v = item as? Long ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getFloatArray(name: String): FloatArray? =
    when (val raw = rawValue(name)) {
        is FloatArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { FloatArray(it) }) { arr, idx, item ->
                val v = item as? Float ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getDoubleArray(name: String): DoubleArray? =
    when (val raw = rawValue(name)) {
        is DoubleArray -> {
            raw.copyOf()
        }

        is List<*> -> {
            unboxPrimitiveArray(raw, { DoubleArray(it) }) { arr, idx, item ->
                val v = item as? Double ?: return@unboxPrimitiveArray false
                arr[idx] = v
                true
            }
        }

        else -> {
            null
        }
    }

private fun AnnotationNode.getStringList(name: String): List<String>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull { it as? String }

private fun AnnotationNode.getTypeList(name: String): List<TypeDescriptor>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull { item ->
        (item as? Type)?.takeIf { it.sort != Type.METHOD }?.let(TypeDescriptor::of)
    }

private fun AnnotationNode.getEnumList(name: String): List<EnumConstant>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull(::toEnumConstantOrNull)

private fun AnnotationNode.getAnnotationList(name: String): List<AnnotationNode>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull { it as? AnnotationNode }

@PublishedApi
@JvmSynthetic
@Suppress("UNCHECKED_CAST", "CyclomaticComplexMethod")
internal fun <T : Any> AnnotationNode.getTyped(
    name: String,
    targetClass: Class<T>,
): T? {
    val result: Any? =
        when (targetClass) {
            Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> getBoolean(name)
            Byte::class.javaPrimitiveType, Byte::class.javaObjectType -> getByte(name)
            Char::class.javaPrimitiveType, Char::class.javaObjectType -> getChar(name)
            Short::class.javaPrimitiveType, Short::class.javaObjectType -> getShort(name)
            Int::class.javaPrimitiveType, Int::class.javaObjectType -> getInt(name)
            Long::class.javaPrimitiveType, Long::class.javaObjectType -> getLong(name)
            Float::class.javaPrimitiveType, Float::class.javaObjectType -> getFloat(name)
            Double::class.javaPrimitiveType, Double::class.javaObjectType -> getDouble(name)
            String::class.java -> getString(name)
            BooleanArray::class.java -> getBooleanArray(name)
            ByteArray::class.java -> getByteArray(name)
            CharArray::class.java -> getCharArray(name)
            ShortArray::class.java -> getShortArray(name)
            IntArray::class.java -> getIntArray(name)
            LongArray::class.java -> getLongArray(name)
            FloatArray::class.java -> getFloatArray(name)
            DoubleArray::class.java -> getDoubleArray(name)
            TypeDescriptor::class.java -> getType(name)
            InternalName::class.java -> getType(name)?.takeIf { it.isReference }?.toInternalName()
            Type::class.java -> rawValue(name) as? Type
            EnumConstant::class.java -> getEnum(name)
            AnnotationNode::class.java -> getAnnotation(name)
            else -> resolveCustomAnnotationValue(name, targetClass)
        }
    return result as T?
}

private fun <T : Any> AnnotationNode.resolveCustomAnnotationValue(
    name: String,
    targetClass: Class<T>,
): Any? =
    if (targetClass.isEnum) {
        val enumConst = getEnum(name)
        val expectedDesc = TypeDescriptor.of(targetClass)
        enumConst
            ?.takeIf { it.type == expectedDesc }
            ?.let { targetClass.enumConstants.firstOrNull { constant -> (constant as Enum<*>).name == it.name } }
    } else {
        rawValue(name)?.takeIf(targetClass::isInstance)
    }

@PublishedApi
@JvmSynthetic
@Suppress("UNCHECKED_CAST", "CyclomaticComplexMethod")
internal fun <T : Any> AnnotationNode.getTypedList(
    name: String,
    elementClass: Class<T>,
): List<T>? {
    val result: List<*>? =
        when (elementClass) {
            Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> {
                getBooleanList(name)
            }

            Byte::class.javaPrimitiveType, Byte::class.javaObjectType -> {
                getByteList(name)
            }

            Char::class.javaPrimitiveType, Char::class.javaObjectType -> {
                getCharList(name)
            }

            Short::class.javaPrimitiveType, Short::class.javaObjectType -> {
                getShortList(name)
            }

            Int::class.javaPrimitiveType, Int::class.javaObjectType -> {
                getIntList(name)
            }

            Long::class.javaPrimitiveType, Long::class.javaObjectType -> {
                getLongList(name)
            }

            Float::class.javaPrimitiveType, Float::class.javaObjectType -> {
                getFloatList(name)
            }

            Double::class.javaPrimitiveType, Double::class.javaObjectType -> {
                getDoubleList(name)
            }

            String::class.java -> {
                getStringList(name)
            }

            TypeDescriptor::class.java -> {
                getTypeList(name)
            }

            InternalName::class.java -> {
                getTypeList(name)?.takeIf { list -> list.all { it.isReference } }?.map {
                    it.toInternalName()
                }
            }

            Type::class.java -> {
                (rawValue(name) as? List<*>)?.mapAllOrNull { it as? Type }
            }

            EnumConstant::class.java -> {
                getEnumList(name)
            }

            AnnotationNode::class.java -> {
                getAnnotationList(name)
            }

            else -> {
                resolveCustomAnnotationList(name, elementClass)
            }
        }
    return result as List<T>?
}

private fun <T : Any> AnnotationNode.resolveCustomAnnotationList(
    name: String,
    elementClass: Class<T>,
): List<*>? =
    if (elementClass.isEnum) {
        val expectedDesc = TypeDescriptor.of(elementClass)
        getEnumList(name)?.mapAllOrNull { item ->
            val enumConst = item as EnumConstant
            if (enumConst.type != expectedDesc) {
                null
            } else {
                elementClass.enumConstants.firstOrNull { (it as Enum<*>).name == enumConst.name }
            }
        }
    } else {
        (rawValue(name) as? List<*>)?.mapAllOrNull { if (elementClass.isInstance(it)) it else null }
    }

private inline fun <A> unboxPrimitiveArray(
    raw: List<*>,
    allocate: (Int) -> A,
    assign: (A, Int, Any?) -> Boolean,
): A? {
    val array = allocate(raw.size)
    var valid = true
    var index = 0
    while (valid && index < raw.size) {
        if (!assign(array, index, raw[index])) {
            valid = false
        }
        index++
    }
    return if (valid) array else null
}

private inline fun <T : Any> List<*>.mapAllOrNull(transform: (Any?) -> T?): List<T>? {
    val result = ArrayList<T>(size)
    var valid = true
    var index = 0
    while (valid && index < size) {
        val converted = transform(this[index])
        if (converted != null) {
            result.add(converted)
        } else {
            valid = false
        }
        index++
    }
    return if (valid) result else null
}

private fun toEnumConstantOrNull(raw: Any?): EnumConstant? {
    val pair = raw as? Array<*>
    val desc = if (pair != null && pair.size == 2) pair[0] as? String else null
    val constName = if (pair != null && pair.size == 2) pair[1] as? String else null
    return if (desc != null && constName != null) {
        EnumConstant(TypeDescriptor(desc), constName)
    } else {
        null
    }
}
