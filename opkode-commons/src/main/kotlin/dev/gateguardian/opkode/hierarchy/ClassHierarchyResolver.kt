@file:JvmName("ClassHierarchyResolvers")

package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.classpath.ClassFileSource
import dev.gateguardian.opkode.model.InternalName
import java.io.IOException
import java.io.InputStream
import java.lang.invoke.MethodHandles
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * Low-level SPI resolving JVM [ClassInfo] metadata by [InternalName].
 *
 * Carries all source construction and combinator logic (`+`, [withSelf], [map], [cached]);
 * wrap into a [ClassHierarchy] via [toHierarchy] (or [ClassHierarchy.of]) to run subtype
 * and common-superclass queries.
 */
@Suppress("TooManyFunctions")
public fun interface ClassHierarchyResolver {
    /**
     * Resolves the [ClassInfo] for [name], or returns `null` if unknown.
     *
     * Throws [BadClassFileException] if a backing source locates malformed or unreadable bytes.
     */
    public fun resolve(name: InternalName): ClassInfo?

    /**
     * Operator alias for [resolve].
     */
    public operator fun get(name: InternalName): ClassInfo? = resolve(name)

    /**
     * Chains this resolver with [fallback], querying [fallback] whenever this resolver returns `null`.
     */
    public operator fun plus(fallback: ClassHierarchyResolver): ClassHierarchyResolver =
        combineResolvers(this, fallback)

    /**
     * Returns a resolver answering [info] for [ClassInfo.name] before delegating to this resolver.
     */
    public fun withSelf(info: ClassInfo): ClassHierarchyResolver =
        if (this === EmptyClassHierarchyResolver) {
            SingleClassHierarchyResolver(info)
        } else {
            SelfOverrideClassHierarchyResolver(info, this)
        }

    /**
     * Transforms each resolved [ClassInfo] using [transform] (returning `null` to omit a class).
     */
    public fun map(transform: (ClassInfo) -> ClassInfo?): ClassHierarchyResolver =
        ClassHierarchyResolver { name -> resolve(name)?.let(transform) }

    /**
     * Wraps this resolver in an unbounded thread-safe cache storing resolved [ClassInfo] instances
     * and misses.
     */
    public fun cached(): ClassHierarchyResolver =
        if (this === EmptyClassHierarchyResolver || this is CachedClassHierarchyResolver) {
            this
        } else {
            CachedClassHierarchyResolver(this, HierarchyCache.unbounded())
        }

    /**
     * Wraps this resolver in a thread-safe bounded LRU cache retaining at most [maxEntries] entries.
     */
    public fun cached(maxEntries: Int): ClassHierarchyResolver =
        if (this === EmptyClassHierarchyResolver) {
            this
        } else {
            CachedClassHierarchyResolver(this, HierarchyCache.lru(maxEntries))
        }

    /**
     * Wraps this resolver with a custom [cache] strategy.
     */
    public fun cached(cache: HierarchyCache): ClassHierarchyResolver =
        if (this === EmptyClassHierarchyResolver) {
            this
        } else {
            CachedClassHierarchyResolver(this, cache)
        }

    /**
     * Builds a [ClassHierarchy] query facade backed by this resolver.
     */
    public fun toHierarchy(lenient: Boolean = false): ClassHierarchy =
        ClassHierarchy.of(this).let { hierarchy -> if (lenient) hierarchy.lenient() else hierarchy }

    public companion object {
        /**
         * A [ClassHierarchyResolver] that resolves nothing (always returns `null`).
         */
        public val Empty: ClassHierarchyResolver = EmptyClassHierarchyResolver

        /**
         * Default cached [ClassHierarchyResolver] reading `.class` resources from opkode's [ClassLoader].
         */
        public val Default: ClassHierarchyResolver =
            ofClassLoader(ClassHierarchyResolver::class.java.classLoader).cached()

        /**
         * Creates an in-memory [ClassHierarchyResolver] backed by [infos].
         */
        public fun of(infos: Iterable<ClassInfo>): ClassHierarchyResolver {
            val map = infos.associateBy { it.name }
            return when (map.size) {
                0 -> Empty
                1 -> SingleClassHierarchyResolver(map.values.first())
                else -> ClassHierarchyResolver { name -> if (name.isArray) null else map[name] }
            }
        }

        /**
         * Creates an in-memory [ClassHierarchyResolver] backed by [infos].
         */
        public fun of(vararg infos: ClassInfo): ClassHierarchyResolver =
            when (infos.size) {
                0 -> Empty
                1 -> SingleClassHierarchyResolver(infos[0])
                else -> of(infos.asList())
            }

        /**
         * Creates an in-memory [ClassHierarchyResolver] backed by a defensive snapshot of [infos].
         *
         * Each map key must match its value's [ClassInfo.name].
         */
        public fun of(infos: Map<InternalName, ClassInfo>): ClassHierarchyResolver {
            if (infos.isEmpty()) {
                return Empty
            }
            val snapshot = LinkedHashMap<InternalName, ClassInfo>(infos.size)
            for ((key, info) in infos) {
                require(key == info.name) {
                    "Map key '${key.value}' does not match ClassInfo.name '${info.name.value}'."
                }
                snapshot[key] = info
            }
            return if (snapshot.size == 1) {
                SingleClassHierarchyResolver(snapshot.values.first())
            } else {
                ClassHierarchyResolver { name -> if (name.isArray) null else snapshot[name] }
            }
        }

        /**
         * Declarative constructor inspired by `java.lang.classfile.ClassHierarchyResolver.of`:
         * builds lightweight [ClassInfo] entries from [interfaces] and class-to-superclass
         * [superClasses] without classfile bytes.
         */
        public fun of(
            interfaces: Collection<InternalName>,
            superClasses: Map<InternalName, InternalName>,
        ): ClassHierarchyResolver {
            if (interfaces.isEmpty() && superClasses.isEmpty()) {
                return Empty
            }
            val map = LinkedHashMap<InternalName, ClassInfo>(interfaces.size + superClasses.size)
            for (iface in interfaces) {
                iface.requireClassName("Interface name")
                map[iface] = ClassInfo.ofInterface(iface)
            }
            for ((subClass, superClass) in superClasses) {
                subClass.requireClassName("Class name")
                superClass.requireClassName("Superclass name")
                require(!map.containsKey(subClass)) {
                    "Type '${subClass.value}' cannot appear in both interfaces and superClasses."
                }
                map[subClass] = ClassInfo.ofClass(subClass, superName = superClass)
            }
            return if (map.size == 1) {
                SingleClassHierarchyResolver(map.values.first())
            } else {
                ClassHierarchyResolver { name -> if (name.isArray) null else map[name] }
            }
        }

        /**
         * Adapts a [ClassFileSource] into a header-parsing [ClassHierarchyResolver], wrapping
         * I/O or malformed classfile failures into [BadClassFileException].
         */
        public fun ofSource(
            source: ClassFileSource,
            description: String? = null,
        ): ClassHierarchyResolver =
            ClassHierarchyResolver { name ->
                if (name.isArray) {
                    null
                } else {
                    readFromSource(source, name, description)
                }
            }

        /**
         * Creates an in-memory [ClassHierarchyResolver] parsing classfile headers from [bytecodes].
         */
        public fun ofBytes(bytecodes: Iterable<ByteArray>): ClassHierarchyResolver =
            of(bytecodes.map(ClassInfo::ofBytes))

        /**
         * Creates an in-memory [ClassHierarchyResolver] parsing classfile headers from [bytecodes].
         */
        public fun ofBytes(vararg bytecodes: ByteArray): ClassHierarchyResolver =
            if (bytecodes.isEmpty()) Empty else of(bytecodes.map(ClassInfo::ofBytes))

        /**
         * Creates a lazy [ClassHierarchyResolver] parsing classfile headers on demand from [bytecodes].
         */
        public fun ofBytes(bytecodes: Map<InternalName, ByteArray>): ClassHierarchyResolver =
            if (bytecodes.isEmpty()) Empty else ofSource(ClassFileSource.ofBytes(bytecodes))

        /**
         * Creates a lazy [ClassHierarchyResolver] parsing classfile headers from bytes supplied by [provider].
         */
        public fun ofBytes(provider: (InternalName) -> ByteArray?): ClassHierarchyResolver =
            ofSource(ClassFileSource.ofBytes(provider))

        /**
         * Creates a lazy [ClassHierarchyResolver] parsing classfile headers from streams supplied by [opener]
         * (closing each stream after reading).
         */
        public fun ofStream(opener: (InternalName) -> InputStream?): ClassHierarchyResolver =
            ofSource(ClassFileSource.ofStream(opener))

        /**
         * Creates a [ClassHierarchyResolver] reading `.class` resources via [ClassFileSource.ofClassLoader]
         * without loading or initializing the target classes.
         */
        public fun ofClassLoader(
            loader: ClassLoader? =
                Thread.currentThread().contextClassLoader ?: ClassHierarchyResolver::class.java.classLoader,
        ): ClassHierarchyResolver = ofSource(ClassFileSource.ofClassLoader(loader), "ClassLoader")

        /**
         * Creates a reflective [ClassHierarchyResolver] using `Class.forName(name, false, loader)`
         * so classes are resolved without triggering `<clinit>` static initializers.
         *
         * Useful for dynamically defined or proxy classes that have no `.class` resource stream.
         */
        public fun ofClassLoading(
            loader: ClassLoader? =
                Thread.currentThread().contextClassLoader ?: ClassHierarchyResolver::class.java.classLoader,
        ): ClassHierarchyResolver =
            ClassHierarchyResolver { name ->
                if (name.isArray) {
                    null
                } else {
                    loadClassForHierarchy(name, loader)
                }
            }

        /**
         * Creates a reflective [ClassHierarchyResolver] resolving classes in the access context of
         * [lookup] via `MethodHandles.Lookup.findClass(String)` (Java 9+; throws
         * [UnsupportedOperationException] on Java 8).
         */
        public fun ofClassLoading(lookup: MethodHandles.Lookup): ClassHierarchyResolver {
            val findClass =
                lookupFindClassMethod
                    ?: throw UnsupportedOperationException("MethodHandles.Lookup.findClass requires Java 9 or later.")
            return ClassHierarchyResolver { name ->
                if (name.isArray) {
                    null
                } else {
                    findClassViaLookup(lookup, findClass, name)
                }
            }
        }
    }
}

