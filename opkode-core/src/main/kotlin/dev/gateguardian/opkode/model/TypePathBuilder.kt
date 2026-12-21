@file:OptIn(ExperimentalContracts::class)
@file:JvmName("TypePaths")

package dev.gateguardian.opkode.model

import dev.gateguardian.opkode.BytecodeDsl
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.TypePath

/**
 * DSL builder for a JVMS `type_path` (§4.7.20.2) locating a type annotation inside a composite type (generic arguments,
 * array dimensions, inner classes, wildcards).
 */
@BytecodeDsl
public class TypePathBuilder internal constructor() {
    private val path = StringBuilder()

    /** Steps into the [index]-th type argument (`Map<K, @A V>` → `argument(1)`). */
    public fun argument(index: Int) {
        require(index in 0..UByte.MAX_VALUE.toInt()) {
            "Type path argument index out of u1 range, got $index"
        }
        path.append(index).append(';')
    }

    /** Steps into an array's element type (`String @A []`). */
    public fun arrayElement() {
        path.append('[')
    }

    /** Steps into an inner class type (`Outer.@A Inner`). */
    public fun innerType() {
        path.append('.')
    }

    /** Steps into a wildcard bound (`List<? extends @A X>`). */
    public fun wildcardBound() {
        path.append('*')
    }

    internal fun build(): TypePath? = if (path.isEmpty()) null else TypePath.fromString(path.toString())
}

/**
 * Builds an ASM [TypePath] locating a type annotation inside a composite type; an empty block yields `null` (the
 * annotation sits at the outermost type).
 */
public fun typePath(block: TypePathBuilder.() -> Unit): TypePath? {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return TypePathBuilder().apply(block).build()
}
