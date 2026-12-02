package dev.gateguardian.opkode.core.emit

/**
 * DSL scope marker for Opkode bytecode builders and emitters.
 */
@DslMarker
@Target(AnnotationTarget.CLASS, AnnotationTarget.TYPE)
public annotation class BytecodeDsl
