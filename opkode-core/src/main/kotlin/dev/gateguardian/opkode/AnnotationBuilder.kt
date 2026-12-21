@file:JvmName("AnnotationBuilders")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.AnnotationVisitor

/**
 * Emits one `element_value` (JVMS §4.7.16.1) for the closed value universe: primitives, [String], [TypeDescriptor],
 * [InternalName], [EnumConstant], [Enum], and one-dimensional arrays thereof. Arrays recurse through a `visitArray`
 * child visitor; nested arrays and `null` elements are rejected.
 */
internal fun AnnotationVisitor.visitElementValue(
    name: String?,
    value: Any,
    nested: Boolean = false,
) {
    when (value) {
        is Boolean,
        is Byte,
        is Char,
        is Short,
        is Int,
        is Long,
        is Float,
        is Double,
        is String -> {
            visit(name, value)
        }

        is TypeDescriptor -> {
            visit(name, value.toAsmType())
        }

        is InternalName -> {
            visit(name, value.toAsmType())
        }

        is EnumConstant -> {
            visitEnum(name, value.type.value, value.name)
        }

        is Enum<*> -> {
            val constant = EnumConstant.of(value)
            visitEnum(name, constant.type.value, constant.name)
        }

        is BooleanArray,
        is ByteArray,
        is CharArray,
        is ShortArray,
        is IntArray,
        is LongArray,
        is FloatArray,
        is DoubleArray,
        is Array<*> -> {
            require(!nested) { "Annotation element arrays must be one-dimensional" }
            val child = visitArray(name) ?: return
            for (element in arrayElements(value)) {
                requireNotNull(element) { "Annotation array elements cannot be null" }
                child.visitElementValue(null, element, nested = true)
            }
            child.visitEnd()
        }

        else -> {
            throw IllegalArgumentException(
                "Annotation element value must be a primitive, String, TypeDescriptor, InternalName, " +
                    "EnumConstant, Enum, or a one-dimensional array thereof, got ${value.javaClass.name}"
            )
        }
    }
}

private fun arrayElements(value: Any): List<Any?> =
    when (value) {
        is Array<*> -> value.asList()
        is BooleanArray -> value.asList()
        is ByteArray -> value.asList()
        is CharArray -> value.asList()
        is ShortArray -> value.asList()
        is IntArray -> value.asList()
        is LongArray -> value.asList()
        is FloatArray -> value.asList()
        is DoubleArray -> value.asList()
        else -> error("unreachable")
    }

/**
 * DSL scope for the named `element_value` pairs of an `annotation` structure (JVMS §4.7.16.1), wrapping an ASM
 * [AnnotationVisitor].
 *
 * Values are typed as [Any] because the `element_value` grammar is a closed universe validated at emission: primitives,
 * [String], class literals ([TypeDescriptor]/[InternalName]), enum constants ([EnumConstant]/[Enum]), and
 * one-dimensional arrays thereof. Nested annotations and explicitly structured arrays use [annotation] and [array].
 */
@BytecodeDsl
public class AnnotationBuilder internal constructor(public val av: AnnotationVisitor) {
    public operator fun set(
        name: String,
        value: Any,
    ): Unit = av.visitElementValue(name, value)

    @OptIn(ExperimentalContracts::class)
    public fun annotation(
        name: String,
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        av.visitAnnotation(name, type.requireAnnotationDescriptor())?.emitAnnotation(block)
    }

    public inline fun <reified A : Annotation> annotation(
        name: String,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = annotation(name, InternalName.of<A>(), block)

    @OptIn(ExperimentalContracts::class)
    public fun array(
        name: String,
        block: AnnotationArrayBuilder.() -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        val child = av.visitArray(name) ?: return
        AnnotationArrayBuilder(child).block()
        child.visitEnd()
    }
}

/**
 * DSL scope for the unnamed `element_value`s inside an annotation `array_value` (JVMS §4.7.16.1). Accepts the same
 * closed value universe as [AnnotationBuilder.set].
 */
@BytecodeDsl
public class AnnotationArrayBuilder internal constructor(public val av: AnnotationVisitor) {
    public fun add(value: Any): Unit = av.visitElementValue(null, value)

    @OptIn(ExperimentalContracts::class)
    public fun addAnnotation(
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        av.visitAnnotation(null, type.requireAnnotationDescriptor())?.emitAnnotation(block)
    }

    public inline fun <reified A : Annotation> addAnnotation(noinline block: AnnotationBuilder.() -> Unit = {}): Unit =
        addAnnotation(InternalName.of<A>(), block)
}

/**
 * DSL scope for the single `element_value` of an `AnnotationDefault` attribute (JVMS §4.7.22). Exactly one value must
 * be emitted; accepts the same closed value universe as [AnnotationBuilder.set].
 */
@BytecodeDsl
public class AnnotationDefaultBuilder internal constructor(public val av: AnnotationVisitor) {
    private var emitted: Boolean = false

    private fun markEmitted() {
        check(!emitted) { "AnnotationDefault can emit at most one value" }
        emitted = true
    }

    internal fun ensureEmitted() {
        check(emitted) { "AnnotationDefault block must emit a value" }
    }

    public fun value(value: Any) {
        markEmitted()
        av.visitElementValue(null, value)
    }

    @OptIn(ExperimentalContracts::class)
    public fun annotation(
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        val desc = type.requireAnnotationDescriptor()
        markEmitted()
        av.visitAnnotation(null, desc)?.emitAnnotation(block)
    }

    public inline fun <reified A : Annotation> annotation(noinline block: AnnotationBuilder.() -> Unit = {}): Unit =
        annotation(InternalName.of<A>(), block)

    @OptIn(ExperimentalContracts::class)
    public fun array(block: AnnotationArrayBuilder.() -> Unit) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        markEmitted()
        val child = av.visitArray(null) ?: return
        AnnotationArrayBuilder(child).block()
        child.visitEnd()
    }
}
