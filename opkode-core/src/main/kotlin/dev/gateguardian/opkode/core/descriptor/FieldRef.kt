package dev.gateguardian.opkode.core.descriptor

import java.lang.reflect.Field

/**
 * Immutable reference to a JVM field (`owner.name:type`), matching `CONSTANT_Fieldref_info`.
 */
public class FieldRef(
    public val owner: InternalName,
    public val name: String,
    public val type: TypeDescriptor,
) {
    init {
        require(!owner.isArray) { "Field owner for '$name' cannot be an array type ('${owner.value}')." }
        require(name.isNotEmpty()) { "Field name must not be empty." }
        require(!type.isVoid) { "Field '$name' cannot have void ('V') type." }
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is FieldRef && owner == other.owner && name == other.name && type == other.type)

    override fun hashCode(): Int {
        var result = owner.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + type.hashCode()
        return result
    }

    override fun toString(): String = "${owner.value}.$name:${type.value}"

    public operator fun component1(): InternalName = owner

    public operator fun component2(): String = name

    public operator fun component3(): TypeDescriptor = type

    public companion object {
        /**
         * Creates a [FieldRef] from a reflective [Field].
         */
        public fun of(field: Field): FieldRef =
            FieldRef(
                owner = InternalName.of(field.declaringClass),
                name = field.name,
                type = TypeDescriptor.of(field.type),
            )

        /**
         * Creates a [FieldRef] from reified [Owner] and [Type] parameters.
         */
        public inline fun <reified Owner : Any, reified Type> of(name: String): FieldRef =
            FieldRef(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())
    }
}
