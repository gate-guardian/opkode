package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.ParameterAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.TypePath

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
        target: AnnotationTarget,
        path: TypePath? = null,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    )

    public fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(target, path, type.toTypeDescriptor(), visible, block)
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
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = typeAnnotation(target, path, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a parameter annotation of reified annotation class [A] onto parameter [parameterIndex].
 */
public inline fun <reified A : Annotation> ParameterAnnotatableBuilder.parameterAnnotation(
    parameterIndex: Int,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = parameterAnnotation(parameterIndex, TypeDescriptor.of<A>(), visible, block)
