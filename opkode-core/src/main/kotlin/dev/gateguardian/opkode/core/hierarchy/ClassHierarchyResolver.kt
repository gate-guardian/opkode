@file:JvmName("ClassHierarchyResolvers")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.core.hierarchy

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import java.io.InputStream
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

/**
 * Thrown when strict hierarchy resolution encounters a class missing from the [ClassHierarchyResolver].
 */
public class UnresolvedClassException(
    public val className: InternalName,
    message: String = "Unable to resolve class header for '${className.value}'",
) : RuntimeException(message)

/**
 * Non-reflective lookup interface for resolving JVM class supertypes and interfaces from
 * classfile headers, avoiding `Class.forName` and static initializer side effects.
 */
public fun interface ClassHierarchyResolver {
    /**
     * Resolves the [ClassHeader] for [name], or returns `null` if unknown.
     */
    public fun resolve(name: InternalName): ClassHeader?

    /**
     * Operator alias for [resolve].
     */
    public operator fun get(name: InternalName): ClassHeader? = resolve(name)

    public companion object {
        /**
         * Creates an in-memory [ClassHierarchyResolver] backed by the given [headers].
         */
        public fun fromHeaders(headers: Iterable<ClassHeader>): ClassHierarchyResolver {
            val map = headers.associateBy { it.name }
            return ClassHierarchyResolver { name -> map[name] }
        }

        /**
         * Creates an in-memory [ClassHierarchyResolver] backed by the given [headers].
         */
        public fun fromHeaders(vararg headers: ClassHeader): ClassHierarchyResolver = fromHeaders(headers.asList())

        /**
         * Creates a lazy [ClassHierarchyResolver] parsing classfile headers on demand from [bytecodes].
         */
        public fun fromBytes(bytecodes: Map<InternalName, ByteArray>): ClassHierarchyResolver {
            val snapshot = bytecodes.toMap()
            return ClassHierarchyResolver { name -> snapshot[name]?.let(ClassHeader::fromBytes) }
        }

        /**
         * Creates an in-memory [ClassHierarchyResolver] parsing classfile headers from [bytecodes].
         */
        public fun fromBytes(bytecodes: Iterable<ByteArray>): ClassHierarchyResolver =
            fromHeaders(bytecodes.map(ClassHeader::fromBytes))

        /**
         * Creates a lazy [ClassHierarchyResolver] parsing classfile headers from bytes supplied by [provider].
         */
        public fun ofBytes(provider: (InternalName) -> ByteArray?): ClassHierarchyResolver =
            ClassHierarchyResolver { name ->
                if (name.isArray) null else provider(name)?.let(ClassHeader::fromBytes)
            }

        /**
         * Creates a lazy [ClassHierarchyResolver] parsing classfile headers from streams supplied by [opener]
         * (closing each stream after reading).
         */
        public fun ofStream(opener: (InternalName) -> InputStream?): ClassHierarchyResolver =
            ClassHierarchyResolver { name ->
                if (name.isArray) {
                    null
                } else {
                    opener(name)?.use { stream -> ClassHeader.fromBytes(stream.readBytes()) }
                }
            }

        /**
         * Creates a [ClassHierarchyResolver] reading `.class` resources from [loader] (falling back
         * to the system [ClassLoader]) without loading or initializing the target classes.
         */
        public fun ofClassLoader(
            loader: ClassLoader? = ClassHierarchyResolver::class.java.classLoader,
        ): ClassHierarchyResolver =
            ClassHierarchyResolver { name ->
                if (name.isArray) {
                    null
                } else {
                    val resourcePath = "${name.value}.class"
                    val stream =
                        loader?.getResourceAsStream(resourcePath)
                            ?: ClassLoader.getSystemResourceAsStream(resourcePath)
                    stream?.use { ClassHeader.fromBytes(it.readBytes()) }
                }
            }
    }
}

/**
 * Chains this resolver with [fallback], querying [fallback] whenever this resolver returns `null`.
 */
public operator fun ClassHierarchyResolver.plus(fallback: ClassHierarchyResolver): ClassHierarchyResolver =
    ClassHierarchyResolver { name -> resolve(name) ?: fallback.resolve(name) }

/**
 * Wraps this resolver in a thread-safe cache storing resolved [ClassHeader] instances.
 */
private val MISSING_CLASS_HEADER: Any = Any()

public fun ClassHierarchyResolver.cached(): ClassHierarchyResolver {
    val cache = ConcurrentHashMap<InternalName, Any>()
    return ClassHierarchyResolver { name ->
        val entry =
            cache[name] ?: run {
                val resolved = resolve(name) ?: MISSING_CLASS_HEADER
                cache.putIfAbsent(name, resolved) ?: resolved
            }
        entry as? ClassHeader
    }
}

/**
 * Returns `true` if a value of type [candidate] can be assigned to [target] according to the
 * hierarchy visible to this resolver (including array covariance and `Cloneable`/`Serializable`).
 */
