@file:JvmName("AnnotationBuilders")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.core.annotation

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.RecordComponentVisitor
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Type-safe DSL builder wrapping an ASM [AnnotationVisitor] with automatic `visitEnd()` scoping.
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

    public infix fun String.assign(value: Boolean): Unit = value(this, value)

    public infix fun String.assign(value: Byte): Unit = value(this, value)

    public infix fun String.assign(value: Char): Unit = value(this, value)

    public infix fun String.assign(value: Short): Unit = value(this, value)

    public infix fun String.assign(value: Int): Unit = value(this, value)

    public infix fun String.assign(value: Long): Unit = value(this, value)

    public infix fun String.assign(value: Float): Unit = value(this, value)

    public infix fun String.assign(value: Double): Unit = value(this, value)

    public infix fun String.assign(value: String): Unit = value(this, value)

    public infix fun String.assign(values: BooleanArray): Unit = value(this, values)

    public infix fun String.assign(values: ByteArray): Unit = value(this, values)

    public infix fun String.assign(values: CharArray): Unit = value(this, values)

    public infix fun String.assign(values: ShortArray): Unit = value(this, values)

    public infix fun String.assign(values: IntArray): Unit = value(this, values)

    public infix fun String.assign(values: LongArray): Unit = value(this, values)

    public infix fun String.assign(values: FloatArray): Unit = value(this, values)

    public infix fun String.assign(values: DoubleArray): Unit = value(this, values)

    public infix fun String.assign(type: TypeDescriptor): Unit = value(this, type)

    public infix fun String.assign(type: InternalName): Unit = value(this, type)

    public infix fun String.assign(constant: EnumConstant): Unit = value(this, constant)

    public infix fun String.assign(constant: Enum<*>): Unit = value(this, constant)

    public infix fun String.assign(values: Array<String>): Unit = value(this, values)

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
}

/**
 * Type-safe DSL builder for JVM annotation array attribute elements.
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
 * Type-safe DSL builder for emitting a single unnamed annotation value (used by `AnnotationDefault`).
 */
@BytecodeDsl
public class AnnotationValueBuilder internal constructor(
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

/**
 * Populates an annotation using [AnnotationBuilder] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun AnnotationVisitor.buildAnnotation(block: AnnotationBuilder.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    AnnotationBuilder(this).block()
    visitEnd()
}

/**
 * Populates an annotation array using [AnnotationArrayBuilder] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun AnnotationVisitor.buildAnnotationArray(block: AnnotationArrayBuilder.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    AnnotationArrayBuilder(this).block()
    visitEnd()
}

/**
 * Emits an annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public fun ClassVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> ClassVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(typeRef.value, typePath, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public fun ClassVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [ClassVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> ClassVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun FieldVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public fun FieldVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> FieldVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun FieldVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(typeRef.value, typePath, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public fun FieldVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [FieldVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> FieldVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> MethodVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a parameter annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitParameterAnnotation(parameterIndex, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a parameter annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitParameterAnnotation(parameterIndex, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified parameter annotation [A] onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> MethodVisitor.emitParameterAnnotation(
    parameterIndex: Int,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitParameterAnnotation(parameterIndex, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(typeRef.value, typePath, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public fun MethodVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [MethodVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> MethodVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, TypeDescriptor.of<A>(), visible, block)

/**
 * Emits an annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun RecordComponentVisitor.emitAnnotation(
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Annotation requires object type descriptor, got '${type.value}'." }
    visitAnnotation(type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits an annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public fun RecordComponentVisitor.emitAnnotation(
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified annotation [A] onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> RecordComponentVisitor.emitAnnotation(
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitAnnotation(TypeDescriptor.of<A>(), visible, block)

/**
 * Emits a type annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun RecordComponentVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: TypeDescriptor,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
    visitTypeAnnotation(typeRef.value, typePath, type.value, visible)?.buildAnnotation(block)
}

/**
 * Emits a type annotation onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public fun RecordComponentVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    type: InternalName,
    visible: Boolean = true,
    block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, type.toTypeDescriptor(), visible, block)

/**
 * Emits a reified type annotation [A] onto this [RecordComponentVisitor] and closes it with `visitEnd()`.
 */
public inline fun <reified A : Annotation> RecordComponentVisitor.emitTypeAnnotation(
    typeRef: TypeReference,
    typePath: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = emitTypeAnnotation(typeRef, typePath, TypeDescriptor.of<A>(), visible, block)
