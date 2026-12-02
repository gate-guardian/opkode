@file:JvmName("AnnotationNodes")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree.annotation

import dev.gateguardian.opkode.core.annotation.AnnotationArrayBuilder
import dev.gateguardian.opkode.core.annotation.AnnotationBuilder
import dev.gateguardian.opkode.core.annotation.EnumConstant
import dev.gateguardian.opkode.core.annotation.buildAnnotation
import dev.gateguardian.opkode.core.annotation.buildAnnotationArray
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.tree.node.methodDescriptor
import org.objectweb.asm.Type
import org.objectweb.asm.tree.AnnotationNode
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.RecordComponentNode
import org.objectweb.asm.tree.TypeAnnotationNode
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

public fun ClassNode.allAnnotations(): Sequence<AnnotationNode> =
    visibleAnnotations.orEmpty().asSequence() + invisibleAnnotations.orEmpty().asSequence()

public fun ClassNode.findAnnotation(type: TypeDescriptor): AnnotationNode? =
    allAnnotations().firstOrNull { it.desc == type.value }

public fun ClassNode.findAnnotation(type: InternalName): AnnotationNode? = findAnnotation(type.toTypeDescriptor())

public fun ClassNode.hasAnnotation(type: TypeDescriptor): Boolean = findAnnotation(type) != null

public fun ClassNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun ClassNode.removeAnnotation(type: TypeDescriptor): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.value)

public fun ClassNode.removeAnnotation(type: InternalName): Boolean = removeAnnotation(type.toTypeDescriptor())

public fun ClassNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    visibleTypeAnnotations.orEmpty().asSequence() + invisibleTypeAnnotations.orEmpty().asSequence()

public fun ClassNode.findTypeAnnotation(type: TypeDescriptor): TypeAnnotationNode? =
    allTypeAnnotations().firstOrNull { it.desc == type.value }

public fun ClassNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? =
    findTypeAnnotation(type.toTypeDescriptor())

public inline fun <reified A : Annotation> ClassNode.findAnnotation(): AnnotationNode? =
    findAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> ClassNode.hasAnnotation(): Boolean = hasAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> ClassNode.removeAnnotation(): Boolean =
    removeAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> ClassNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(TypeDescriptor.of<A>())

public fun FieldNode.allAnnotations(): Sequence<AnnotationNode> =
    visibleAnnotations.orEmpty().asSequence() + invisibleAnnotations.orEmpty().asSequence()

public fun FieldNode.findAnnotation(type: TypeDescriptor): AnnotationNode? =
    allAnnotations().firstOrNull { it.desc == type.value }

public fun FieldNode.findAnnotation(type: InternalName): AnnotationNode? = findAnnotation(type.toTypeDescriptor())

public fun FieldNode.hasAnnotation(type: TypeDescriptor): Boolean = findAnnotation(type) != null

public fun FieldNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun FieldNode.removeAnnotation(type: TypeDescriptor): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.value)

public fun FieldNode.removeAnnotation(type: InternalName): Boolean = removeAnnotation(type.toTypeDescriptor())

public fun FieldNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    visibleTypeAnnotations.orEmpty().asSequence() + invisibleTypeAnnotations.orEmpty().asSequence()

public fun FieldNode.findTypeAnnotation(type: TypeDescriptor): TypeAnnotationNode? =
    allTypeAnnotations().firstOrNull { it.desc == type.value }

public fun FieldNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? =
    findTypeAnnotation(type.toTypeDescriptor())

public inline fun <reified A : Annotation> FieldNode.findAnnotation(): AnnotationNode? =
    findAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> FieldNode.hasAnnotation(): Boolean = hasAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> FieldNode.removeAnnotation(): Boolean =
    removeAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> FieldNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(TypeDescriptor.of<A>())

public fun MethodNode.allAnnotations(): Sequence<AnnotationNode> =
    visibleAnnotations.orEmpty().asSequence() + invisibleAnnotations.orEmpty().asSequence()

public fun MethodNode.findAnnotation(type: TypeDescriptor): AnnotationNode? =
    allAnnotations().firstOrNull { it.desc == type.value }

public fun MethodNode.findAnnotation(type: InternalName): AnnotationNode? = findAnnotation(type.toTypeDescriptor())

public fun MethodNode.hasAnnotation(type: TypeDescriptor): Boolean = findAnnotation(type) != null

