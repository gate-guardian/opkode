@file:JvmName("Signatures")

package dev.gateguardian.opkode.model

import dev.gateguardian.opkode.BytecodeDsl

/**
 * Builds a `ClassTypeSignature` — DSL scope behind `classType(name) {}`, also reused for
 * inner-class suffix segments.
 */
@BytecodeDsl
public class ClassTypeSignatureBuilder {
    internal val arguments = mutableListOf<TypeArgument>()
    internal val suffixes = mutableListOf<TypeSignature.ClassType.Suffix>()

    /** An exact type argument (`Foo` / type variable / array). */
    public fun argument(type: TypeSignature) {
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
    public fun wildcardExtends(type: TypeSignature) {
        arguments += TypeArgument.Extends(type)
    }

    /** A lower-bounded wildcard argument (`? super T`). */
    public fun wildcardSuper(type: TypeSignature) {
        arguments += TypeArgument.Super(type)
    }

    /** An inner-class segment (`Outer.Inner`), carrying its own type arguments. */
    public fun inner(
        name: String,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        require(name.isNotEmpty()) { "Inner class segment name must not be empty." }
        val b = ClassTypeSignatureBuilder()
        b.block()
        require(b.suffixes.isEmpty()) { "Inner class segment cannot have its own suffixes." }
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
    private var classBound: TypeSignature? = null
    private val interfaceBounds = mutableListOf<TypeSignature>()

    /** The parameter's class bound (`T extends Bound`). */
    public fun classBound(type: TypeSignature) {
        requireReference(type, "Type parameter class bound")
        classBound = type
    }

    /** The parameter's class bound as a class reference. */
    public fun classBound(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        classBound = classType(name, block)
    }

    /** An additional interface bound (`T extends ... & Bound`). */
    public fun interfaceBound(type: TypeSignature) {
        requireReference(type, "Type parameter interface bound")
        interfaceBounds += type
    }

    /** An additional interface bound as a class reference. */
    public fun interfaceBound(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        interfaceBounds += classType(name, block)
    }

    internal fun emit(out: StringBuilder) {
        out.append(name).append(':')
        classBound?.emitTo(out)
        for (bound in interfaceBounds) out.append(':').also { bound.emitTo(out) }
    }
}

/**
 * Builds a `ClassSignature` (`<params>Superclass Interfaces...`).
 */
@BytecodeDsl
public class ClassSignatureBuilder {
    private val typeParameters = mutableListOf<TypeParameterBuilder>()
    private var superclass: TypeSignature = classType(InternalName.Object)
    private val superinterfaces = mutableListOf<TypeSignature>()

    /** Declares a type parameter (`T extends Bound & Iface`). */
    public fun typeParameter(
        name: String,
        block: TypeParameterBuilder.() -> Unit = {},
    ) {
        val b = TypeParameterBuilder(name)
        b.block()
        typeParameters += b
    }

    /** The superclass signature — defaults to `java/lang/Object`. */
    public fun superclass(type: TypeSignature) {
        requireReference(type, "Superclass signature")
        superclass = type
    }

    /** The superclass signature as a class reference. */
    public fun superclass(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        superclass = classType(name, block)
    }

    /** Adds a superinterface signature. */
    public fun superinterface(type: TypeSignature) {
        requireReference(type, "Superinterface signature")
        superinterfaces += type
    }

    /** Adds a superinterface signature as a class reference. */
    public fun superinterface(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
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
    private var result: TypeSignature = TypeSignature.Primitive(TypeDescriptor.Void)
    private val throwsTypes = mutableListOf<TypeSignature>()

    /** Declares a type parameter (`T extends Bound & Iface`). */
    public fun typeParameter(
        name: String,
        block: TypeParameterBuilder.() -> Unit = {},
    ) {
        val b = TypeParameterBuilder(name)
        b.block()
        typeParameters += b
    }

    /** A parameter type — primitive or reference. */
    public fun parameter(type: TypeSignature) {
        require(type !is TypeSignature.Primitive || !type.descriptor.isVoid) {
            "Method signature parameter cannot have void ('V') type."
        }
        parameters += type
    }

    /** A parameter type as a class reference. */
    public fun parameter(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        parameters += classType(name, block)
    }

    /** A parameter type from a [TypeDescriptor] (primitive, object, or array; rejects `void`). */
    public fun parameter(descriptor: TypeDescriptor) {
        require(!descriptor.isVoid) { "Method signature parameter cannot have void ('V') type." }
        parameters += descriptor.toTypeSignature()
    }

    /** The result type — `TypeDescriptor.Void` emits `V`. */
    public fun returns(type: TypeSignature) {
        result = type
    }

    /** The result type as a class reference. */
    public fun returns(
        name: InternalName,
        block: ClassTypeSignatureBuilder.() -> Unit = {},
    ) {
        result = classType(name, block)
    }

    /** The result type from a [TypeDescriptor] (use `TypeDescriptor.Void` for `V`). */
    public fun returns(descriptor: TypeDescriptor) {
        result = descriptor.toTypeSignature()
    }

    /** A `ThrowsSignature` entry. */
    public fun throws(type: TypeSignature) {
        requireReference(type, "Throws signature")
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
        result.emitTo(out)
        throwsTypes.forEach { out.append('^').also { _ -> it.emitTo(out) } }
        return JvmSignature(out.toString())
    }
}

/**
 * Builds a `ClassSignature` for `signature` parameters of `emitClass`/`buildClass`/field/method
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
    val b = ClassSignatureBuilder()
    b.block()
    return b.emit()
}

/**
 * Builds a `MethodSignature` for `signature` parameters of method DSL functions.
 */
public fun methodSignature(block: MethodSignatureBuilder.() -> Unit): JvmSignature {
    val b = MethodSignatureBuilder()
    b.block()
    return b.emit()
}

/**
 * Builds a `FieldSignature` (a single `ReferenceTypeSignature`) for `signature` parameters of
 * field DSL functions.
 */
public fun fieldSignature(type: TypeSignature): JvmSignature {
    require(type !is TypeSignature.Primitive) { "Field signatures must be a reference type." }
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
): TypeSignature {
    val b = ClassTypeSignatureBuilder()
    b.block()
    return TypeSignature.ClassType(name, b.arguments.toList(), b.suffixes.toList())
}

/**
 * A `TypeVariableSignature` reference (`T`).
 */
public fun typeVariable(name: String): TypeSignature = TypeSignature.TypeVariable(name)

/**
 * An `ArrayTypeSignature` (`[elem`).
 */
public fun arrayOf(element: TypeSignature): TypeSignature = TypeSignature.Array(element)

/**
 * A `BaseType` — primitive descriptor, legal only inside method signatures.
 */
public fun primitive(descriptor: TypeDescriptor): TypeSignature = TypeSignature.Primitive(descriptor)

private fun TypeDescriptor.toTypeSignature(): TypeSignature =
    when {
        isPrimitive || isVoid -> TypeSignature.Primitive(this)
        isObject -> TypeSignature.ClassType(toInternalName())
        else -> TypeSignature.Array(componentType().toTypeSignature())
    }

private fun requireReference(
    type: TypeSignature,
    context: String,
) {
    require(type !is TypeSignature.Primitive) { "$context must be a reference type signature." }
}
