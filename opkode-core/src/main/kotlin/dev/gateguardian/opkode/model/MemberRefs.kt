package dev.gateguardian.opkode.model

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method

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

/**
 * Immutable reference to a JVM method or constructor (`owner.name descriptor`), matching
 * `CONSTANT_Methodref_info` / `CONSTANT_InterfaceMethodref_info`.
 */
public class MethodRef(
    public val owner: InternalName,
    public val name: String,
    public val descriptor: MethodDescriptor,
    public val isInterface: Boolean = false,
) {
    init {
        require(name.isNotEmpty()) { "Method name must not be empty." }
        require(!(owner.isArray && isInterface)) { "Array method owner ('${owner.value}') cannot be an interface." }
        if (name == "<init>") {
            require(descriptor.returnType.isVoid) {
                "Constructor descriptor must return 'V', got '${descriptor.value}'."
            }
            require(!owner.isArray) { "Constructor owner cannot be an array type ('${owner.value}')." }
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is MethodRef &&
                    owner == other.owner &&
                    name == other.name &&
                    descriptor == other.descriptor &&
                    isInterface == other.isInterface
            )

    override fun hashCode(): Int {
        var result = owner.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + descriptor.hashCode()
        result = 31 * result + isInterface.hashCode()
        return result
    }

    override fun toString(): String =
        "${owner.value}.$name${descriptor.value}" + if (isInterface) " (interface)" else ""

    public operator fun component1(): InternalName = owner

    public operator fun component2(): String = name

    public operator fun component3(): MethodDescriptor = descriptor

    public operator fun component4(): Boolean = isInterface

    public companion object {
        /**
         * Creates a [MethodRef] from a reflective [Method].
         */
        public fun of(method: Method): MethodRef =
            MethodRef(
                owner = InternalName.of(method.declaringClass),
                name = method.name,
                descriptor = MethodDescriptor.of(method),
                isInterface = method.declaringClass.isInterface,
            )

        /**
         * Creates a [MethodRef] for a reflective [Constructor] (`<init>`).
         */
        public fun of(constructor: Constructor<*>): MethodRef =
            MethodRef(
                owner = InternalName.of(constructor.declaringClass),
                name = "<init>",
                descriptor = MethodDescriptor.of(constructor),
                isInterface = false,
            )

        /**
         * Creates a [MethodRef] from a reified [Owner] class.
         */
        public inline fun <reified Owner : Any> of(
            name: String,
            descriptor: MethodDescriptor,
            isInterface: Boolean = Owner::class.java.isInterface,
        ): MethodRef = MethodRef(InternalName.of<Owner>(), name, descriptor, isInterface)
    }
}