public fun MethodNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun MethodNode.removeAnnotation(type: TypeDescriptor): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.value)

public fun MethodNode.removeAnnotation(type: InternalName): Boolean = removeAnnotation(type.toTypeDescriptor())

public fun MethodNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    visibleTypeAnnotations.orEmpty().asSequence() + invisibleTypeAnnotations.orEmpty().asSequence()

public fun MethodNode.findTypeAnnotation(type: TypeDescriptor): TypeAnnotationNode? =
    allTypeAnnotations().firstOrNull { it.desc == type.value }

public fun MethodNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? =
    findTypeAnnotation(type.toTypeDescriptor())

public inline fun <reified A : Annotation> MethodNode.findAnnotation(): AnnotationNode? =
    findAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> MethodNode.hasAnnotation(): Boolean = hasAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> MethodNode.removeAnnotation(): Boolean =
    removeAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> MethodNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(TypeDescriptor.of<A>())

public fun RecordComponentNode.allAnnotations(): Sequence<AnnotationNode> =
    visibleAnnotations.orEmpty().asSequence() + invisibleAnnotations.orEmpty().asSequence()

public fun RecordComponentNode.findAnnotation(type: TypeDescriptor): AnnotationNode? =
    allAnnotations().firstOrNull { it.desc == type.value }

public fun RecordComponentNode.findAnnotation(type: InternalName): AnnotationNode? =
    findAnnotation(type.toTypeDescriptor())

public fun RecordComponentNode.hasAnnotation(type: TypeDescriptor): Boolean = findAnnotation(type) != null

public fun RecordComponentNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun RecordComponentNode.removeAnnotation(type: TypeDescriptor): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.value)

public fun RecordComponentNode.removeAnnotation(type: InternalName): Boolean = removeAnnotation(type.toTypeDescriptor())

public fun RecordComponentNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    visibleTypeAnnotations.orEmpty().asSequence() + invisibleTypeAnnotations.orEmpty().asSequence()

public fun RecordComponentNode.findTypeAnnotation(type: TypeDescriptor): TypeAnnotationNode? =
    allTypeAnnotations().firstOrNull { it.desc == type.value }

public fun RecordComponentNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? =
    findTypeAnnotation(type.toTypeDescriptor())

public inline fun <reified A : Annotation> RecordComponentNode.findAnnotation(): AnnotationNode? =
    findAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> RecordComponentNode.hasAnnotation(): Boolean =
    hasAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> RecordComponentNode.removeAnnotation(): Boolean =
    removeAnnotation(TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> RecordComponentNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(TypeDescriptor.of<A>())

/**
 * Returns all visible and invisible annotations attached to parameter [parameterIndex].
 */
public fun MethodNode.parameterAnnotations(parameterIndex: Int): Sequence<AnnotationNode> {
    checkMethodParameterIndex(parameterIndex)
    val visible = visibleParameterAnnotations?.getOrNull(parameterIndex).orEmpty().asSequence()
    val invisible = invisibleParameterAnnotations?.getOrNull(parameterIndex).orEmpty().asSequence()
    return visible + invisible
}

public fun MethodNode.findParameterAnnotation(
    parameterIndex: Int,
    type: TypeDescriptor,
): AnnotationNode? = parameterAnnotations(parameterIndex).firstOrNull { it.desc == type.value }

public fun MethodNode.findParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
): AnnotationNode? = findParameterAnnotation(parameterIndex, type.toTypeDescriptor())

public fun MethodNode.hasParameterAnnotation(
    parameterIndex: Int,
    type: TypeDescriptor,
): Boolean = findParameterAnnotation(parameterIndex, type) != null

public fun MethodNode.hasParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
): Boolean = findParameterAnnotation(parameterIndex, type) != null

/**
 * Builds and attaches a parameter [AnnotationNode] to parameter [parameterIndex] on this [MethodNode].
 */
