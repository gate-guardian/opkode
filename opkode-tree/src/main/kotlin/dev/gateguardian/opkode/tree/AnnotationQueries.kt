@file:JvmName("AnnotationQueries")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.AnnotationBuilder
import dev.gateguardian.opkode.buildAnnotation
import dev.gateguardian.opkode.model.InternalName
import org.objectweb.asm.tree.AnnotationNode
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.RecordComponentNode
import org.objectweb.asm.tree.TypeAnnotationNode
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.reflect.KMutableProperty0

private fun InternalName.requireAnnotationDescriptor(): String {
    require(!isArray) { "Annotation requires class or interface internal name, got '$value'." }
    return toTypeDescriptor().value
}

private fun annotationSequence(
    visible: List<AnnotationNode>?,
    invisible: List<AnnotationNode>?,
): Sequence<AnnotationNode> = visible.orEmpty().asSequence() + invisible.orEmpty().asSequence()

private fun typeAnnotationSequence(
    visible: List<TypeAnnotationNode>?,
    invisible: List<TypeAnnotationNode>?,
): Sequence<TypeAnnotationNode> = visible.orEmpty().asSequence() + invisible.orEmpty().asSequence()

public fun ClassNode.allAnnotations(): Sequence<AnnotationNode> =
    annotationSequence(visibleAnnotations, invisibleAnnotations)

public fun ClassNode.findAnnotation(type: InternalName): AnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allAnnotations().firstOrNull { it.desc == desc }
}

public fun ClassNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun ClassNode.removeAnnotation(type: InternalName): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.requireAnnotationDescriptor())

public fun ClassNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    typeAnnotationSequence(visibleTypeAnnotations, invisibleTypeAnnotations)

public fun ClassNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allTypeAnnotations().firstOrNull { it.desc == desc }
}

public inline fun <reified A : Annotation> ClassNode.findAnnotation(): AnnotationNode? =
    findAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> ClassNode.hasAnnotation(): Boolean = hasAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> ClassNode.removeAnnotation(): Boolean =
    removeAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> ClassNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(InternalName.of<A>())

public fun FieldNode.allAnnotations(): Sequence<AnnotationNode> =
    annotationSequence(visibleAnnotations, invisibleAnnotations)

public fun FieldNode.findAnnotation(type: InternalName): AnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allAnnotations().firstOrNull { it.desc == desc }
}

public fun FieldNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun FieldNode.removeAnnotation(type: InternalName): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.requireAnnotationDescriptor())

public fun FieldNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    typeAnnotationSequence(visibleTypeAnnotations, invisibleTypeAnnotations)

public fun FieldNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allTypeAnnotations().firstOrNull { it.desc == desc }
}

public inline fun <reified A : Annotation> FieldNode.findAnnotation(): AnnotationNode? =
    findAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> FieldNode.hasAnnotation(): Boolean = hasAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> FieldNode.removeAnnotation(): Boolean =
    removeAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> FieldNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(InternalName.of<A>())

public fun MethodNode.allAnnotations(): Sequence<AnnotationNode> =
    annotationSequence(visibleAnnotations, invisibleAnnotations)

public fun MethodNode.findAnnotation(type: InternalName): AnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allAnnotations().firstOrNull { it.desc == desc }
}

public fun MethodNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun MethodNode.removeAnnotation(type: InternalName): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.requireAnnotationDescriptor())

public fun MethodNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    typeAnnotationSequence(visibleTypeAnnotations, invisibleTypeAnnotations)

public fun MethodNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allTypeAnnotations().firstOrNull { it.desc == desc }
}

public inline fun <reified A : Annotation> MethodNode.findAnnotation(): AnnotationNode? =
    findAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> MethodNode.hasAnnotation(): Boolean = hasAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> MethodNode.removeAnnotation(): Boolean =
    removeAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> MethodNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(InternalName.of<A>())

public fun RecordComponentNode.allAnnotations(): Sequence<AnnotationNode> =
    annotationSequence(visibleAnnotations, invisibleAnnotations)

public fun RecordComponentNode.findAnnotation(type: InternalName): AnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allAnnotations().firstOrNull { it.desc == desc }
}

public fun RecordComponentNode.hasAnnotation(type: InternalName): Boolean = findAnnotation(type) != null

public fun RecordComponentNode.removeAnnotation(type: InternalName): Boolean =
    removeAnnotationByDesc(visibleAnnotations, invisibleAnnotations, type.requireAnnotationDescriptor())

public fun RecordComponentNode.allTypeAnnotations(): Sequence<TypeAnnotationNode> =
    typeAnnotationSequence(visibleTypeAnnotations, invisibleTypeAnnotations)

