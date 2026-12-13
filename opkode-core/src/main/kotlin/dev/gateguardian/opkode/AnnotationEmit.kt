@file:JvmName("AnnotationEmitters")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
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

/**
 * Emits an annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public fun ClassVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> ClassVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 * Valid targets: [AnnotationTarget.superType], [AnnotationTarget.classTypeParameter],
 * [AnnotationTarget.classTypeParameterBound]. Other targets produce a structurally valid
 * but semantically wrong classfile — visitors are not checked against the target sort.
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(target.typeReference.value, path, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public fun ClassVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> ClassVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun FieldVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public fun FieldVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> FieldVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 * Valid target: [AnnotationTarget.field].
 */
@OptIn(ExperimentalContracts::class)
public fun FieldVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(target.typeReference.value, path, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public fun FieldVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> FieldVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> MethodVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a parameter annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitParameterAnnotation(parameterIndex, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a parameter annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitParameterAnnotation(parameterIndex, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified parameter annotation [A] onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitParameterAnnotation(parameterIndex, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 * Valid targets: [AnnotationTarget.methodReturn], [AnnotationTarget.methodReceiver],
 * [AnnotationTarget.formalParameter], [AnnotationTarget.throws],
 * [AnnotationTarget.methodTypeParameter], [AnnotationTarget.methodTypeParameterBound].
 * For instruction-level, catch-parameter, or local-variable targets use
 * `insnAnnotation`/`tryCatchAnnotation`/`localVariableAnnotation` instead.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(target.typeReference.value, path, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> MethodVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun RecordComponentVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public fun RecordComponentVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> RecordComponentVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun RecordComponentVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(target.typeReference.value, path, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public fun RecordComponentVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> RecordComponentVisitor.emitTypeAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an instruction-level type annotation onto the most recently visited instruction of
 * this [MethodVisitor] (`visitInsnAnnotation`) and closes it with `visitEnd()`.
 *
 * `visitInsnAnnotation` retro-annotates the most recently visited instruction — call this
 * immediately after emitting the target instruction, before any other `visit*` call.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitInsnAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Insn annotation requires object type descriptor, got '${type.value}'." }
    visitInsnAnnotation(target.typeReference.value, path, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an instruction-level type annotation onto the most recently visited instruction of
 * this [MethodVisitor] (`visitInsnAnnotation`) and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitInsnAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitInsnAnnotation(target, path, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified instruction-level type annotation [A] (`visitInsnAnnotation`).
 */
public inline fun <reified A : Annotation> MethodVisitor.emitInsnAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitInsnAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto a catch block's exception parameter of this [MethodVisitor]
 * (`visitTryCatchAnnotation`) and closes it with `visitEnd()`.
 *
 * Pair with [AnnotationTarget.exceptionParameter]; its index is the ordinal of the try-catch
 * block in the order `tryCatch`/`visitTryCatchBlock` calls were made on this method.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitTryCatchAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Try-catch annotation requires object type descriptor, got '${type.value}'." }
    visitTryCatchAnnotation(target.typeReference.value, path, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto a catch block's exception parameter of this [MethodVisitor]
 * (`visitTryCatchAnnotation`) and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitTryCatchAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTryCatchAnnotation(target, path, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified catch-block type annotation [A] (`visitTryCatchAnnotation`).
 */
public inline fun <reified A : Annotation> MethodVisitor.emitTryCatchAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTryCatchAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto local variables occupying [index] slots over the parallel
 * [start]/[end] label ranges of this [MethodVisitor] (`visitLocalVariableAnnotation`) and
 * closes it with `visitEnd()`.
 *
 * Pair with [AnnotationTarget.localVariable] or [AnnotationTarget.resourceVariable];
 * [start]/[end]/[index] are parallel ranges — each local is live from its start label to its
 * end label in its slot.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitLocalVariableAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    start: Array<out Label>,
    end: Array<out Label>,
    index: IntArray,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(start.size == end.size && start.size == index.size) {
        "Local variable annotation requires equal-length start/end/index ranges, " +
            "got ${start.size}/${end.size}/${index.size}."
    }
    require(type.isObject) { "Local variable annotation requires object type descriptor, got '${type.value}'." }
    visitLocalVariableAnnotation(target.typeReference.value, path, start, end, index, type.value, visible)
        ?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto local variables occupying [index] slots over the parallel
 * [start]/[end] label ranges of this [MethodVisitor] (`visitLocalVariableAnnotation`) and
 * closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitLocalVariableAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    start: Array<out Label>,
    end: Array<out Label>,
    index: IntArray,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitLocalVariableAnnotation(target, path, start, end, index, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified local-variable type annotation [A] (`visitLocalVariableAnnotation`).
 */
public inline fun <reified A : Annotation> MethodVisitor.emitLocalVariableAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    start: Array<out Label>,
    end: Array<out Label>,
    index: IntArray,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitLocalVariableAnnotation(target, path, start, end, index, TypeDescriptor.of<A>(), visible, block)
