package dev.gateguardian.opkode.model

/**
 * A JVM generic `Signature` attribute string (JVMS §4.7.9.1).
 *
 * The raw grammar is opaque — construct via `classSignature`, `methodSignature`, or
 * `fieldSignature`. [JvmSignature] itself is a transparent wrapper; passing a raw string
 * (`JvmSignature("Ljava/util/List<LFoo;>;")`) remains possible as an escape hatch.
 */
@JvmInline
public value class JvmSignature(
    public val value: String,
)

/**
 * A `JavaTypeSignature`/`ReferenceTypeSignature` term inside a generic signature
 * (JVMS §4.7.9.1).
 */
public sealed interface TypeSignature {
    /** A primitive `BaseType` (`I`, `J`, ...) or `V` — legal only inside method signatures. */
    public class Primitive(
        public val descriptor: TypeDescriptor,
    ) : TypeSignature {
        init {
            require(descriptor.isPrimitive || descriptor.isVoid) {
                "Signature base type requires a primitive or void descriptor, got '${descriptor.value}'."
            }
        }
    }

    /** A `TypeVariableSignature` (`Tname;`). */
    public class TypeVariable(
        public val name: String,
    ) : TypeSignature {
        init {
            require(name.isNotEmpty()) { "Type variable name must not be empty." }
            require(name.none { it in ".;[/<>:" }) {
                "Type variable name '$name' contains illegal signature character."
            }
        }
    }

    /** An `ArrayTypeSignature` (`[elem`). */
    public class Array(
        public val element: TypeSignature,
    ) : TypeSignature

    /**
     * A `ClassTypeSignature` (`Lowner<args>.suffix<args>;`) — [owner] is the outermost binary
     * name, [suffixes] carry inner-class segments each with their own type arguments.
     */
    public class ClassType(
        public val owner: InternalName,
        public val arguments: List<TypeArgument> = emptyList(),
        public val suffixes: List<Suffix> = emptyList(),
    ) : TypeSignature {
        init {
            require(!owner.isArray) { "Class type signature requires a class name, got '${owner.value}'." }
        }

        /** An inner-class `SimpleClassTypeSignature` segment. */
        public class Suffix(
            public val name: String,
            public val arguments: List<TypeArgument> = emptyList(),
        )
    }
}

/** A `TypeArgument` inside a class type signature's `<...>` (JVMS §4.7.9.1). */
public sealed interface TypeArgument {
    /** An exact type argument (`Foo`). */
    public class Exact(
        public val type: TypeSignature,
    ) : TypeArgument {
        init {
            requireReference(type, "Type argument")
        }
    }

    /** An upper-bounded wildcard (`? extends Foo`). */
    public class Extends(
        public val bound: TypeSignature,
    ) : TypeArgument {
        init {
            requireReference(bound, "Wildcard bound")
        }
    }

    /** A lower-bounded wildcard (`? super Foo`). */
    public class Super(
        public val bound: TypeSignature,
    ) : TypeArgument {
        init {
            requireReference(bound, "Wildcard bound")
        }
    }

    /** An unbounded wildcard (`?` → `*`). */
    public data object Any : TypeArgument
}

private fun requireReference(
    type: TypeSignature,
    context: String,
) {
    require(type !is TypeSignature.Primitive) { "$context must be a reference type signature." }
}

internal fun TypeSignature.emitTo(out: StringBuilder) {
    when (this) {
        is TypeSignature.Primitive -> {
            out.append(descriptor.value)
        }

        is TypeSignature.TypeVariable -> {
            out.append('T').append(name).append(';')
        }

        is TypeSignature.Array -> {
            out.append('[').also { element.emitTo(out) }
        }

        is TypeSignature.ClassType -> {
            out.append('L').append(owner.value)
            if (arguments.isNotEmpty()) {
                out.append('<')
                arguments.forEach { it.emitTo(out) }
                out.append('>')
            }
            suffixes.forEach { s ->
                out.append('.').append(s.name)
                if (s.arguments.isNotEmpty()) {
                    out.append('<')
                    s.arguments.forEach { it.emitTo(out) }
                    out.append('>')
                }
            }
            out.append(';')
        }
    }
}

internal fun TypeArgument.emitTo(out: StringBuilder) {
    when (this) {
        is TypeArgument.Exact -> type.emitTo(out)
        is TypeArgument.Extends -> out.append('+').also { bound.emitTo(out) }
        is TypeArgument.Super -> out.append('-').also { bound.emitTo(out) }
        TypeArgument.Any -> out.append('*')
    }
}