public fun MethodNode.addParameterAnnotation(
    parameterIndex: Int,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    val paramCount = checkMethodParameterIndex(parameterIndex)
    val node = buildAnnotationNode(type, block)
    if (visible) {
        val slots = ensureParamAnnotationSlots(visibleParameterAnnotations, paramCount)
        slots[parameterIndex] = appendAnnotationNode(slots[parameterIndex], node)
        visibleParameterAnnotations = slots
        if (visibleAnnotableParameterCount in 1..parameterIndex) {
            visibleAnnotableParameterCount = parameterIndex + 1
        }
    } else {
        val slots = ensureParamAnnotationSlots(invisibleParameterAnnotations, paramCount)
        slots[parameterIndex] = appendAnnotationNode(slots[parameterIndex], node)
        invisibleParameterAnnotations = slots
        if (invisibleAnnotableParameterCount in 1..parameterIndex) {
            invisibleAnnotableParameterCount = parameterIndex + 1
        }
    }
    return node
}

public fun MethodNode.addParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addParameterAnnotation(parameterIndex, type.toTypeDescriptor(), visible, block)

public fun MethodNode.removeParameterAnnotation(
    parameterIndex: Int,
    type: TypeDescriptor,
): Boolean {
    checkMethodParameterIndex(parameterIndex)
    return removeAnnotationByDesc(
        visibleParameterAnnotations?.getOrNull(parameterIndex),
        invisibleParameterAnnotations?.getOrNull(parameterIndex),
        type.value,
    )
}

public fun MethodNode.removeParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
): Boolean = removeParameterAnnotation(parameterIndex, type.toTypeDescriptor())

public inline fun <reified A : Annotation> MethodNode.findParameterAnnotation(parameterIndex: Int): AnnotationNode? =
    findParameterAnnotation(parameterIndex, TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> MethodNode.hasParameterAnnotation(parameterIndex: Int): Boolean =
    hasParameterAnnotation(parameterIndex, TypeDescriptor.of<A>())

public inline fun <reified A : Annotation> MethodNode.addParameterAnnotation(
    parameterIndex: Int,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addParameterAnnotation(parameterIndex, TypeDescriptor.of<A>(), visible, block)

public inline fun <reified A : Annotation> MethodNode.removeParameterAnnotation(parameterIndex: Int): Boolean =
    removeParameterAnnotation(parameterIndex, TypeDescriptor.of<A>())

/**
 * Constructs a standalone [AnnotationNode] populated via [AnnotationBuilder].
 */
@OptIn(ExperimentalContracts::class)
public fun buildAnnotationNode(
    type: TypeDescriptor,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    return AnnotationNode(type.value).apply { buildAnnotation(block) }
}

/**
 * Constructs a standalone [AnnotationNode] populated via [AnnotationBuilder].
 */
public fun buildAnnotationNode(
    type: InternalName,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = buildAnnotationNode(type.toTypeDescriptor(), block)

/**
 * Constructs a standalone [AnnotationNode] for reified annotation class [A].
 */
public inline fun <reified A : Annotation> buildAnnotationNode(
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = buildAnnotationNode(TypeDescriptor.of<A>(), block)

/**
 * Builds and attaches an [AnnotationNode] to this [ClassNode].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.addAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    if (visible) {
        visibleAnnotations = appendAnnotationNode(visibleAnnotations, node)
    } else {
        invisibleAnnotations = appendAnnotationNode(invisibleAnnotations, node)
    }
    return node
}

/**
 * Builds and attaches an [AnnotationNode] to this [ClassNode].
 */
public fun ClassNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [ClassNode].
 */
public inline fun <reified A : Annotation> ClassNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] to this [FieldNode].
 */
@OptIn(ExperimentalContracts::class)
public fun FieldNode.addAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    if (visible) {
        visibleAnnotations = appendAnnotationNode(visibleAnnotations, node)
    } else {
        invisibleAnnotations = appendAnnotationNode(invisibleAnnotations, node)
    }
    return node
}

/**
 * Builds and attaches an [AnnotationNode] to this [FieldNode].
 */
public fun FieldNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [FieldNode].
 */
public inline fun <reified A : Annotation> FieldNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] to this [MethodNode].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.addAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    if (visible) {
        visibleAnnotations = appendAnnotationNode(visibleAnnotations, node)
    } else {
        invisibleAnnotations = appendAnnotationNode(invisibleAnnotations, node)
    }
    return node
}

/**
 * Builds and attaches an [AnnotationNode] to this [MethodNode].
 */
public fun MethodNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [MethodNode].
 */
public inline fun <reified A : Annotation> MethodNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] to this [RecordComponentNode].
 */
