@file:JvmName("ClassWriteOptionsKt")

package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.emit.BytecodeDsl
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.cached
import org.objectweb.asm.ClassWriter
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Immutable writer and hierarchy configuration for class emission and serialization.
 */
public class ClassWriteOptions private constructor(
    public val flags: Int,
    public val resolver: ClassHierarchyResolver,
    public val lenientHierarchy: Boolean,
) {
    /**
     * Returns a modified copy of these options configured via [block].
     */
    @OptIn(ExperimentalContracts::class)
    public fun copy(block: Builder.() -> Unit): ClassWriteOptions {
        contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
        return Builder(flags, resolver, lenientHierarchy).apply(block).build()
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is ClassWriteOptions &&
                    flags == other.flags &&
                    resolver == other.resolver &&
                    lenientHierarchy == other.lenientHierarchy
            )

    override fun hashCode(): Int {
        var result = flags
        result = 31 * result + resolver.hashCode()
        result = 31 * result + lenientHierarchy.hashCode()
        return result
    }

    override fun toString(): String =
        "ClassWriteOptions(flags=$flags, resolver=$resolver, lenientHierarchy=$lenientHierarchy)"

    /**
     * Mutable DSL builder for constructing [ClassWriteOptions].
     */
    @BytecodeDsl
    public class Builder internal constructor(
        public var flags: Int = ClassWriter.COMPUTE_FRAMES,
        public var resolver: ClassHierarchyResolver = defaultResolver(),
        public var lenientHierarchy: Boolean = false,
    ) {
        /** Configures automatic computation of both max stack/locals and Java 6+ stack map frames. */
        public fun computeFrames() {
            flags = ClassWriter.COMPUTE_FRAMES
        }

        /** Configures automatic computation of max stack/locals only (`ClassWriter.COMPUTE_MAXS`). */
        public fun computeMaxs() {
            flags = ClassWriter.COMPUTE_MAXS
        }

        /** Disables automatic ASM frame and max computation (`flags = 0`). */
        public fun manualFrames() {
            flags = 0
        }

        internal fun build(): ClassWriteOptions = ClassWriteOptions(flags, resolver, lenientHierarchy)
    }

    public companion object {
        private fun defaultResolver(): ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached()

        /**
         * Default [ClassWriteOptions] using `ClassWriter.COMPUTE_FRAMES`, a cached classloader
         * resolver, and strict hierarchy resolution.
         */
        public val Default: ClassWriteOptions =
            ClassWriteOptions(
                flags = ClassWriter.COMPUTE_FRAMES,
                resolver = defaultResolver(),
                lenientHierarchy = false,
            )
    }
}

/**
 * Builds a [ClassWriteOptions] instance via DSL configuration.
 */
@OptIn(ExperimentalContracts::class)
public fun ClassWriteOptions(block: ClassWriteOptions.Builder.() -> Unit): ClassWriteOptions {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassWriteOptions.Builder().apply(block).build()
}
