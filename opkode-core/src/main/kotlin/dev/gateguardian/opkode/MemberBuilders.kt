@file:JvmName("MemberBuilders")
@file:Suppress("TooManyFunctions", "MatchingDeclarationName")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ParameterAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.RecordComponentVisitor
import org.objectweb.asm.TypePath
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * DSL scope for declaring annotations and type annotations on a field inside `ClassBuilder.field`.
 */
@BytecodeDsl
public class FieldBuilder internal constructor(
    public val fv: FieldVisitor,
) : TypeAnnotatableBuilder {
    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = fv.emitAnnotation(type, visible, block)

    override fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath?,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = fv.emitTypeAnnotation(target, path, type, visible, block)
}

/**
 * DSL scope for declaring annotations and type annotations on a Java 16+ record component inside
 * `ClassBuilder.recordComponent`.
 */
@BytecodeDsl
public class RecordComponentBuilder internal constructor(
    public val rcv: RecordComponentVisitor,
) : TypeAnnotatableBuilder {
    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = rcv.emitAnnotation(type, visible, block)

    override fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath?,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = rcv.emitTypeAnnotation(target, path, type, visible, block)
}

/**
 * DSL scope for declaring annotations, type annotations, parameter metadata, and `@interface`
 * `AnnotationDefault` values on bodyless (`abstract` / `native`) methods.
 */
@BytecodeDsl
public class MethodHeaderBuilder internal constructor(
    public val mv: MethodVisitor,
    public val descriptor: MethodDescriptor,
) : ParameterAnnotatableBuilder {
    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = mv.emitAnnotation(type, visible, block)

    override fun parameterAnnotation(
        parameterIndex: Int,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ) {
        checkParameterIndex(parameterIndex)
        mv.emitParameterAnnotation(parameterIndex, type, visible, block)
    }

    override fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath?,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = mv.emitTypeAnnotation(target, path, type, visible, block)

    override fun parameterInfo(
        name: String?,
        access: ParameterAccess,
    ): Unit = mv.visitParameter(name, access.raw)

    /**
     * Emits the `AnnotationDefault` attribute on an `@interface` method using [AnnotationDefaultBuilder].
     */
    @OptIn(ExperimentalContracts::class)
    public fun defaultValue(block: AnnotationDefaultBuilder.() -> Unit) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        val av = mv.visitAnnotationDefault() ?: return
        val builder = AnnotationDefaultBuilder(av)
        builder.block()
        builder.ensureEmitted()
        av.visitEnd()
    }

    private fun checkParameterIndex(parameterIndex: Int) {
        val count = descriptor.parameterCount
        require(parameterIndex in 0 until count) {
            "Parameter index $parameterIndex out of bounds for '${descriptor.value}' ($count parameters)."
        }
    }
}
