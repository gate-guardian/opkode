@file:JvmName("MethodDescriptors")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.model

import org.objectweb.asm.Type
import java.lang.reflect.Constructor
import java.lang.reflect.Method

/**
 * Typed wrapper around a JVM method descriptor (JVMS §4.3.3).
 */
@JvmInline
public value class MethodDescriptor(
    public val value: String,
) {
    init {
        require(isValidMethodDescriptor(value)) { "Invalid JVM method descriptor: '$value'" }
    }

    /**
     * Parameter-list prefix including parentheses (e.g. `"(ILjava/lang/String;)"`).
     */
    public val parameterPrefix: String
        get() = value.substring(0, value.indexOf(')') + 1)

    /**
     * Return type descriptor following the closing `')'`.
     */
    public val returnType: TypeDescriptor
        get() = TypeDescriptor(value.substring(value.indexOf(')') + 1))

    /**
     * Number of declared parameters without allocating intermediate lists.
     */
    public val parameterCount: Int
        get() {
            var count = 0
            var index = 1
            while (value[index] != ')') {
                index = parseNextTypeDescriptor(value, index, allowVoid = false)
                count++
            }
            return count
        }

    /**
     * Total JVM local-variable slots consumed by the method parameters (excluding `this`).
     */
    public val parameterSlots: Int
        get() {
            var slots = 0
            var index = 1
            while (value[index] != ')') {
                slots += slotSizeForDescriptorChar(value[index])
                index = parseNextTypeDescriptor(value, index, allowVoid = false)
            }
            return slots
        }

    /**
     * Ordered list of parameter [TypeDescriptor]s.
     */
    public val parameterTypes: List<TypeDescriptor>
        get() =
            buildList {
                var index = 1
                while (value[index] != ')') {
                    val next = parseNextTypeDescriptor(value, index, allowVoid = false)
                    add(TypeDescriptor(value.substring(index, next)))
                    index = next
                }
            }

    /**
     * Total JVM local-variable slots consumed by parameters plus optional `this` slot.
     */
    public fun totalParameterSlots(isStatic: Boolean): Int = parameterSlots + if (isStatic) 0 else 1

    /**
     * Returns the JVM local-variable slot index for parameter [parameterIndex],
     * accounting for `this` (when non-static) and 2-slot `J`/`D` parameters.
     */
    public fun parameterSlotOffset(
        parameterIndex: Int,
        isStatic: Boolean,
    ): Int {
        if (parameterIndex < 0) {
            throw IndexOutOfBoundsException("Parameter index must be >= 0, got $parameterIndex")
        }
        var slot = if (isStatic) 0 else 1
        var currentIndex = 0
        var descIndex = 1
        while (value[descIndex] != ')' && currentIndex < parameterIndex) {
            slot += slotSizeForDescriptorChar(value[descIndex])
            descIndex = parseNextTypeDescriptor(value, descIndex, allowVoid = false)
            currentIndex++
        }
        if (currentIndex < parameterIndex || value[descIndex] == ')') {
            throw IndexOutOfBoundsException(
                "Parameter index $parameterIndex out of bounds for descriptor '$value'",
            )
        }
        return slot
    }

    /**
     * Converts this descriptor into an ASM method [Type].
     */
    public fun toAsmType(): Type = Type.getMethodType(value)

    override fun toString(): String = value

    public companion object {
        public val VoidNoArgs: MethodDescriptor = MethodDescriptor("()V")

        /**
         * Builds a zero-argument [MethodDescriptor] returning [returnType].
         */
        public fun of(returnType: TypeDescriptor): MethodDescriptor = MethodDescriptor("()${returnType.value}")

        /**
         * Builds a 1-parameter [MethodDescriptor] returning [returnType].
         */
        public fun of(
            returnType: TypeDescriptor,
            p0: TypeDescriptor,
        ): MethodDescriptor = MethodDescriptor("(${requireParam(p0)})${returnType.value}")

        /**
         * Builds a 2-parameter [MethodDescriptor] returning [returnType].
         */
        public fun of(
            returnType: TypeDescriptor,
            p0: TypeDescriptor,
            p1: TypeDescriptor,
        ): MethodDescriptor = MethodDescriptor("(${requireParam(p0)}${requireParam(p1)})${returnType.value}")

        /**
         * Builds a 3-parameter [MethodDescriptor] returning [returnType].
         */
        public fun of(
            returnType: TypeDescriptor,
            p0: TypeDescriptor,
            p1: TypeDescriptor,
            p2: TypeDescriptor,
        ): MethodDescriptor =
            MethodDescriptor("(${requireParam(p0)}${requireParam(p1)}${requireParam(p2)})${returnType.value}")

        /**
         * Builds a 4-parameter [MethodDescriptor] returning [returnType].
         */
        public fun of(
            returnType: TypeDescriptor,
            p0: TypeDescriptor,
            p1: TypeDescriptor,
            p2: TypeDescriptor,
            p3: TypeDescriptor,
        ): MethodDescriptor =
            MethodDescriptor(
                "(${requireParam(p0)}${requireParam(p1)}${requireParam(p2)}${requireParam(p3)})${returnType.value}",
            )

        /**
         * Builds a [MethodDescriptor] from [returnType] and [parameterTypes].
         */
        public fun of(
            returnType: TypeDescriptor,
            parameterTypes: Iterable<TypeDescriptor>,
        ): MethodDescriptor {
            val built =
                buildString {
                    append('(')
                    for (param in parameterTypes) {
                        require(!param.isVoid) { "Method parameter cannot have void ('V') type." }
                        append(param.value)
                    }
                    append(')')
                    append(returnType.value)
                }
            return MethodDescriptor(built)
        }

        /**
         * Builds a zero-argument `void` (`V`) [MethodDescriptor].
         */
        public fun void(): MethodDescriptor = VoidNoArgs

        /**
         * Builds a 1-parameter `void` (`V`) [MethodDescriptor].
         */
        public fun void(p0: TypeDescriptor): MethodDescriptor = of(TypeDescriptor.Void, p0)

        /**
         * Builds a 2-parameter `void` (`V`) [MethodDescriptor].
         */
        public fun void(
            p0: TypeDescriptor,
            p1: TypeDescriptor,
        ): MethodDescriptor = of(TypeDescriptor.Void, p0, p1)

        /**
         * Builds a 3-parameter `void` (`V`) [MethodDescriptor].
         */
        public fun void(
            p0: TypeDescriptor,
            p1: TypeDescriptor,
            p2: TypeDescriptor,
        ): MethodDescriptor = of(TypeDescriptor.Void, p0, p1, p2)

        /**
         * Builds a 4-parameter `void` (`V`) [MethodDescriptor].
         */
        public fun void(
            p0: TypeDescriptor,
            p1: TypeDescriptor,
            p2: TypeDescriptor,
            p3: TypeDescriptor,
        ): MethodDescriptor = of(TypeDescriptor.Void, p0, p1, p2, p3)

        /**
         * Builds a `void` (`V`) [MethodDescriptor] from [parameterTypes].
         */
        public fun void(parameterTypes: Iterable<TypeDescriptor>): MethodDescriptor =
            of(TypeDescriptor.Void, parameterTypes)

        /**
         * Builds a [MethodDescriptor] from a reflective [Method].
         */
        public fun of(method: Method): MethodDescriptor = MethodDescriptor(Type.getMethodDescriptor(method))

        /**
         * Builds a [MethodDescriptor] from a reflective [Constructor].
         */
        public fun of(constructor: Constructor<*>): MethodDescriptor =
            MethodDescriptor(Type.getConstructorDescriptor(constructor))

        /**
         * Builds a zero-argument [MethodDescriptor] returning reified type [R].
         *
         * Note: `MethodDescriptor.of<Unit>()` returns `()Lkotlin/Unit;`; use [void] for `()V`.
         */
        public inline fun <reified R> of(): MethodDescriptor = of(TypeDescriptor.of<R>())

        /**
         * Builds a 1-parameter `void` (`V`) [MethodDescriptor] from reified parameter type [P0].
         */
        @JvmName("void1")
        public inline fun <reified P0> void(): MethodDescriptor = void(TypeDescriptor.of<P0>())

        /**
         * Builds a 2-parameter `void` (`V`) [MethodDescriptor] from reified parameter types.
         */
        @JvmName("void2")
        public inline fun <reified P0, reified P1> void(): MethodDescriptor =
            void(TypeDescriptor.of<P0>(), TypeDescriptor.of<P1>())

        /**
         * Builds a 3-parameter `void` (`V`) [MethodDescriptor] from reified parameter types.
         */
        @JvmName("void3")
        public inline fun <reified P0, reified P1, reified P2> void(): MethodDescriptor =
            void(TypeDescriptor.of<P0>(), TypeDescriptor.of<P1>(), TypeDescriptor.of<P2>())

        /**
         * Builds a 4-parameter `void` (`V`) [MethodDescriptor] from reified parameter types.
         */
        @JvmName("void4")
        public inline fun <reified P0, reified P1, reified P2, reified P3> void(): MethodDescriptor =
            void(TypeDescriptor.of<P0>(), TypeDescriptor.of<P1>(), TypeDescriptor.of<P2>(), TypeDescriptor.of<P3>())

        /**
         * Converts an ASM method [Type] (`Type.METHOD`) into a [MethodDescriptor].
         */
        public fun of(asmMethodType: Type): MethodDescriptor {
            require(asmMethodType.sort == Type.METHOD) {
                "ASM Type '${asmMethodType.descriptor}' is not a method descriptor."
            }
            return MethodDescriptor(asmMethodType.descriptor)
        }
    }
}

/**
 * Converts this ASM method [Type] (`Type.METHOD`) into a [MethodDescriptor].
 */
public fun Type.toMethodDescriptor(): MethodDescriptor = MethodDescriptor.of(this)

private fun requireParam(param: TypeDescriptor): String {
    require(!param.isVoid) { "Method parameter cannot have void ('V') type." }
    return param.value
}

private fun isValidMethodDescriptor(desc: String): Boolean {
    var valid = desc.length >= 2 && desc[0] == '('
    var index = 1
    while (valid && index < desc.length && desc[index] != ')') {
        val next = parseNextTypeDescriptor(desc, index, allowVoid = false)
        if (next <= index) {
            valid = false
        } else {
            index = next
        }
    }
    return valid && index < desc.length && desc[index] == ')' &&
        parseNextTypeDescriptor(desc, index + 1, allowVoid = true) == desc.length
}
