package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.access.ParameterAccess
import dev.gateguardian.opkode.core.annotation.AnnotationBuilder
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference

/**
 * Common DSL capability for builders that accept JVM declaration annotations (`RuntimeVisibleAnnotations`
 * / `RuntimeInvisibleAnnotations`).
 */
@BytecodeDsl
public interface AnnotatableBuilder {
    public fun annotation(
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    )

    public fun annotation(
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = annotation(type.toTypeDescriptor(), visible, block)
}

/**
 * Common DSL capability for builders that accept JVM JSR-308 type annotations in addition to
 * declaration annotations.
 */
@BytecodeDsl
public interface TypeAnnotatableBuilder : AnnotatableBuilder {
    public fun typeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath? = null,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    )

    public fun typeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(typeRef, typePath, type.toTypeDescriptor(), visible, block)
}

/**
 * Common DSL capability for method builders (`MethodBuilder` and `MethodHeaderBuilder`) that accept
 * parameter annotations and parameter metadata in addition to declaration and type annotations.
 */
@BytecodeDsl
public interface ParameterAnnotatableBuilder : TypeAnnotatableBuilder {
    public fun parameterAnnotation(
        parameterIndex: Int,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    )

    public fun parameterAnnotation(
        parameterIndex: Int,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = parameterAnnotation(parameterIndex, type.toTypeDescriptor(), visible, block)

    public fun parameterInfo(
        name: String?,
        access: ParameterAccess = ParameterAccess.None,
    )
}

/**
 * Emits a declaration annotation of reified annotation class [A].
 */
public inline fun <reified A : Annotation> AnnotatableBuilder.annotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = annotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation of reified annotation class [A].
 */
public inline fun <reified A : Annotation> TypeAnnotatableBuilder.typeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = typeAnnotation(typeRef, typePath, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a parameter annotation of reified annotation class [A] onto parameter [parameterIndex].
 */
public inline fun <reified A : Annotation> ParameterAnnotatableBuilder.parameterAnnotation(
    parameterIndex: Int,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = parameterAnnotation(parameterIndex, TypeDescriptor.of<A>(), visible, block)
