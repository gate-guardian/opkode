@file:JvmName("AnnotationModel")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.model

import org.objectweb.asm.TypeReference

/**
 * Immutable carrier representing an enum constant `(enumType, name)` inside a JVM annotation attribute
 * or annotation default value.
 */
public data class EnumConstant(
    public val type: TypeDescriptor,
    public val name: String,
) {
    init {
        require(type.isObject) { "Enum constant requires an object type descriptor, got '${type.value}'." }
        require(name.isNotEmpty()) { "Enum constant name must not be empty." }
    }

    override fun toString(): String = "${type.toInternalName().value}.$name"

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

/**
 * Typed wrapper around ASM [TypeReference] identifying which type use a type annotation
 * applies to (JVMS `target_type`, §4.7.20.1).
 *
 * Pass to `emitTypeAnnotation`/`typeAnnotation` (declarations), `insnAnnotation`
 * (instructions), `tryCatchAnnotation` (catch parameters) or `localVariableAnnotation`
 * (local/resource variables); reach inside composite types with [typePath].
 */
@JvmInline
public value class AnnotationTarget private constructor(
    public val typeReference: TypeReference,
) {
    public companion object {
        /** The superclass (`index = -1`) or the [index]-th implemented interface. */
        public fun superType(index: Int = -1): AnnotationTarget =
            AnnotationTarget(TypeReference.newSuperTypeReference(index))

        /** The [index]-th class type parameter declaration (`class C<@A T>`). */
        public fun classTypeParameter(index: Int): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeParameterReference(TypeReference.CLASS_TYPE_PARAMETER, index),
            )

        /** The [bound]-th bound of class type parameter [param] (`class C<T extends @A B>`). */
        public fun classTypeParameterBound(
            param: Int,
            bound: Int,
        ): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeParameterBoundReference(
                    TypeReference.CLASS_TYPE_PARAMETER_BOUND,
                    param,
                    bound,
                ),
            )

        /** The [index]-th method type parameter declaration (`<@A T> m()`). */
        public fun methodTypeParameter(index: Int): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeParameterReference(TypeReference.METHOD_TYPE_PARAMETER, index),
            )

        /** The [bound]-th bound of method type parameter [param] (`<T extends @A B> m()`). */
        public fun methodTypeParameterBound(
            param: Int,
            bound: Int,
        ): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeParameterBoundReference(
                    TypeReference.METHOD_TYPE_PARAMETER_BOUND,
                    param,
                    bound,
                ),
            )

        /** A field's type (`@A T field`). */
        public fun field(): AnnotationTarget = AnnotationTarget(TypeReference.newTypeReference(TypeReference.FIELD))

        /** A method's return type (`@A T m()`). */
        public fun methodReturn(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.METHOD_RETURN))

        /** A method's receiver type (`void m(@A Foo this)`). */
        public fun methodReceiver(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.METHOD_RECEIVER))

        /** The [index]-th formal parameter type of method (`void m(@A String s)`). */
        public fun formalParameter(index: Int): AnnotationTarget =
            AnnotationTarget(TypeReference.newFormalParameterReference(index))

        /** The [index]-th exception type in a `throws` clause (`void m() throws @A E`). */
        public fun throws(index: Int): AnnotationTarget = AnnotationTarget(TypeReference.newExceptionReference(index))

        /** The [index]-th catch block's exception parameter type (`catch (@A E e)`). */
        public fun exceptionParameter(index: Int): AnnotationTarget =
            AnnotationTarget(TypeReference.newTryCatchReference(index))

        /** A local variable's declared type (`@A String s`). */
        public fun localVariable(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.LOCAL_VARIABLE))

        /** A try-with-resources variable's type (`try (@A R r = ...) {}`). */
        public fun resourceVariable(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.RESOURCE_VARIABLE))

        /** An `instanceof` check's tested type (`x instanceof @A T`). */
        public fun instanceof(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.INSTANCEOF))

        /** A constructor call's constructed type (`new @A Foo()`). */
        public fun newInstance(): AnnotationTarget = AnnotationTarget(TypeReference.newTypeReference(TypeReference.NEW))

        /** A constructor reference's created type (`Foo::new`). */
        public fun constructorReference(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.CONSTRUCTOR_REFERENCE))

        /** A method reference's target type (`Foo::bar`). */
        public fun methodReference(): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeReference(TypeReference.METHOD_REFERENCE))

        /** A cast's target type or [argument]-th intersection bound (`(@A T) x`). */
        public fun cast(argument: Int = 0): AnnotationTarget =
            AnnotationTarget(TypeReference.newTypeArgumentReference(TypeReference.CAST, argument))

        /** The [argument]-th explicit type argument of a constructor call (`new <@A T> Foo()`). */
        public fun constructorInvocationArgument(argument: Int): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeArgumentReference(
                    TypeReference.CONSTRUCTOR_INVOCATION_TYPE_ARGUMENT,
                    argument,
                ),
            )

        /** The [argument]-th explicit type argument of a method call (`o.<@A T> m()`). */
        public fun methodInvocationArgument(argument: Int): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeArgumentReference(
                    TypeReference.METHOD_INVOCATION_TYPE_ARGUMENT,
                    argument,
                ),
            )

        /** The [argument]-th explicit type argument of a constructor reference (`Foo::<@A T> new`). */
        public fun constructorReferenceArgument(argument: Int): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeArgumentReference(
                    TypeReference.CONSTRUCTOR_REFERENCE_TYPE_ARGUMENT,
                    argument,
                ),
            )

        /** The [argument]-th explicit type argument of a method reference (`Foo::<@A T> m`). */
        public fun methodReferenceArgument(argument: Int): AnnotationTarget =
            AnnotationTarget(
                TypeReference.newTypeArgumentReference(
                    TypeReference.METHOD_REFERENCE_TYPE_ARGUMENT,
                    argument,
                ),
            )
    }
}
