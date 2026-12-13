package dev.gateguardian.opkode

/**
 * [DslMarker] applied to Opkode's DSL receiver classes (builders, emitters, and nested
 * scopes), preventing implicit access to outer receivers inside nested DSL lambdas.
 */
@DslMarker
@Target(kotlin.annotation.AnnotationTarget.CLASS, kotlin.annotation.AnnotationTarget.TYPE)
public annotation class BytecodeDsl
