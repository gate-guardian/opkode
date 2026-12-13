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
    public fun value(
        name: String,
        value: Boolean,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Byte,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Char,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Short,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Int,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Long,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Float,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: Double,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        value: String,
    ): Unit = av.visit(name, value)

    public fun value(
        name: String,
        values: BooleanArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: ByteArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: CharArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: ShortArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: IntArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: LongArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: FloatArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        values: DoubleArray,
    ): Unit = av.visit(name, values)

    public fun value(
        name: String,
        type: TypeDescriptor,
    ): Unit = typeValue(name, type)

    public fun value(
        name: String,
        type: InternalName,
    ): Unit = typeValue(name, type)

    public fun value(
        name: String,
        constant: EnumConstant,
    ): Unit = enumValue(name, constant)

    public fun value(
        name: String,
        constant: Enum<*>,
    ): Unit = enumValue(name, EnumConstant.of(constant))

    public fun value(
        name: String,
        values: Array<String>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public fun value(
        name: String,
        values: Array<TypeDescriptor>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public fun value(
        name: String,
        values: Array<EnumConstant>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public fun value(
        name: String,
        values: Array<out Enum<*>>,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public operator fun set(
        name: String,
        value: Boolean,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Byte,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Char,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Short,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Int,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Long,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Float,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: Double,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        value: String,
    ): Unit = value(name, value)

    public operator fun set(
        name: String,
        values: BooleanArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: ByteArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: CharArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: ShortArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: IntArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: LongArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: FloatArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: DoubleArray,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        type: TypeDescriptor,
    ): Unit = value(name, type)

    public operator fun set(
        name: String,
        type: InternalName,
    ): Unit = value(name, type)

    public operator fun set(
        name: String,
        constant: EnumConstant,
    ): Unit = value(name, constant)

    public operator fun set(
        name: String,
        constant: Enum<*>,
    ): Unit = value(name, constant)

    public operator fun set(
        name: String,
        values: Array<String>,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: Array<TypeDescriptor>,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: Array<EnumConstant>,
    ): Unit = value(name, values)

    public operator fun set(
        name: String,
        values: Array<out Enum<*>>,
    ): Unit = value(name, values)

    public fun typeValue(
        name: String,
        type: TypeDescriptor,
    ): Unit = av.visit(name, type.toAsmType())

    public fun typeValue(
        name: String,
        type: InternalName,
    ): Unit = av.visit(name, type.toAsmType())

    public inline fun <reified T> typeValue(name: String): Unit = typeValue(name, TypeDescriptor.of<T>())

    public fun enumValue(
        name: String,
        enumType: TypeDescriptor,
        constantName: String,
    ) {
        require(enumType.isObject) { "Enum annotation value requires object type, got '${enumType.value}'." }
        av.visitEnum(name, enumType.value, constantName)
    }

    public fun enumValue(
        name: String,
        enumType: InternalName,
        constantName: String,
    ): Unit = enumValue(name, enumType.toTypeDescriptor(), constantName)

    public fun enumValue(
        name: String,
        constant: EnumConstant,
    ): Unit = av.visitEnum(name, constant.type.value, constant.name)

    public inline fun <reified E : Enum<E>> enumValue(
        name: String,
        constant: E,
    ): Unit = enumValue(name, TypeDescriptor.of(E::class.java), constant.name)

    @OptIn(ExperimentalContracts::class)
    public fun annotation(
        name: String,
        type: TypeDescriptor,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(type.isObject) { "Nested annotation requires object type, got '${type.value}'." }
        av.visitAnnotation(name, type.value)?.buildAnnotation(block)
    }

    public fun annotation(
        name: String,
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = annotation(name, type.toTypeDescriptor(), block)

    public inline fun <reified A : Annotation> annotation(
        name: String,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = annotation(name, TypeDescriptor.of<A>(), block)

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

    public fun array(
        name: String,
        vararg values: String,
    ): Unit =
        array(name) {
            for (element in values) {
                add(element)
            }
        }

    public fun array(
        name: String,
        values: IntArray,
    ): Unit = array(name) { addAll(values) }

    public fun array(
        name: String,
        values: LongArray,
    ): Unit = array(name) { addAll(values) }

    public fun array(
        name: String,
        values: FloatArray,
    ): Unit = array(name) { addAll(values) }

    public fun array(
        name: String,
        values: DoubleArray,
    ): Unit = array(name) { addAll(values) }

    public fun array(
        name: String,
        values: BooleanArray,
    ): Unit = array(name) { addAll(values) }

    /** Array member of class-literal elements (`Class<?>[] classes`). */
    public fun array(
        name: String,
        values: Array<TypeDescriptor>,
    ): Unit = array(name) { addAll(values) }

    /** Array member of enum-constant elements (`RetentionPolicy[] policies`). */
    public fun array(
        name: String,
        values: Array<EnumConstant>,
    ): Unit = array(name) { addAll(values) }

    /** Array member of enum-constant elements, resolving each enum type from the constant. */
    public fun array(
        name: String,
        values: Array<out Enum<*>>,
    ): Unit = array(name) { addAll(values) }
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

    public fun add(type: TypeDescriptor): Unit = addType(type)

    public fun add(type: InternalName): Unit = addType(type)

    public fun add(constant: EnumConstant): Unit = addEnum(constant)

    public fun add(constant: Enum<*>): Unit = addEnum(EnumConstant.of(constant))

    public fun addAll(values: Iterable<String>) {
        for (element in values) {
            add(element)
        }
    }

    public fun addAll(vararg values: String) {
        for (element in values) {
            add(element)
        }
    }

    public fun addAll(values: IntArray) {
        for (element in values) {
            add(element)
        }
    }

    public fun addAll(values: LongArray) {
        for (element in values) {
            add(element)
        }
    }

    public fun addAll(values: FloatArray) {
        for (element in values) {
            add(element)
        }
    }

    public fun addAll(values: DoubleArray) {
        for (element in values) {
            add(element)
        }
    }

    public fun addAll(values: BooleanArray) {
        for (element in values) {
            add(element)
        }
    }

    /** Appends each class-literal element (`{String.class, int.class}`). */
    public fun addAll(values: Array<TypeDescriptor>) {
        for (element in values) {
            addType(element)
        }
    }

    /** Appends each enum-constant element (`{RUNTIME, CLASS}`). */
    public fun addAll(values: Array<EnumConstant>) {
        for (element in values) {
            addEnum(element)
        }
    }

    /** Appends each enum-constant element, resolving each enum type from the constant. */
    public fun addAll(values: Array<out Enum<*>>) {
        for (element in values) {
            add(element)
        }
    }

    public fun addType(type: TypeDescriptor): Unit = av.visit(null, type.toAsmType())

    public fun addType(type: InternalName): Unit = av.visit(null, type.toAsmType())

    public inline fun <reified T> addType(): Unit = addType(TypeDescriptor.of<T>())

    public fun addEnum(
        enumType: TypeDescriptor,
        constantName: String,
    ) {
        require(enumType.isObject) { "Enum annotation element requires object type, got '${enumType.value}'." }
        av.visitEnum(null, enumType.value, constantName)
    }

    public fun addEnum(
        enumType: InternalName,
        constantName: String,
    ): Unit = addEnum(enumType.toTypeDescriptor(), constantName)

    public fun addEnum(constant: EnumConstant): Unit = av.visitEnum(null, constant.type.value, constant.name)

    public inline fun <reified E : Enum<E>> addEnum(constant: E): Unit =
        addEnum(TypeDescriptor.of(E::class.java), constant.name)

    @OptIn(ExperimentalContracts::class)
    public fun addAnnotation(
        type: TypeDescriptor,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(type.isObject) { "Annotation array element requires object type, got '${type.value}'." }
        av.visitAnnotation(null, type.value)?.buildAnnotation(block)
    }

    public fun addAnnotation(
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = addAnnotation(type.toTypeDescriptor(), block)

    public inline fun <reified A : Annotation> addAnnotation(noinline block: AnnotationBuilder.() -> Unit = {}): Unit =
        addAnnotation(TypeDescriptor.of<A>(), block)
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

    public fun value(type: TypeDescriptor): Unit = typeValue(type)

    public fun value(type: InternalName): Unit = typeValue(type)

    public fun value(constant: EnumConstant): Unit = enumValue(constant)

    public fun value(constant: Enum<*>): Unit = enumValue(EnumConstant.of(constant))

    public fun typeValue(type: TypeDescriptor) {
        markEmitted()
        av.visit(null, type.toAsmType())
    }

    public fun typeValue(type: InternalName): Unit = typeValue(type.toTypeDescriptor())

    public inline fun <reified T> typeValue(): Unit = typeValue(TypeDescriptor.of<T>())

    public fun enumValue(
        enumType: TypeDescriptor,
        constantName: String,
    ) {
        require(enumType.isObject) { "Enum annotation default requires object type, got '${enumType.value}'." }
        markEmitted()
        av.visitEnum(null, enumType.value, constantName)
    }

    public fun enumValue(
        enumType: InternalName,
        constantName: String,
    ): Unit = enumValue(enumType.toTypeDescriptor(), constantName)

    public fun enumValue(constant: EnumConstant) {
        markEmitted()
        av.visitEnum(null, constant.type.value, constant.name)
    }

    public inline fun <reified E : Enum<E>> enumValue(constant: E): Unit =
        enumValue(TypeDescriptor.of(E::class.java), constant.name)

    @OptIn(ExperimentalContracts::class)
    public fun annotation(
        type: TypeDescriptor,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(type.isObject) { "Nested annotation default requires object type, got '${type.value}'." }
        markEmitted()
        av.visitAnnotation(null, type.value)?.buildAnnotation(block)
    }

    public fun annotation(
        type: InternalName,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = annotation(type.toTypeDescriptor(), block)

    public inline fun <reified A : Annotation> annotation(noinline block: AnnotationBuilder.() -> Unit = {}): Unit =
        annotation(TypeDescriptor.of<A>(), block)

    @OptIn(ExperimentalContracts::class)
    public fun array(block: AnnotationArrayBuilder.() -> Unit) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        markEmitted()
        val child = av.visitArray(null) ?: return
        AnnotationArrayBuilder(child).block()
        child.visitEnd()
    }
}
