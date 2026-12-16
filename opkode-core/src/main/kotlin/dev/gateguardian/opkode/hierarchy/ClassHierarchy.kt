@file:JvmName("ClassHierarchies")

package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.classpath.ClassFileSource
import dev.gateguardian.opkode.model.InternalName

/**
 * High-level query facade over a [ClassHierarchyResolver] for computing JVM supertypes,
 * interface graphs, and common superclasses without loading classes into a JVM runtime.
 */
@Suppress("TooManyFunctions")
public class ClassHierarchy private constructor(
    public val resolver: ClassHierarchyResolver,
    public val isLenient: Boolean = false,
    public val skipBadClassFiles: Boolean = false,
    private val onBadClassFile: ((BadClassFileException) -> Unit)? = null,
) {
    /**
     * Resolves the [ClassInfo] for [name], or returns `null` if unknown.
     */
    public fun resolve(name: InternalName): ClassInfo? =
        try {
            resolver.resolve(name)
        } catch (ex: BadClassFileException) {
            if (skipBadClassFiles) {
                onBadClassFile?.invoke(ex)
                null
            } else {
                throw ex
            }
        }

    /**
     * Operator alias for [resolve].
     */
    public operator fun get(name: InternalName): ClassInfo? = resolve(name)

    /**
     * Resolves the [ClassInfo] for [name], or throws [UnresolvedClassException] if unknown.
     */
    public fun resolveOrThrow(name: InternalName): ClassInfo = resolve(name) ?: throw UnresolvedClassException(name)

    internal fun resolveOrNullForQuery(
        name: InternalName,
        chain: List<InternalName>,
    ): ClassInfo? {
        val resolved =
            try {
                resolver.resolve(name)
            } catch (ex: BadClassFileException) {
                if (skipBadClassFiles) {
                    onBadClassFile?.invoke(ex)
                    return null
                }
                throw ex
            }
        return resolved ?: if (isLenient) {
            null
        } else {
            throw UnresolvedClassException(name, chain)
        }
    }

    /**
     * Chains this hierarchy with [fallback], querying [fallback] whenever this hierarchy misses,
     * and preserving lenient / bad-classfile settings from either side.
     */
    public operator fun plus(fallback: ClassHierarchy): ClassHierarchy =
        when {
            this === Empty -> {
                fallback
            }

            fallback === Empty -> {
                this
            }

            else -> {
                ClassHierarchy(
                    resolver = resolver + fallback.resolver,
                    isLenient = isLenient || fallback.isLenient,
                    skipBadClassFiles = skipBadClassFiles || fallback.skipBadClassFiles,
                    onBadClassFile = combineBadClassHandlers(onBadClassFile, fallback.onBadClassFile),
                )
            }
        }

    /**
     * Returns a copy answering [info] for [ClassInfo.name] before delegating to [resolver].
     */
    public fun withSelf(info: ClassInfo): ClassHierarchy =
        ClassHierarchy(
            resolver = resolver.withSelf(info),
            isLenient = isLenient,
            skipBadClassFiles = skipBadClassFiles,
            onBadClassFile = onBadClassFile,
        )

    /**
     * Returns a lenient copy whose query methods treat missing classes as having unknown
     * supertypes instead of throwing [UnresolvedClassException].
     *
     * Does not affect [resolve], [resolveOrThrow], or [BadClassFileException] handling.
     */
    public fun lenient(): ClassHierarchy =
        if (isLenient) {
            this
        } else {
            ClassHierarchy(
                resolver = resolver,
                isLenient = true,
                skipBadClassFiles = skipBadClassFiles,
                onBadClassFile = onBadClassFile,
            )
        }

    /**
     * Returns a strict copy whose query methods throw [UnresolvedClassException] on missing classes.
     */
    public fun strict(): ClassHierarchy =
        if (!isLenient) {
            this
        } else {
            ClassHierarchy(
                resolver = resolver,
                isLenient = false,
                skipBadClassFiles = skipBadClassFiles,
                onBadClassFile = onBadClassFile,
            )
        }

    /**
     * Returns a copy that treats [BadClassFileException] during resolution as missing metadata
     * (with unknown supertypes in queries), optionally notifying [onBadClassFile].
     */
    public fun skipBadClassFiles(onBadClassFile: ((BadClassFileException) -> Unit)? = null): ClassHierarchy =
        if (skipBadClassFiles && onBadClassFile == null) {
            this
        } else {
            ClassHierarchy(
                resolver = resolver,
                isLenient = isLenient,
                skipBadClassFiles = true,
                onBadClassFile = combineBadClassHandlers(this.onBadClassFile, onBadClassFile),
            )
        }

    /**
     * Returns `true` if [subType] is a subtype of (assignable to) [superType] according to the
     * hierarchy visible here (including array covariance and `Cloneable`/`Serializable`).
     */
    public fun isSubtypeOf(
        subType: InternalName,
        superType: InternalName,
    ): Boolean = isSubtypeOfInternal(this, subType, superType)

    /**
     * Computes the most specific common superclass (or array supertype) of [type1] and [type2]
     * for JVM stack-map frame merging.
     */
    public fun commonSuperClass(
        type1: InternalName,
        type2: InternalName,
    ): InternalName = commonSuperClassInternal(this, type1, type2)

    /**
     * Returns the ordered superclass chain of [name] (from immediate superclass up to `java/lang/Object`),
     * excluding [name] itself. Returns an empty list for `java/lang/Object`, arrays, or interfaces.
     */
    public fun superclassChain(name: InternalName): List<InternalName> = superclassChainInternal(this, name)

    /**
     * Returns all interfaces directly or transitively implemented/extended by [name].
     */
    public fun allInterfaces(name: InternalName): Set<InternalName> = allInterfacesInternal(this, name)

    /**
     * Returns all direct and transitive supertypes (superclasses and interfaces) of [name].
     */
    public fun superTypes(name: InternalName): Set<InternalName> = superTypesInternal(this, name)

    public companion object {
        /**
         * A [ClassHierarchy] that resolves nothing (always returns `null`).
         */
        public val Empty: ClassHierarchy = ClassHierarchy(ClassHierarchyResolver.Empty)

        /**
         * Default cached [ClassHierarchy] reading `.class` resources from opkode's [ClassLoader].
         */
        public val Default: ClassHierarchy = ClassHierarchy(ClassHierarchyResolver.Default)

        /**
         * Wraps [resolver] in a strict [ClassHierarchy].
         */
        public fun of(resolver: ClassHierarchyResolver): ClassHierarchy =
            if (resolver === ClassHierarchyResolver.Empty) Empty else ClassHierarchy(resolver)

        /**
         * Wraps [source] in a header-parsing [ClassHierarchy].
         */
        public fun of(source: ClassFileSource): ClassHierarchy =
            if (source === ClassFileSource.Empty) Empty else of(ClassHierarchyResolver.ofSource(source))
    }
}

