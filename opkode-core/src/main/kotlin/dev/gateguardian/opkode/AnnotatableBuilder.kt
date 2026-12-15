package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName

/**
 * Common DSL capability for builders that accept JVM declaration annotations (`RuntimeVisibleAnnotations`
 * / `RuntimeInvisibleAnnotations`).
 */
@BytecodeDsl
public interface AnnotatableBuilder {
    public fun annotation(
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    )
}

/**
 * Emits a declaration annotation of reified annotation class [A].
 */
public inline fun <reified A : Annotation> AnnotatableBuilder.annotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = annotation(InternalName.of<A>(), visible, block)
