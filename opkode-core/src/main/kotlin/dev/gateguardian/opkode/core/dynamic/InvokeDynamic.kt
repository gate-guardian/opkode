@file:JvmName("DynamicConstants")
@file:Suppress("MatchingDeclarationName")

package dev.gateguardian.opkode.core.dynamic

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import org.objectweb.asm.ConstantDynamic
import org.objectweb.asm.Handle
import org.objectweb.asm.Type

/**
 * Target functional-interface SAM method signature used by `CodeEmitter.invokeLambda`.
 */
public class SamMethod(
    public val name: String,
    public val erasedDescriptor: MethodDescriptor,
    public val instantiatedDescriptor: MethodDescriptor = erasedDescriptor,
) {
    init {
        require(name.isNotEmpty()) { "SAM method name must not be empty." }
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is SamMethod &&
                    name == other.name &&
                    erasedDescriptor == other.erasedDescriptor &&
                    instantiatedDescriptor == other.instantiatedDescriptor
            )

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + erasedDescriptor.hashCode()
        result = 31 * result + instantiatedDescriptor.hashCode()
        return result
    }

    override fun toString(): String =
        "SamMethod(name='$name', erasedDescriptor=${erasedDescriptor.value}, " +
            "instantiatedDescriptor=${instantiatedDescriptor.value})"
}

/**
 * Builds an ASM [ConstantDynamic] (`CONSTANT_Dynamic_info`), automatically converting opkode descriptor
 * value types ([TypeDescriptor], [MethodDescriptor], [InternalName]) in [bootstrapArgs] to ASM [Type]s.
 */
public fun constantDynamic(
    name: String,
    type: TypeDescriptor,
    bootstrapMethod: Handle,
    bootstrapArgs: List<Any>,
): ConstantDynamic {
    require(name.isNotEmpty()) { "ConstantDynamic name must not be empty." }
    require(!type.isVoid) { "ConstantDynamic '$name' cannot have void ('V') type." }
    val normalized = normalizeBootstrapArgs(bootstrapArgs)
    return ConstantDynamic(name, type.value, bootstrapMethod, *normalized)
}

/**
 * Builds an ASM [ConstantDynamic] (`CONSTANT_Dynamic_info`) from variadic [bootstrapArgs].
 */
public fun constantDynamic(
    name: String,
    type: TypeDescriptor,
    bootstrapMethod: Handle,
    vararg bootstrapArgs: Any,
): ConstantDynamic = constantDynamic(name, type, bootstrapMethod, bootstrapArgs.asList())

/**
 * Builds an ASM [ConstantDynamic] (`CONSTANT_Dynamic_info`) with reified result type [T].
 */
public inline fun <reified T> constantDynamic(
    name: String,
    bootstrapMethod: Handle,
    bootstrapArgs: List<Any>,
): ConstantDynamic = constantDynamic(name, TypeDescriptor.of<T>(), bootstrapMethod, bootstrapArgs)

/**
 * Builds an ASM [ConstantDynamic] (`CONSTANT_Dynamic_info`) with reified result type [T] from variadic [bootstrapArgs].
 */
public inline fun <reified T> constantDynamic(
    name: String,
    bootstrapMethod: Handle,
    vararg bootstrapArgs: Any,
): ConstantDynamic = constantDynamic(name, TypeDescriptor.of<T>(), bootstrapMethod, bootstrapArgs.asList())

internal fun normalizeBootstrapArgs(args: List<Any>): Array<Any> =
    Array(args.size) { index ->
        when (val arg = args[index]) {
            is TypeDescriptor -> {
                require(arg.isReference) {
                    "Primitive TypeDescriptor '${arg.value}' cannot be a constant pool Type bootstrap arg."
                }
                arg.toAsmType()
            }

            is InternalName -> {
                arg.toAsmType()
            }

            is MethodDescriptor -> {
                arg.toAsmType()
            }

            is Int, is Long, is Float, is Double, is String, is Type, is Handle, is ConstantDynamic -> {
                arg
            }

            else -> {
                throw IllegalArgumentException("Unsupported bootstrap argument type: ${arg::class.java.name}")
            }
        }
    }
