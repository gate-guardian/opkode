package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.model.InternalName
import java.util.concurrent.ConcurrentHashMap

private val MISSING_ENTRY: Any = Any()
private const val LRU_INITIAL_CAPACITY: Int = 16
private const val LRU_LOAD_FACTOR: Float = 0.75f

/**
 * Pluggable cache strategy for [ClassHierarchyResolver.cached].
 *
 * Implementations decide concurrency, eviction, and whether `null` (miss) results are cached.
 */
public fun interface HierarchyCache {
    /**
     * Returns the cached [ClassInfo] for [name], or computes it via [loader].
     */
    public fun getOrPut(
        name: InternalName,
        loader: (InternalName) -> ClassInfo?,
    ): ClassInfo?

    public companion object {
        /**
         * Creates an unbounded thread-safe [HierarchyCache] backed by a [ConcurrentHashMap] that
         * caches both hits and misses.
         */
        public fun unbounded(): HierarchyCache = UnboundedHierarchyCache()

        /**
         * Creates a thread-safe bounded LRU [HierarchyCache] retaining at most [maxEntries] entries
         * (including cached misses). Does not hold internal locks while invoking `loader`.
         */
        public fun lru(maxEntries: Int): HierarchyCache {
            require(maxEntries > 0) { "LRU cache maxEntries must be > 0, got $maxEntries." }
            return LruHierarchyCache(maxEntries)
        }
    }
}

private class UnboundedHierarchyCache : HierarchyCache {
    private val cache = ConcurrentHashMap<InternalName, Any>()

    override fun getOrPut(
        name: InternalName,
        loader: (InternalName) -> ClassInfo?,
    ): ClassInfo? {
        val existing = cache[name]
        if (existing != null) {
            return existing as? ClassInfo
        }
        val computed = loader(name) ?: MISSING_ENTRY
        val entry = cache.putIfAbsent(name, computed) ?: computed
        return entry as? ClassInfo
    }
}

private class LruHierarchyCache(
    private val maxEntries: Int,
) : HierarchyCache {
    private val lock = Any()
    private val cache =
        object : LinkedHashMap<InternalName, Any>(LRU_INITIAL_CAPACITY, LRU_LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<InternalName, Any>?): Boolean =
                size > maxEntries
        }

    override fun getOrPut(
        name: InternalName,
        loader: (InternalName) -> ClassInfo?,
    ): ClassInfo? {
        val hit = synchronized(lock) { cache[name] }
        if (hit != null) {
            return hit as? ClassInfo
        }
        val loaded = loader(name)
        val sentinel = loaded ?: MISSING_ENTRY
        val winner =
            synchronized(lock) {
                val raced = cache[name]
                if (raced != null) {
                    raced
                } else {
                    cache[name] = sentinel
                    sentinel
                }
            }
        return winner as? ClassInfo
    }
}