@OptIn(ExperimentalContracts::class)
public fun RecordComponentNode.addAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    if (visible) {
        visibleAnnotations = appendAnnotationNode(visibleAnnotations, node)
    } else {
        invisibleAnnotations = appendAnnotationNode(invisibleAnnotations, node)
    }
    return node
}

/**
 * Builds and attaches an [AnnotationNode] to this [RecordComponentNode].
 */
public fun RecordComponentNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [RecordComponentNode].
 */
public inline fun <reified A : Annotation> RecordComponentNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(TypeDescriptor.of<A>(), visible, block)

private fun appendAnnotationNode(
    existing: MutableList<AnnotationNode>?,
    node: AnnotationNode,
): MutableList<AnnotationNode> = (existing ?: ArrayList()).apply { add(node) }

private fun removeAnnotationByDesc(
    visible: MutableList<AnnotationNode>?,
    invisible: MutableList<AnnotationNode>?,
    desc: String,
): Boolean {
    val removedVisible = visible?.removeAll { it.desc == desc } ?: false
    val removedInvisible = invisible?.removeAll { it.desc == desc } ?: false
    return removedVisible || removedInvisible
}

private fun ensureParamAnnotationSlots(
    existing: Array<MutableList<AnnotationNode>?>?,
    paramCount: Int,
): Array<MutableList<AnnotationNode>?> =
    when {
        existing == null -> arrayOfNulls(paramCount)
        existing.size < paramCount -> existing.copyOf(paramCount)
        else -> existing
    }

private fun MethodNode.checkMethodParameterIndex(parameterIndex: Int): Int {
    val count = methodDescriptor.parameterCount
    require(parameterIndex in 0 until count) {
        "Parameter index $parameterIndex out of bounds for '$name$desc' ($count parameters)."
    }
    return count
}

public val AnnotationNode.typeDescriptor: TypeDescriptor
    get() = TypeDescriptor(desc)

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

public fun AnnotationNode.setValue(
    name: String,
    value: Boolean,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Byte,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Char,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Short,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Int,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Long,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Float,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: Double,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    value: String,
): Unit = setRawValue(name, value)

public fun AnnotationNode.setValue(
    name: String,
    values: BooleanArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: ByteArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: CharArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: ShortArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: IntArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: LongArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: FloatArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    values: DoubleArray,
): Unit = setRawValue(name, values.toList())

public fun AnnotationNode.setValue(
    name: String,
    type: TypeDescriptor,
): Unit = setRawValue(name, type.toAsmType())

public fun AnnotationNode.setValue(
    name: String,
    type: InternalName,
): Unit = setRawValue(name, type.toAsmType())

public fun AnnotationNode.setValue(
    name: String,
    constant: EnumConstant,
): Unit = setRawValue(name, arrayOf(constant.type.value, constant.name))

public fun AnnotationNode.setValue(
    name: String,
    annotation: AnnotationNode,
): Unit = setRawValue(name, annotation)

public fun AnnotationNode.setValue(
    name: String,
    constant: Enum<*>,
): Unit = setValue(name, EnumConstant.of(constant))

public operator fun AnnotationNode.set(
    name: String,
    value: Boolean,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Byte,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Char,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Short,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Int,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Long,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Float,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: Double,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    value: String,
): Unit = setValue(name, value)

public operator fun AnnotationNode.set(
    name: String,
    values: BooleanArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: ByteArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: CharArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: ShortArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: IntArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: LongArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: FloatArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    values: DoubleArray,
): Unit = setValue(name, values)

public operator fun AnnotationNode.set(
    name: String,
    type: TypeDescriptor,
): Unit = setValue(name, type)

public operator fun AnnotationNode.set(
    name: String,
    type: InternalName,
): Unit = setValue(name, type)

public operator fun AnnotationNode.set(
    name: String,
    constant: EnumConstant,
): Unit = setValue(name, constant)

public operator fun AnnotationNode.set(
    name: String,
    constant: Enum<*>,
): Unit = setValue(name, constant)

public operator fun AnnotationNode.set(
    name: String,
    annotation: AnnotationNode,
): Unit = setValue(name, annotation)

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

public fun AnnotationNode.getBoolean(name: String = "value"): Boolean? = rawValue(name) as? Boolean

public fun AnnotationNode.getByte(name: String = "value"): Byte? = rawValue(name) as? Byte

public fun AnnotationNode.getChar(name: String = "value"): Char? = rawValue(name) as? Char