public fun RecordComponentNode.findTypeAnnotation(type: InternalName): TypeAnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return allTypeAnnotations().firstOrNull { it.desc == desc }
}

public inline fun <reified A : Annotation> RecordComponentNode.findAnnotation(): AnnotationNode? =
    findAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> RecordComponentNode.hasAnnotation(): Boolean =
    hasAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> RecordComponentNode.removeAnnotation(): Boolean =
    removeAnnotation(InternalName.of<A>())

public inline fun <reified A : Annotation> RecordComponentNode.findTypeAnnotation(): TypeAnnotationNode? =
    findTypeAnnotation(InternalName.of<A>())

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
    type: InternalName,
): AnnotationNode? {
    val desc = type.requireAnnotationDescriptor()
    return parameterAnnotations(parameterIndex).firstOrNull { it.desc == desc }
}

public fun MethodNode.hasParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
): Boolean = findParameterAnnotation(parameterIndex, type) != null

/**
 * Builds and attaches a parameter [AnnotationNode] to parameter [parameterIndex] on this [MethodNode].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.addParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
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

public fun MethodNode.removeParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
): Boolean {
    checkMethodParameterIndex(parameterIndex)
    return removeAnnotationByDesc(
        visibleParameterAnnotations?.getOrNull(parameterIndex),
        invisibleParameterAnnotations?.getOrNull(parameterIndex),
        type.requireAnnotationDescriptor(),
    )
}

public inline fun <reified A : Annotation> MethodNode.findParameterAnnotation(parameterIndex: Int): AnnotationNode? =
    findParameterAnnotation(parameterIndex, InternalName.of<A>())

public inline fun <reified A : Annotation> MethodNode.hasParameterAnnotation(parameterIndex: Int): Boolean =
    hasParameterAnnotation(parameterIndex, InternalName.of<A>())

public inline fun <reified A : Annotation> MethodNode.addParameterAnnotation(
    parameterIndex: Int,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addParameterAnnotation(parameterIndex, InternalName.of<A>(), visible, block)

public inline fun <reified A : Annotation> MethodNode.removeParameterAnnotation(parameterIndex: Int): Boolean =
    removeParameterAnnotation(parameterIndex, InternalName.of<A>())

/**
 * Constructs a standalone [AnnotationNode] populated via [AnnotationBuilder].
 */
@OptIn(ExperimentalContracts::class)
public fun buildAnnotationNode(
    type: InternalName,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return AnnotationNode(type.requireAnnotationDescriptor()).apply { buildAnnotation(block) }
}

/**
 * Constructs a standalone [AnnotationNode] for reified annotation class [A].
 */
public inline fun <reified A : Annotation> buildAnnotationNode(
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = buildAnnotationNode(InternalName.of<A>(), block)

/**
 * Builds and attaches an [AnnotationNode] to this [ClassNode].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    appendTo(node, visible, ::visibleAnnotations, ::invisibleAnnotations)
    return node
}

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [ClassNode].
 */
public inline fun <reified A : Annotation> ClassNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(InternalName.of<A>(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] to this [FieldNode].
 */
@OptIn(ExperimentalContracts::class)
public fun FieldNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    appendTo(node, visible, ::visibleAnnotations, ::invisibleAnnotations)
    return node
}

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [FieldNode].
 */
public inline fun <reified A : Annotation> FieldNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(InternalName.of<A>(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] to this [MethodNode].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    appendTo(node, visible, ::visibleAnnotations, ::invisibleAnnotations)
    return node
}

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [MethodNode].
 */
public inline fun <reified A : Annotation> MethodNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(InternalName.of<A>(), visible, block)

/**
 * Builds and attaches an [AnnotationNode] to this [RecordComponentNode].
 */
@OptIn(ExperimentalContracts::class)
public fun RecordComponentNode.addAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = buildAnnotationNode(type, block)
    appendTo(node, visible, ::visibleAnnotations, ::invisibleAnnotations)
    return node
}

/**
 * Builds and attaches an [AnnotationNode] of reified annotation [A] to this [RecordComponentNode].
 */
public inline fun <reified A : Annotation> RecordComponentNode.addAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): AnnotationNode = addAnnotation(InternalName.of<A>(), visible, block)

private fun appendTo(
    node: AnnotationNode,
    visible: Boolean,
    visibleList: KMutableProperty0<MutableList<AnnotationNode>?>,
    invisibleList: KMutableProperty0<MutableList<AnnotationNode>?>,
) {
    val target = if (visible) visibleList else invisibleList
    target.set(appendAnnotationNode(target.get(), node))
}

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
