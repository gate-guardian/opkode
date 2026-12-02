package dev.gateguardian.opkode.core.annotation

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor

/**
 * Immutable carrier representing an enum constant `(enumType, name)` inside a JVM annotation attribute
 * or annotation default value.
 */
public class EnumConstant(
    public val type: TypeDescriptor,
    public val name: String,
) {
    init {
        require(type.isObject) { "Enum constant requires an object type descriptor, got '${type.value}'." }
        require(name.isNotEmpty()) { "Enum constant name must not be empty." }
    }

    override fun equals(other: Any?): Boolean =
        this === other || (other is EnumConstant && type == other.type && name == other.name)

    override fun hashCode(): Int = 31 * type.hashCode() + name.hashCode()

    override fun toString(): String = "${type.toInternalName().value}.$name"

    public operator fun component1(): TypeDescriptor = type

    public operator fun component2(): String = name

    public companion object {
        /**
         * Creates an [EnumConstant] for an [InternalName] enum type and constant [name].
         */
        public fun of(
            enumType: InternalName,
            name: String,
        ): EnumConstant = EnumConstant(enumType.toTypeDescriptor(), name)

        /**
         * Creates an [EnumConstant] from a runtime enum [constant].
         */
        public fun of(constant: Enum<*>): EnumConstant =
            EnumConstant(
                type = TypeDescriptor.of(constant.declaringJavaClass),
                name = constant.name,
            )

        /**
         * Creates an [EnumConstant] for a reified enum type [E] and constant [name].
         */
        public inline fun <reified E : Enum<E>> of(name: String): EnumConstant =
            EnumConstant(TypeDescriptor.of(E::class.java), name)
    }
}
