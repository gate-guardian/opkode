@file:OptIn(ExperimentalContracts::class)
@file:JvmName("Signatures")

package dev.gateguardian.opkode.model

import dev.gateguardian.opkode.BytecodeDsl
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind.EXACTLY_ONCE
import kotlin.contracts.contract

/**
 * Builds a `ClassTypeSignature` — DSL scope behind `classType(name) {}`, also reused for
 * inner-class suffix segments.
 */
@BytecodeDsl
public class ClassTypeSignatureBuilder {
    internal val arguments = mutableListOf<TypeArgument>()
    internal val suffixes = mutableListOf<TypeSignature.ClassType.Suffix>()

    /** An exact type argument (`Foo` / type variable / array). */
    public fun argument(type: TypeSignature.Reference) {
        arguments += TypeArgument.Exact(type)
    }

    /** An exact type argument referencing a type variable (`T`). */
    public fun argument(typeVariable: String) {
        arguments += TypeArgument.Exact(TypeSignature.TypeVariable(typeVariable))
    }

    /** An unbounded wildcard argument (`?` → `*`). */
    public fun wildcard() {
        arguments += TypeArgument.Any
    }

    /** An upper-bounded wildcard argument (`? extends T`). */
    public fun wildcardExtends(type: TypeSignature.Reference) {
        arguments += TypeArgument.Extends(type)
    }

    /** A lower-bounded wildcard argument (`? super T`). */
    public fun wildcardSuper(type: TypeSignature.Reference) {
        arguments += TypeArgument.Super(type)
    }

    /** An inner-class segment (`Outer.Inner`), carrying its own type arguments. */
    public fun inner(
        name: String,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        require(name.isNotEmpty()) { "Inner class segment name must not be empty" }
        val b = ClassTypeSignatureBuilder()
        b.block()
        require(b.suffixes.isEmpty()) { "Inner class segment cannot have its own suffixes" }
        suffixes += TypeSignature.ClassType.Suffix(name, b.arguments.toList())
    }
}

/**
 * Builds one type-parameter declaration (`T:bound:ifaceBound...`) inside a class or method
 * signature's `<...>`.
 */
@BytecodeDsl
public class TypeParameterBuilder(
    private val name: String,
) {
    private var classBound: TypeSignature.Reference? = null
    private val interfaceBounds = mutableListOf<TypeSignature.Reference>()

    /** The parameter's class bound (`T extends Bound`). */
    public fun classBound(type: TypeSignature.Reference) {
        classBound = type
    }

    /** The parameter's class bound as a class reference. */
    public fun classBound(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        classBound = classType(name, block)
    }

    /** An additional interface bound (`T extends ... & Bound`). */
    public fun interfaceBound(type: TypeSignature.Reference) {
        interfaceBounds += type
    }

    /** An additional interface bound as a class reference. */
    public fun interfaceBound(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        interfaceBounds += classType(name, block)
    }

    internal fun emit(out: StringBuilder) {
        out.append(name).append(':')
        classBound?.emitTo(out)
        for (bound in interfaceBounds) {
            out.append(':')
            bound.emitTo(out)
        }
    }
}

/**
 * Builds a `ClassSignature` (`<params>Superclass Interfaces...`).
 */
@BytecodeDsl
public class ClassSignatureBuilder {
    private val typeParameters = mutableListOf<TypeParameterBuilder>()
    private var superclass = classType(InternalName.Object)
    private val superinterfaces = mutableListOf<TypeSignature.ClassType>()

    /** Declares a type parameter (`T extends Bound & Iface`). */
    public fun typeParameter(
        name: String,
        block: TypeParameterBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        val b = TypeParameterBuilder(name)
        b.block()
        typeParameters += b
    }

    /** The superclass signature — defaults to `java/lang/Object`. */
    public fun superclass(type: TypeSignature.ClassType) {
        superclass = type
    }

    /** The superclass signature as a class reference. */
    public fun superclass(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        superclass = classType(name, block)
    }

    /** Adds a superinterface signature. */
    public fun superinterface(type: TypeSignature.ClassType) {
        superinterfaces += type
    }

    /** Adds a superinterface signature as a class reference. */
    public fun superinterface(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        superinterfaces += classType(name, block)
    }

    internal fun emit(): JvmSignature {
        val out = StringBuilder()
        if (typeParameters.isNotEmpty()) {
            out.append('<')
            typeParameters.forEach { it.emit(out) }
            out.append('>')
        }
        superclass.emitTo(out)
        superinterfaces.forEach { it.emitTo(out) }
        return JvmSignature(out.toString())
    }
}

/**
 * Builds a `MethodSignature` (`<params>(args)Result^Throws...`).
 */
@BytecodeDsl
public class MethodSignatureBuilder {
    private val typeParameters = mutableListOf<TypeParameterBuilder>()
    private val parameters = mutableListOf<TypeSignature>()
    private var result: TypeSignature? = null
    private val throwsTypes = mutableListOf<TypeSignature.ThrowsType>()

