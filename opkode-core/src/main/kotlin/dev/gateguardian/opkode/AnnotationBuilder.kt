@file:JvmName("AnnotationBuilders")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.AnnotationVisitor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * DSL scope for the named `element_value` pairs of an `annotation` structure (JVMS §4.7.16.1),
 * wrapping an ASM [AnnotationVisitor].
 */
@BytecodeDsl
public class AnnotationBuilder internal constructor(
    public val av: AnnotationVisitor,
) {
    public operator fun set(
        name: String,
        value: Boolean,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Byte,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Char,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Short,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Int,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Long,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Float,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: Double,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        value: String,
    ): Unit = av.visit(name, value)

    public operator fun set(
        name: String,
        values: BooleanArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: ByteArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: CharArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: ShortArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: IntArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: LongArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: FloatArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        values: DoubleArray,
    ): Unit = av.visit(name, values)

    public operator fun set(
        name: String,
        type: TypeDescriptor,
    ): Unit = av.visit(name, type.toAsmType())

    public operator fun set(
        name: String,
        type: InternalName,
    ): Unit = av.visit(name, type.toAsmType())

    public operator fun set(
        name: String,
        constant: EnumConstant,
    ): Unit = av.visitEnum(name, constant.type.value, constant.name)

    public operator fun set(
        name: String,
        constant: Enum<*>,
    ): Unit = set(name, EnumConstant.of(constant))

    public operator fun set(
        name: String,
        values: Array<String>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public operator fun set(
        name: String,
        values: Array<TypeDescriptor>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public operator fun set(
        name: String,
        values: Array<InternalName>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public operator fun set(
        name: String,
        values: Array<EnumConstant>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public operator fun set(
        name: String,
        values: Array<out Enum<*>>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    @OptIn(ExperimentalContracts::class)
    public fun annotation(
        name: String,
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        av.visitAnnotation(name, type.requireAnnotationDescriptor())?.buildAnnotation(block)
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
 * DSL scope for the unnamed `element_value`s inside an annotation `array_value` (JVMS §4.7.16.1).
 */
@BytecodeDsl
public class AnnotationArrayBuilder internal constructor(
    public val av: AnnotationVisitor,
) {
    public fun add(value: Boolean): Unit = av.visit(null, value)

    public fun add(value: Byte): Unit = av.visit(null, value)

    public fun add(value: Char): Unit = av.visit(null, value)

    public fun add(value: Short): Unit = av.visit(null, value)

    public fun add(value: Int): Unit = av.visit(null, value)

    public fun add(value: Long): Unit = av.visit(null, value)

    public fun add(value: Float): Unit = av.visit(null, value)

    public fun add(value: Double): Unit = av.visit(null, value)

    public fun add(value: String): Unit = av.visit(null, value)

    public fun add(type: TypeDescriptor): Unit = av.visit(null, type.toAsmType())

    public fun add(type: InternalName): Unit = av.visit(null, type.toAsmType())

    public fun add(constant: EnumConstant): Unit = av.visitEnum(null, constant.type.value, constant.name)

    public fun add(constant: Enum<*>): Unit = add(EnumConstant.of(constant))

    @OptIn(ExperimentalContracts::class)
    public fun addAnnotation(
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        av.visitAnnotation(null, type.requireAnnotationDescriptor())?.buildAnnotation(block)
    }

    public inline fun <reified A : Annotation> addAnnotation(noinline block: AnnotationBuilder.() -> Unit = {}): Unit =
        addAnnotation(InternalName.of<A>(), block)
}

/**
 * DSL scope for the single `element_value` of an `AnnotationDefault` attribute (JVMS §4.7.22).
 * Exactly one value must be emitted.
 */
@BytecodeDsl
public class AnnotationDefaultBuilder internal constructor(
    public val av: AnnotationVisitor,
) {
    private var emitted: Boolean = false

    private fun markEmitted() {
        check(!emitted) { "AnnotationDefault can emit at most one value." }
        emitted = true
    }

    internal fun ensureEmitted() {
        check(emitted) { "AnnotationDefault block must emit a value." }
    }

    public fun value(value: Boolean) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Byte) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Char) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Short) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Int) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Long) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Float) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: Double) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(value: String) {
        markEmitted()
        av.visit(null, value)
    }

    public fun value(values: BooleanArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: ByteArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: CharArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: ShortArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: IntArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: LongArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: FloatArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: DoubleArray) {
        markEmitted()
        av.visit(null, values)
    }

    public fun value(values: Array<String>): Unit =
        array {
            for (element in values) {
                add(element)
            }
        }

    public fun value(values: Array<TypeDescriptor>): Unit =
        array {
            for (element in values) {
                add(element)
            }
        }

    public fun value(values: Array<InternalName>): Unit =
        array {
            for (element in values) {
                add(element)
            }
        }

    public fun value(values: Array<EnumConstant>): Unit =
        array {
            for (element in values) {
                add(element)
            }
        }

    public fun value(values: Array<out Enum<*>>): Unit =
        array {
            for (element in values) {
                add(element)
            }
        }

    public fun value(type: TypeDescriptor) {
        markEmitted()
        av.visit(null, type.toAsmType())
    }

    public fun value(type: InternalName) {
        markEmitted()
        av.visit(null, type.toAsmType())
    }

    public fun value(constant: EnumConstant) {
        markEmitted()
        av.visitEnum(null, constant.type.value, constant.name)
    }

    public fun value(constant: Enum<*>): Unit = value(EnumConstant.of(constant))

    @OptIn(ExperimentalContracts::class)
    public fun annotation(
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        val desc = type.requireAnnotationDescriptor()
        markEmitted()
        av.visitAnnotation(null, desc)?.buildAnnotation(block)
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