/**
 * Adapts this [ClassFileSource] into a header-parsing [ClassHierarchyResolver].
 */
public fun ClassFileSource.toHierarchyResolver(): ClassHierarchyResolver = ClassHierarchyResolver.ofSource(this)

/**
 * Adapts this [ClassFileSource] into a [ClassHierarchy] with optional [lenient] resolution.
 */
public fun ClassFileSource.toHierarchy(lenient: Boolean = false): ClassHierarchy =
    toHierarchyResolver().toHierarchy(lenient = lenient)

/**
 * Resolves the [ClassInfo] for reified type [T], or returns `null` if unknown.
 */
public inline fun <reified T : Any> ClassHierarchy.resolve(): ClassInfo? = resolve(InternalName.of<T>())

/**
 * Resolves the [ClassInfo] for reified type [T], or throws [UnresolvedClassException] if unknown.
 */
public inline fun <reified T : Any> ClassHierarchy.resolveOrThrow(): ClassInfo = resolveOrThrow(InternalName.of<T>())

/**
 * Returns `true` if reified type [Sub] is a subtype of (assignable to) reified type [Super].
 */
public inline fun <reified Sub : Any, reified Super : Any> ClassHierarchy.isSubtypeOf(): Boolean =
    isSubtypeOf(InternalName.of<Sub>(), InternalName.of<Super>())

/**
 * Computes the most specific common superclass of reified types [T1] and [T2].
 */
public inline fun <reified T1 : Any, reified T2 : Any> ClassHierarchy.commonSuperClass(): InternalName =
    commonSuperClass(InternalName.of<T1>(), InternalName.of<T2>())

/**
 * Returns the ordered superclass chain of reified type [T].
 */
public inline fun <reified T : Any> ClassHierarchy.superclassChain(): List<InternalName> =
    superclassChain(InternalName.of<T>())

/**
 * Returns all interfaces directly or transitively implemented/extended by reified type [T].
 */
public inline fun <reified T : Any> ClassHierarchy.allInterfaces(): Set<InternalName> =
    allInterfaces(InternalName.of<T>())

/**
 * Returns all direct and transitive supertypes of reified type [T].
 */
public inline fun <reified T : Any> ClassHierarchy.superTypes(): Set<InternalName> = superTypes(InternalName.of<T>())

private fun combineBadClassHandlers(
    first: ((BadClassFileException) -> Unit)?,
    second: ((BadClassFileException) -> Unit)?,
): ((BadClassFileException) -> Unit)? =
    when {
        first == null -> second

        second == null -> first

        first === second -> first

        else -> { ex ->
            first(ex)
            second(ex)
        }
    }