/**
 * Resolves the [ClassInfo] for reified type [T], or returns `null` if unknown.
 */
public inline fun <reified T : Any> ClassHierarchyResolver.resolve(): ClassInfo? = resolve(InternalName.of<T>())

@Suppress("TooGenericExceptionCaught")
private fun readFromSource(
    source: ClassFileSource,
    name: InternalName,
    description: String?,
): ClassInfo? =
    try {
        source.readBytes(name)?.let(ClassInfo::ofBytes)
    } catch (ex: BadClassFileException) {
        throw ex
    } catch (ex: IOException) {
        throw BadClassFileException(name, sourceDescription = description, cause = ex)
    } catch (ex: IllegalArgumentException) {
        throw BadClassFileException(name, sourceDescription = description, cause = ex)
    } catch (ex: IndexOutOfBoundsException) {
        throw BadClassFileException(name, sourceDescription = description, cause = ex)
    }

private fun loadClassForHierarchy(
    name: InternalName,
    loader: ClassLoader?,
): ClassInfo? =
    try {
        val loaded = Class.forName(name.binaryName, false, loader)
        if (loaded.isPrimitive || loaded.isArray) null else ClassInfo.of(loaded)
    } catch (_: ClassNotFoundException) {
        null
    } catch (err: LinkageError) {
        throw BadClassFileException(name, sourceDescription = "ClassLoader($loader)", cause = err)
    }

