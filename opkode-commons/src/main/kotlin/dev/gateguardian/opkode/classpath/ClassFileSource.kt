@file:JvmName("ClassFileSources")

package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.util.zip.ZipFile

/**
 * Pure read-only lookup SPI for locating raw `.class` bytes (or `.sig` stubs) by JVM [InternalName].
 *
 * Non-owning sources such as [ClassLoader] lookups or in-memory providers implement this directly;
 * resource-owning containers implement [ClassPath] (which extends `ClassFileSource` and [java.io.Closeable]).
 */
public fun interface ClassFileSource {
    /**
     * Reads the raw classfile bytes for [name], or returns `null` if absent.
     */
    public fun readBytes(name: InternalName): ByteArray?

    /**
     * Opens an [InputStream] for [name], or returns `null` if absent.
     */
    public fun openStream(name: InternalName): InputStream? = readBytes(name)?.let(::ByteArrayInputStream)

    /**
     * Chains this source with [fallback], querying [fallback] whenever this source returns `null`.
     */
    public operator fun plus(fallback: ClassFileSource): ClassFileSource = combineSources(this, fallback)

    public companion object {
        /**
         * A [ClassFileSource] that resolves nothing (always returns `null`).
         */
        public val Empty: ClassFileSource = EmptyClassFileSource

        /**
         * Creates an in-memory [ClassFileSource] backed by a defensive snapshot of [bytecodes].
         */
        public fun ofBytes(bytecodes: Map<InternalName, ByteArray>): ClassFileSource {
            if (bytecodes.isEmpty()) {
                return Empty
            }
            val snapshot = bytecodes.toMap()
            return ClassFileSource { name ->
                if (name.isArray) null else snapshot[name]?.copyOf()
            }
        }

        /**
         * Creates a lazy [ClassFileSource] backed by [provider].
         */
        public fun ofBytes(provider: (InternalName) -> ByteArray?): ClassFileSource =
            ClassFileSource { name ->
                if (name.isArray) null else provider(name)
            }

        /**
         * Creates a lazy [ClassFileSource] reading bytes from streams supplied by [opener]
         * (closing each stream after reading).
         */
        public fun ofStream(opener: (InternalName) -> InputStream?): ClassFileSource =
            ClassFileSource { name ->
                if (name.isArray) {
                    null
                } else {
                    opener(name)?.use { it.readBytes() }
                }
            }

        /**
         * Creates a [ClassFileSource] reading `.class` resources from [loader] (falling back
         * to the system [ClassLoader]) without loading or initializing the target classes.
         *
         * By default, captures [Thread.currentThread]`.contextClassLoader` at construction time
         * (falling back to opkode's [ClassLoader] when the context loader is `null`). Passing `null`
         * explicitly restricts lookups to system resources only.
         */
        public fun ofClassLoader(
            loader: ClassLoader? =
                Thread.currentThread().contextClassLoader ?: ClassFileSource::class.java.classLoader,
        ): ClassFileSource =
            ClassFileSource { name ->
                if (name.isArray) {
                    null
                } else {
                    val resourcePath = "${name.value}.class"
                    val stream =
                        loader?.getResourceAsStream(resourcePath)
                            ?: ClassLoader.getSystemResourceAsStream(resourcePath)
                    stream?.use { it.readBytes() }
                }
            }

        /**
         * Creates a lazy [ClassFileSource] reading `.class` files from directory [root].
         */
        public fun ofDirectory(root: Path): ClassFileSource {
            val normalizedRoot = root.toAbsolutePath().normalize()
            return ClassFileSource { name ->
                if (name.isArray) {
                    null
                } else {
                    val classFile = normalizedRoot.resolve("${name.value}.class").normalize()
                    if (!classFile.startsWith(normalizedRoot) || !Files.isRegularFile(classFile)) {
                        null
                    } else {
                        try {
                            Files.readAllBytes(classFile)
                        } catch (_: NoSuchFileException) {
                            null
                        }
                    }
                }
            }
        }

        /**
         * Creates a lazy non-owning [ClassFileSource] reading `.class` entries from [zipFile]
         * (supporting Multi-Release JARs up to [targetVersion]). The caller retains lifecycle
         * ownership of [zipFile].
         */
        public fun ofZipFile(
            zipFile: ZipFile,
            targetVersion: ClassVersion = ClassVersion.currentRuntime(),
        ): ClassFileSource = ZipFileClassFileSource(zipFile, targetVersion)
    }
}

private object EmptyClassFileSource : ClassFileSource {
    override fun readBytes(name: InternalName): ByteArray? = null
}

private class CompositeClassFileSource(
    private val delegates: Array<ClassFileSource>,
) : ClassFileSource {
    override fun readBytes(name: InternalName): ByteArray? {
        for (delegate in delegates) {
            val resolved = delegate.readBytes(name)
            if (resolved != null) {
                return resolved
            }
        }
        return null
    }

    fun appendInto(target: MutableList<ClassFileSource>) {
        for (delegate in delegates) {
            target.add(delegate)
        }
    }
}

private fun combineSources(
    primary: ClassFileSource,
    fallback: ClassFileSource,
): ClassFileSource =
    when {
        primary === EmptyClassFileSource -> {
            fallback
        }

        fallback === EmptyClassFileSource -> {
            primary
        }

        else -> {
            val parts = ArrayList<ClassFileSource>()
            appendSource(primary, parts)
            appendSource(fallback, parts)
            CompositeClassFileSource(parts.toTypedArray())
        }
    }

private fun appendSource(
    source: ClassFileSource,
    target: MutableList<ClassFileSource>,
) {
    if (source is CompositeClassFileSource) {
        source.appendInto(target)
    } else {
        target.add(source)
    }
}
