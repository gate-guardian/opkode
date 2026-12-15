@file:JvmName("AnnotationEmitters")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.InternalName
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.RecordComponentVisitor
import org.objectweb.asm.TypePath
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

internal fun InternalName.requireAnnotationDescriptor(): String {
    require(!isArray) { "Annotation requires class or interface internal name, got '$value'." }
    return toTypeDescriptor().value
}

/**
 * Populates an annotation using [AnnotationBuilder] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun AnnotationVisitor.buildAnnotation(block: AnnotationBuilder.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    AnnotationBuilder(this).block()
    visitEnd()
}

/**
 * Populates an annotation array using [AnnotationArrayBuilder] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun AnnotationVisitor.buildAnnotationArray(block: AnnotationArrayBuilder.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    AnnotationArrayBuilder(this).block()
    visitEnd()
}

@OptIn(ExperimentalContracts::class)
internal fun ClassVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitAnnotation(type.requireAnnotationDescriptor(), visible)?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun ClassVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitTypeAnnotation(target.typeReference.value, path, type.requireAnnotationDescriptor(), visible)
        ?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun FieldVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitAnnotation(type.requireAnnotationDescriptor(), visible)?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun FieldVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitTypeAnnotation(target.typeReference.value, path, type.requireAnnotationDescriptor(), visible)
        ?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun MethodVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitAnnotation(type.requireAnnotationDescriptor(), visible)?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitParameterAnnotation(parameterIndex, type.requireAnnotationDescriptor(), visible)?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun MethodVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitTypeAnnotation(target.typeReference.value, path, type.requireAnnotationDescriptor(), visible)
        ?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun RecordComponentVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitAnnotation(type.requireAnnotationDescriptor(), visible)?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun RecordComponentVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitTypeAnnotation(target.typeReference.value, path, type.requireAnnotationDescriptor(), visible)
        ?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun MethodVisitor.emitInsnAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitInsnAnnotation(target.typeReference.value, path, type.requireAnnotationDescriptor(), visible)
        ?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun MethodVisitor.emitTryCatchAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    visitTryCatchAnnotation(target.typeReference.value, path, type.requireAnnotationDescriptor(), visible)
        ?.buildAnnotation(block)
}

@OptIn(ExperimentalContracts::class)
internal fun MethodVisitor.emitLocalVariableAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    start: Array<out Label>,
    end: Array<out Label>,
    index: IntArray,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(start.size == end.size && start.size == index.size) {
        "Local variable annotation requires equal-length start/end/index ranges, " +
            "got ${start.size}/${end.size}/${index.size}."
    }
    visitLocalVariableAnnotation(
        target.typeReference.value,
        path,
        start,
        end,
        index,
        type.requireAnnotationDescriptor(),
        visible,
    )?.buildAnnotation(block)
}