public fun ClassHierarchyResolver.isAssignableFrom(
    target: InternalName,
    candidate: InternalName,
    lenient: Boolean = false,
): Boolean {
    val fastResult = checkTrivialAssignability(target, candidate)
    return when {
        fastResult != null -> fastResult
        target.isArray && candidate.isArray -> isArrayAssignableFrom(target, candidate, lenient)
        target.isArray -> false
        candidate.isArray -> target == InternalName.Cloneable || target == InternalName.Serializable
        else -> walkSuperHierarchy(target, candidate, lenient)
    }
}

/**
 * Computes the most specific common superclass (or array supertype) of [type1] and [type2]
 * for JVM stack-map frame merging.
 */
public fun ClassHierarchyResolver.commonSuperClass(
    type1: InternalName,
    type2: InternalName,
    lenient: Boolean = false,
): InternalName =
    when {
        type1 == type2 -> type1
        type1 == InternalName.Object || type2 == InternalName.Object -> InternalName.Object
        type1.isArray && type2.isArray -> commonArraySuperClass(type1, type2, lenient)
        isAssignableFrom(type1, type2, lenient) -> type1
        isAssignableFrom(type2, type1, lenient) -> type2
        type1.isArray || type2.isArray -> InternalName.Object
        else -> findCommonClassAncestor(type1, type2, lenient)
    }

/**
 * Returns the ordered superclass chain of [name] (from immediate superclass up to `java/lang/Object`),
 * excluding [name] itself. Returns an empty list for `java/lang/Object`, arrays, or interfaces.
 */
public fun ClassHierarchyResolver.superClassChain(
    name: InternalName,
    lenient: Boolean = false,
): List<InternalName> {
    val initial = if (name == InternalName.Object || name.isArray) null else resolveOrThrow(name, lenient)
    if (initial == null || initial.isInterface) {
        return emptyList()
    }
    val chain = ArrayList<InternalName>()
    val visited = HashSet<InternalName>()
    visited.add(name)
    var current = initial.superName
    while (current != null && visited.add(current)) {
        chain.add(current)
        current =
            if (current == InternalName.Object) {
                null
            } else {
                resolveOrThrow(current, lenient)?.superName
            }
    }
    return chain
}

/**
 * Returns all interfaces directly or transitively implemented/extended by [name].
 */
public fun ClassHierarchyResolver.allInterfaces(
    name: InternalName,
    lenient: Boolean = false,
): Set<InternalName> {
    if (name.isArray) {
        return setOf(InternalName.Cloneable, InternalName.Serializable)
    }
    val result = LinkedHashSet<InternalName>()
    val visitedClasses = HashSet<InternalName>()
    val queue = ArrayDeque<InternalName>()
    queue.add(name)
    visitedClasses.add(name)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        val header = resolveOrThrow(current, lenient) ?: continue
        val superName = header.superName
        if (superName != null && superName != InternalName.Object && visitedClasses.add(superName)) {
            queue.add(superName)
        }
        for (iface in header.interfaces) {
            result.add(iface)
            if (visitedClasses.add(iface)) {
                queue.add(iface)
            }
        }
    }
    return result
}

/**
 * Returns all direct and transitive supertypes (superclasses and interfaces) of [name].
 */
public fun ClassHierarchyResolver.superTypes(
    name: InternalName,
    lenient: Boolean = false,
): Set<InternalName> {
    val result = LinkedHashSet<InternalName>()
    result.addAll(superClassChain(name, lenient))
    result.addAll(allInterfaces(name, lenient))
    return result
}

/**
 * Resolves the [ClassHeader] for reified type [T], or returns `null` if unknown.
 */
public inline fun <reified T : Any> ClassHierarchyResolver.resolve(): ClassHeader? = resolve(InternalName.of<T>())

/**
 * Returns the ordered superclass chain of reified type [T].
 */
public inline fun <reified T : Any> ClassHierarchyResolver.superClassChain(
    lenient: Boolean = false,
): List<InternalName> = superClassChain(InternalName.of<T>(), lenient)

/**
 * Returns all interfaces directly or transitively implemented/extended by reified type [T].
 */
public inline fun <reified T : Any> ClassHierarchyResolver.allInterfaces(lenient: Boolean = false): Set<InternalName> =
    allInterfaces(InternalName.of<T>(), lenient)

/**
 * Returns all direct and transitive supertypes of reified type [T].
 */
public inline fun <reified T : Any> ClassHierarchyResolver.superTypes(lenient: Boolean = false): Set<InternalName> =
    superTypes(InternalName.of<T>(), lenient)

private fun checkTrivialAssignability(
    target: InternalName,
    candidate: InternalName,
): Boolean? =
    when {
        target == candidate || target == InternalName.Object -> true
        candidate == InternalName.Object -> false
        else -> null
    }