public fun AnnotationNode.getShort(name: String = "value"): Short? = rawValue(name) as? Short

public fun AnnotationNode.getInt(name: String = "value"): Int? = rawValue(name) as? Int

public fun AnnotationNode.getLong(name: String = "value"): Long? = rawValue(name) as? Long

public fun AnnotationNode.getFloat(name: String = "value"): Float? = rawValue(name) as? Float

public fun AnnotationNode.getDouble(name: String = "value"): Double? = rawValue(name) as? Double

public fun AnnotationNode.getString(name: String = "value"): String? = rawValue(name) as? String

public fun AnnotationNode.getType(name: String = "value"): TypeDescriptor? =
    (rawValue(name) as? Type)?.takeIf { it.sort != Type.METHOD }?.let(TypeDescriptor::of)

public fun AnnotationNode.getEnum(name: String = "value"): EnumConstant? = toEnumConstantOrNull(rawValue(name))

public fun AnnotationNode.getAnnotation(name: String = "value"): AnnotationNode? = rawValue(name) as? AnnotationNode

public fun AnnotationNode.getBooleanList(name: String = "value"): List<Boolean>? =
    when (val raw = rawValue(name)) {
        is BooleanArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Boolean }
        else -> null
    }

public fun AnnotationNode.getByteList(name: String = "value"): List<Byte>? =
    when (val raw = rawValue(name)) {
        is ByteArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Byte }
        else -> null
    }

public fun AnnotationNode.getCharList(name: String = "value"): List<Char>? =
    when (val raw = rawValue(name)) {
        is CharArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Char }
        else -> null
    }

public fun AnnotationNode.getShortList(name: String = "value"): List<Short>? =
    when (val raw = rawValue(name)) {
        is ShortArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Short }
        else -> null
    }

public fun AnnotationNode.getIntList(name: String = "value"): List<Int>? =
    when (val raw = rawValue(name)) {
        is IntArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Int }
        else -> null
    }

public fun AnnotationNode.getLongList(name: String = "value"): List<Long>? =
    when (val raw = rawValue(name)) {
        is LongArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Long }
        else -> null
    }

public fun AnnotationNode.getFloatList(name: String = "value"): List<Float>? =
    when (val raw = rawValue(name)) {
        is FloatArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Float }
        else -> null
    }

public fun AnnotationNode.getDoubleList(name: String = "value"): List<Double>? =
    when (val raw = rawValue(name)) {
        is DoubleArray -> raw.toList()
        is List<*> -> raw.mapAllOrNull { it as? Double }
        else -> null
    }

public fun AnnotationNode.getBooleanArray(name: String = "value"): BooleanArray? =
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

public fun AnnotationNode.getByteArray(name: String = "value"): ByteArray? =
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

public fun AnnotationNode.getCharArray(name: String = "value"): CharArray? =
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

public fun AnnotationNode.getShortArray(name: String = "value"): ShortArray? =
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

public fun AnnotationNode.getIntArray(name: String = "value"): IntArray? =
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

public fun AnnotationNode.getLongArray(name: String = "value"): LongArray? =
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

public fun AnnotationNode.getFloatArray(name: String = "value"): FloatArray? =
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

public fun AnnotationNode.getDoubleArray(name: String = "value"): DoubleArray? =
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

public fun AnnotationNode.getStringList(name: String = "value"): List<String>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull { it as? String }

public fun AnnotationNode.getTypeList(name: String = "value"): List<TypeDescriptor>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull { item ->
        (item as? Type)?.takeIf { it.sort != Type.METHOD }?.let(TypeDescriptor::of)
    }

public fun AnnotationNode.getEnumList(name: String = "value"): List<EnumConstant>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull(::toEnumConstantOrNull)

public fun AnnotationNode.getAnnotationList(name: String = "value"): List<AnnotationNode>? =
    (rawValue(name) as? List<*>)?.mapAllOrNull { it as? AnnotationNode }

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
@JvmName("getTyped")
public inline fun <reified T : Any> AnnotationNode.get(name: String = "value"): T? = getTyped(name, T::class.java)

/**
 * Reads list-valued annotation attribute [name] with element type [T], or `null` if missing or
 * incompatible.
 */
public inline fun <reified T : Any> AnnotationNode.getList(name: String = "value"): List<T>? =
    getTypedList(name, T::class.java)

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
