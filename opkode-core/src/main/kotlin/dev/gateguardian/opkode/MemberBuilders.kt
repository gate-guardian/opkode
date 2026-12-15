@file:Suppress("TooManyFunctions", "MatchingDeclarationName")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ParameterAccess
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
) : AnnotatableBuilder {
    override fun annotation(
        type: InternalName,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = fv.emitAnnotation(type, visible, block)

    /**
     * Emits a field-level type annotation (`visitTypeAnnotation`).
     */
    public fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = fv.emitTypeAnnotation(target, path, type, visible, block)

    /**
     * Emits a reified field-level type annotation of annotation class [A].
     */
    public inline fun <reified A : Annotation> typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(target, path, InternalName.of<A>(), visible, block)

    /**
     * Emits a custom field-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
     */
    public fun attribute(
        name: String,
        data: ByteArray,
    ): Unit = fv.visitAttribute(rawAttribute(name, data))
}

/**
 * DSL scope for declaring annotations and type annotations on a Java 16+ record component inside
 * `ClassBuilder.recordComponent`.
 */
@BytecodeDsl
public class RecordComponentBuilder internal constructor(
    public val rcv: RecordComponentVisitor,
) : AnnotatableBuilder {
    override fun annotation(
        type: InternalName,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = rcv.emitAnnotation(type, visible, block)

    /**
     * Emits a record-component type annotation (`visitTypeAnnotation`).
     */
    public fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = rcv.emitTypeAnnotation(target, path, type, visible, block)

    /**
     * Emits a reified record-component type annotation of annotation class [A].
     */
    public inline fun <reified A : Annotation> typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(target, path, InternalName.of<A>(), visible, block)

    /**
     * Emits a custom record-component `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
     */
    public fun attribute(
        name: String,
        data: ByteArray,
    ): Unit = rcv.visitAttribute(rawAttribute(name, data))
}

/**
 * DSL scope for declaring annotations, type annotations, parameter metadata, and `@interface`
 * `AnnotationDefault` values on bodyless (`abstract` / `native`) methods.
 */
@BytecodeDsl
public class MethodHeaderBuilder internal constructor(
    public val mv: MethodVisitor,
    public val descriptor: MethodDescriptor,
) : AnnotatableBuilder {
    override fun annotation(
        type: InternalName,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = mv.emitAnnotation(type, visible, block)

    /**
     * Emits an annotation onto parameter [parameterIndex].
     */
    public fun parameterAnnotation(
        parameterIndex: Int,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        checkParameterIndex(parameterIndex)
        mv.emitParameterAnnotation(parameterIndex, type, visible, block)
    }

    /**
     * Emits a reified annotation of annotation class [A] onto parameter [parameterIndex].
     */
    public inline fun <reified A : Annotation> parameterAnnotation(
        parameterIndex: Int,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = parameterAnnotation(parameterIndex, InternalName.of<A>(), visible, block)

    /**
     * Emits a method-level type annotation (`visitTypeAnnotation`).
     */
    public fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitTypeAnnotation(target, path, type, visible, block)

    /**
     * Emits a reified method-level type annotation of annotation class [A].
     */
    public inline fun <reified A : Annotation> typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(target, path, InternalName.of<A>(), visible, block)

    /**
     * Records a `MethodParameters` entry (`visitParameter`).
     */
    public fun parameterInfo(
        name: String?,
        access: ParameterAccess = ParameterAccess.None,
    ): Unit = mv.visitParameter(name, access.raw)

    /**
     * Emits a custom method-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
     */
    public fun attribute(
        name: String,
        data: ByteArray,
    ): Unit = mv.visitAttribute(rawAttribute(name, data))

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
