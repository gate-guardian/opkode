@file:JvmName("AnnotationQueries")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.AnnotationBuilder
import dev.gateguardian.opkode.buildAnnotation
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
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