private fun ClassHierarchyResolver.isArrayAssignableFrom(
    target: InternalName,
    candidate: InternalName,
    lenient: Boolean,
): Boolean {
    val targetComp = TypeDescriptor(target.value).componentType()
    val candComp = TypeDescriptor(candidate.value).componentType()
    return if (targetComp.isReference && candComp.isReference) {
        isAssignableFrom(targetComp.toInternalName(), candComp.toInternalName(), lenient)
    } else {
        targetComp == candComp
    }
}

private fun ClassHierarchyResolver.walkSuperHierarchy(
    target: InternalName,
    candidate: InternalName,
    lenient: Boolean,
): Boolean {
    val targetHeader = resolve(target)
    if (targetHeader != null && !targetHeader.isInterface) {
        return walkSuperClassChain(target, candidate, lenient)
    }
    val visited = HashSet<InternalName>()
    val queue = ArrayDeque<InternalName>()
    queue.add(candidate)
    visited.add(candidate)
    var matched = false
    while (!matched && queue.isNotEmpty()) {
        val current = queue.removeFirst()
        val header = resolveOrThrow(current, lenient)
        if (header != null) {
            matched = enqueueSupertypes(header, target, visited, queue)
        }
    }
    return matched
}

private fun ClassHierarchyResolver.walkSuperClassChain(
    target: InternalName,
    candidate: InternalName,
    lenient: Boolean,
): Boolean {
    val visited = HashSet<InternalName>()
    var current: InternalName? = candidate
    var matched = false
    while (!matched && shouldVisitSuper(current, visited)) {
        val superName = resolveOrThrow(current!!, lenient)?.superName
        matched = superName == target
        current = if (!matched && superName != InternalName.Object) superName else null
    }
    return matched
}

private fun enqueueSupertypes(
    header: ClassHeader,
    target: InternalName,
    visited: MutableSet<InternalName>,
    queue: ArrayDeque<InternalName>,
): Boolean {
    val superName = header.superName
    val found = superName == target || target in header.interfaces
    if (!found) {
        if (superName != null && superName != InternalName.Object && visited.add(superName)) {
            queue.add(superName)
        }
        for (iface in header.interfaces) {
            if (visited.add(iface)) {
                queue.add(iface)
            }
        }
    }
    return found
}

private fun ClassHierarchyResolver.commonArraySuperClass(
    type1: InternalName,
    type2: InternalName,
    lenient: Boolean,
): InternalName {
    val comp1 = TypeDescriptor(type1.value).componentType()
    val comp2 = TypeDescriptor(type2.value).componentType()
    return if (comp1.isReference && comp2.isReference) {
        val commonElem = commonSuperClass(comp1.toInternalName(), comp2.toInternalName(), lenient)
        commonElem.toTypeDescriptor().arrayOf(1).toInternalName()
    } else {
        InternalName.Object
    }
}

private fun ClassHierarchyResolver.findCommonClassAncestor(
    type1: InternalName,
    type2: InternalName,
    lenient: Boolean,
): InternalName {
    val header1 = resolveOrThrow(type1, lenient)
    val header2 = resolveOrThrow(type2, lenient)
    if (!areConcreteClasses(header1, header2)) {
        return InternalName.Object
    }
    val ancestors1 = collectSuperClassChain(header1, lenient)
    return findFirstAncestorInSet(header2, ancestors1, lenient)
}

private fun ClassHierarchyResolver.collectSuperClassChain(
    header: ClassHeader?,
    lenient: Boolean,
): Set<InternalName> {
    val ancestors = HashSet<InternalName>()
    var current = header?.superName
    while (shouldVisitSuper(current, ancestors)) {
        current = resolveOrThrow(current!!, lenient)?.superName
    }
    return ancestors
}

private fun ClassHierarchyResolver.findFirstAncestorInSet(
    header: ClassHeader?,
    ancestors: Set<InternalName>,
    lenient: Boolean,
): InternalName {
    val visited = HashSet<InternalName>()
    var current = header?.superName
    var result = InternalName.Object
    var found = false
    while (!found && shouldVisitSuper(current, visited)) {
        val candidate = current!!
        if (candidate in ancestors) {
            result = candidate
            found = true
        } else {
            current = resolveOrThrow(candidate, lenient)?.superName
        }
    }
    return result
}

private fun areConcreteClasses(
    header1: ClassHeader?,
    header2: ClassHeader?,
): Boolean = header1 != null && header2 != null && !header1.isInterface && !header2.isInterface

private fun shouldVisitSuper(
    current: InternalName?,
    visited: MutableSet<InternalName>,
): Boolean = current != null && current != InternalName.Object && visited.add(current)

private fun ClassHierarchyResolver.resolveOrThrow(
    name: InternalName,
    lenient: Boolean,
): ClassHeader? =
    resolve(name) ?: if (lenient) {
        null
    } else {
        throw UnresolvedClassException(name)
    }