@Suppress("SwallowedException")
private fun findClassViaLookup(
    lookup: MethodHandles.Lookup,
    findClass: Method,
    name: InternalName,
): ClassInfo? =
    try {
        val loaded = findClass.invoke(lookup, name.binaryName) as Class<*>
        if (loaded.isPrimitive || loaded.isArray) null else ClassInfo.of(loaded)
    } catch (ex: InvocationTargetException) {
        when (val target = ex.targetException) {
            is ClassNotFoundException, is IllegalAccessException -> null
            is LinkageError -> throw BadClassFileException(name, sourceDescription = "Lookup($lookup)", cause = target)
            else -> throw target
        }
    }

private val lookupFindClassMethod: Method? by lazy(LazyThreadSafetyMode.PUBLICATION) {
    MethodHandles.Lookup::class.java.methods.firstOrNull { method ->
        method.name == "findClass" &&
            method.parameterCount == 1 &&
            method.parameterTypes[0] == String::class.java
    }
}

private object EmptyClassHierarchyResolver : ClassHierarchyResolver {
    override fun resolve(name: InternalName): ClassInfo? = null
}

private class SingleClassHierarchyResolver(
    private val info: ClassInfo,
) : ClassHierarchyResolver {
    override fun resolve(name: InternalName): ClassInfo? = if (name == info.name) info else null
}

private class SelfOverrideClassHierarchyResolver(
    private val self: ClassInfo,
    private val delegate: ClassHierarchyResolver,
) : ClassHierarchyResolver {
    override fun resolve(name: InternalName): ClassInfo? = if (name == self.name) self else delegate.resolve(name)
}

private class CompositeClassHierarchyResolver(
    private val delegates: Array<ClassHierarchyResolver>,
) : ClassHierarchyResolver {
    override fun resolve(name: InternalName): ClassInfo? {
        for (delegate in delegates) {
            val resolved = delegate.resolve(name)
            if (resolved != null) {
                return resolved
            }
        }
        return null
    }

    fun appendInto(target: MutableList<ClassHierarchyResolver>) {
        for (delegate in delegates) {
            target.add(delegate)
        }
    }
}

private class CachedClassHierarchyResolver(
    private val delegate: ClassHierarchyResolver,
    private val cache: HierarchyCache,
) : ClassHierarchyResolver {
    override fun resolve(name: InternalName): ClassInfo? = cache.getOrPut(name, delegate::resolve)
}

private fun combineResolvers(
    primary: ClassHierarchyResolver,
    fallback: ClassHierarchyResolver,
): ClassHierarchyResolver =
    when {
        primary === EmptyClassHierarchyResolver -> {
            fallback
        }

        fallback === EmptyClassHierarchyResolver -> {
            primary
        }

        else -> {
            val parts = ArrayList<ClassHierarchyResolver>()
            appendResolver(primary, parts)
            appendResolver(fallback, parts)
            CompositeClassHierarchyResolver(parts.toTypedArray())
        }
    }

private fun appendResolver(
    resolver: ClassHierarchyResolver,
    target: MutableList<ClassHierarchyResolver>,
) {
    if (resolver is CompositeClassHierarchyResolver) {
        resolver.appendInto(target)
    } else {
        target.add(resolver)
    }
}
