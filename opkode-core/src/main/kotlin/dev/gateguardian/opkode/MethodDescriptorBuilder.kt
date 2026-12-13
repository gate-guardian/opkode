@file:JvmName("MethodDescriptors")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * DSL builder for constructing [MethodDescriptor] instances of arbitrary arity (defaulting to `void` return).
 */
@BytecodeDsl
public class MethodDescriptorBuilder internal constructor() {
    private val parameterTypes = ArrayList<TypeDescriptor>()
    private var returnType: TypeDescriptor = TypeDescriptor.Void

    public fun param(type: TypeDescriptor) {
        require(!type.isVoid) { "Method parameter cannot have void ('V') type." }
        parameterTypes.add(type)
    }

    public fun param(type: InternalName): Unit = param(type.toTypeDescriptor())

    public inline fun <reified T> param(): Unit = param(TypeDescriptor.of<T>())

    public fun returns(type: TypeDescriptor) {
        returnType = type
    }

    public fun returns(type: InternalName): Unit = returns(type.toTypeDescriptor())

    public inline fun <reified T> returns(): Unit = returns(TypeDescriptor.of<T>())

    public fun returnsVoid() {
        returnType = TypeDescriptor.Void
    }

    internal fun build(): MethodDescriptor = MethodDescriptor.of(returnType, parameterTypes)
}

/**
 * Builds a [MethodDescriptor] via [MethodDescriptorBuilder], defaulting to a `void` (`V`) return type.
 */
@OptIn(ExperimentalContracts::class)
public fun methodDescriptor(block: MethodDescriptorBuilder.() -> Unit): MethodDescriptor {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return MethodDescriptorBuilder().apply(block).build()
}