    /** Declares a type parameter (`T extends Bound & Iface`). */
    public fun typeParameter(
        name: String,
        block: TypeParameterBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        val b = TypeParameterBuilder(name)
        b.block()
        typeParameters += b
    }

    /** A parameter type — primitive or reference. */
    public fun param(type: TypeSignature) {
        parameters += type
    }

    /** A parameter type as a class reference. */
    public fun param(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        parameters += classType(name, block)
    }

    /** A parameter type from a [TypeDescriptor] (primitive, object, or array; rejects `void`). */
    public fun param(descriptor: TypeDescriptor) {
        require(!descriptor.isVoid) { "Method signature parameter cannot have void ('V') type" }
        parameters += descriptor.toTypeSignature()
    }

    /** A primitive or reference result type. */
    public fun returns(type: TypeSignature) {
        result = type
    }

    /** The result type as a class reference. */
    public fun returns(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, EXACTLY_ONCE) }
        result = classType(name, block)
    }

    /** The result type from a [TypeDescriptor] (use `TypeDescriptor.Void` for `V`). */
    public fun returns(descriptor: TypeDescriptor) {
        result = if (descriptor.isVoid) null else descriptor.toTypeSignature()
    }

    /** A `ThrowsSignature` entry. */
    public fun throws(type: TypeSignature.ThrowsType) {
        throwsTypes += type
    }

    /** A `ThrowsSignature` entry as a class reference. */
    public fun throws(name: InternalName) {
        throwsTypes += TypeSignature.ClassType(name)
    }

    internal fun emit(): JvmSignature {
        val out = StringBuilder()
        if (typeParameters.isNotEmpty()) {
            out.append('<')
            typeParameters.forEach { it.emit(out) }
            out.append('>')
        }
        out.append('(')
        parameters.forEach { it.emitTo(out) }
        out.append(')')
        result?.emitTo(out) ?: out.append('V')
        for (type in throwsTypes) {
            out.append('^')
            type.emitTo(out)
        }
        return JvmSignature(out.toString())
    }
}

/**
 * Builds a `ClassSignature` for `signature` parameters of `buildClass`/`emitClass`/field/method
 * DSL functions.
 *
 * ```
 * signature = classSignature {
 *     typeParameter("T") {
 *         classBound(InternalName.Number)
 *     }
 *     superclass(InternalName.ArrayList) { argument("T") }
 *     superinterface(InternalName.List) { argument("T") }
 * }
 * // → "<T:Ljava/lang/Number;>Ljava/util/ArrayList<TT;>;Ljava/util/List<TT;>;"
 * ```
 */
public fun classSignature(block: ClassSignatureBuilder.() -> Unit): JvmSignature {
    contract { callsInPlace(block, EXACTLY_ONCE) }
    val b = ClassSignatureBuilder()
    b.block()
    return b.emit()
}

/**
 * Builds a `MethodSignature` for `signature` parameters of method DSL functions.
 */
public fun methodSignature(block: MethodSignatureBuilder.() -> Unit): JvmSignature {
    contract { callsInPlace(block, EXACTLY_ONCE) }
    val b = MethodSignatureBuilder()
    b.block()
    return b.emit()
}

/**
 * Builds a `FieldSignature` (a single `ReferenceTypeSignature`) for `signature` parameters of
 * field DSL functions.
 */
public fun fieldSignature(type: TypeSignature.Reference): JvmSignature {
    val out = StringBuilder()
    type.emitTo(out)
    return JvmSignature(out.toString())
}

/**
 * A class type signature — the canonical `ReferenceTypeSignature` constructor.
 */
public fun classType(
    name: InternalName,
    block: ClassTypeSignatureBuilder.() -> Unit = {},
): TypeSignature.ClassType {
    contract { callsInPlace(block, EXACTLY_ONCE) }
    val b = ClassTypeSignatureBuilder()
    b.block()
    return TypeSignature.ClassType(name, b.arguments.toList(), b.suffixes.toList())
}

/** Uses the raw class of [T] as the owner and declares its type arguments in [block]. */
public inline fun <reified T : Any> classType(
    noinline block: ClassTypeSignatureBuilder.() -> Unit = {},
): TypeSignature.ClassType {
    contract { callsInPlace(block, EXACTLY_ONCE) }
    return classType(name<T>(), block)
}

/**
 * A `TypeVariableSignature` reference (`T`).
 */
public fun typeVariable(name: String): TypeSignature.TypeVariable = TypeSignature.TypeVariable(name)

/**
 * An `ArrayTypeSignature` (`[elem`).
 */
public fun TypeSignature.arrayOf(): TypeSignature.Array = TypeSignature.Array(this)

/**
 * A `BaseType` — non-void primitive descriptor.
 */
public fun primitive(descriptor: TypeDescriptor): TypeSignature.Primitive = TypeSignature.Primitive(descriptor)

private fun TypeDescriptor.toTypeSignature(): TypeSignature =
    when {
        isPrimitive -> TypeSignature.Primitive(this)
        isObject -> TypeSignature.ClassType(toInternalName())
        else -> TypeSignature.Array(componentType().toTypeSignature())
    }
