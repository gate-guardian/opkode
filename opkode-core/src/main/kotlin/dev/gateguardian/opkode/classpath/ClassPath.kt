@file:JvmName("ClassPaths")

package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import java.io.Closeable
import java.nio.file.Files
import java.nio.file.Path

/**
 * Resource-owning [ClassFileSource] representing a classfile container (directory, JAR / MRJAR,
 * `.jmod`, `jrt:/` runtime image, JDK home, or `ct.sym` release stub archive) with entry enumeration.
 */
public interface ClassPath :
    ClassFileSource,
    Closeable {
    /**
     * Returns all class [InternalName]s exposed by this container (excluding `module-info` and
     * internal metadata entries).
     */
    public fun entries(): Set<InternalName>

    /**
     * Chains this container with [fallback], querying [fallback] on misses and closing both on [close].
     */
    public operator fun plus(fallback: ClassPath): ClassPath = combineClassPaths(this, fallback)

    override fun close()

    public companion object {
        /**
         * An empty [ClassPath] resolving nothing and owning no resources.
         */
        public val Empty: ClassPath = EmptyClassPath

        /**
         * Opens a directory-backed [ClassPath] rooted at [root].
         */
        public fun ofDirectory(root: Path): ClassPath = DirectoryClassPath(root)

        /**
         * Opens a JAR or ZIP [ClassPath] at [path], honoring Multi-Release JAR (JEP 238) overrides
         * up to [targetVersion] (defaults to [ClassVersion.currentRuntime]).
         */
        public fun ofJar(
            path: Path,
            targetVersion: ClassVersion = ClassVersion.currentRuntime(),
        ): ClassPath = JarClassPath(path, targetVersion)

        /**
         * Opens a `.jmod` archive [ClassPath] at [path] (reading from `classes/`).
         */
        public fun ofJmod(path: Path): ClassPath = JmodClassPath(path)

        /**
         * Opens a non-closing [ClassPath] over the running JVM's `jrt:/` runtime image (Java 9+).
         */
        public fun ofJrt(): ClassPath = openCurrentJrtClassPath()

        /**
         * Opens a [ClassPath] over an external or current JDK home directory [jdkHome], supporting
         * both Java 9+ modular images (`lib/modules` + `lib/jrt-fs.jar`) and Java 8 (`jre/lib/rt.jar`).
         */
        public fun ofJdkHome(jdkHome: Path): ClassPath = openJdkHomeClassPath(jdkHome)

        /**
         * Opens historical JDK platform stubs for [targetVersion] from `lib/ct.sym` under [jdkHome]
         * (defaults to `java.home`).
         */
        public fun ofJdkRelease(
            targetVersion: ClassVersion,
            jdkHome: Path? = null,
        ): ClassPath = openJdkReleaseClassPath(targetVersion, jdkHome)

        /**
         * Opens and combines [paths] in order, auto-detecting directories, JAR/ZIP archives
         * (with MRJAR [targetVersion]), `.jmod` files, and JDK home directories.
         */
        public fun of(
            vararg paths: Path,
            targetVersion: ClassVersion = ClassVersion.currentRuntime(),
        ): ClassPath = of(paths.asList(), targetVersion)

        /**
         * Opens and combines [paths] in order, auto-detecting directories, JAR/ZIP archives
         * (with MRJAR [targetVersion]), `.jmod` files, and JDK home directories.
         */
        @Suppress("TooGenericExceptionCaught")
        public fun of(
            paths: Iterable<Path>,
            targetVersion: ClassVersion = ClassVersion.currentRuntime(),
        ): ClassPath {
            val pathList = paths.toList()
            if (pathList.isEmpty()) {
                return Empty
            }
            val opened = ArrayList<ClassPath>(pathList.size)
            try {
                for (path in pathList) {
                    opened.add(openDetectedClassPath(path, targetVersion))
                }
            } catch (ex: Throwable) {
                closeAllSuppressing(opened, ex)
                throw ex
            }
            return if (opened.size == 1) {
                opened[0]
            } else {
                CompositeClassPath(opened.toTypedArray())
            }
        }
    }
}

private fun openDetectedClassPath(
    path: Path,
    targetVersion: ClassVersion,
): ClassPath {
    val normalized = path.toAbsolutePath().normalize()
    if (Files.isDirectory(normalized)) {
        return if (isJdkHomeDirectory(normalized)) {
            ClassPath.ofJdkHome(normalized)
        } else {
            ClassPath.ofDirectory(normalized)
        }
    }
    require(Files.isRegularFile(normalized)) {
        "ClassPath entry does not exist or is neither a directory nor a regular file: '$normalized'"
    }
    val fileName =
        normalized.fileName
            ?.toString()
            ?.lowercase()
            .orEmpty()
    return when {
        fileName.endsWith(".jmod") -> ClassPath.ofJmod(normalized)
        fileName.endsWith(".jar") || fileName.endsWith(".zip") -> ClassPath.ofJar(normalized, targetVersion)
        else -> throw IllegalArgumentException("Unsupported ClassPath archive extension for '$normalized'.")
    }
}

private object EmptyClassPath : ClassPath {
    override fun readBytes(name: InternalName): ByteArray? = null

    override fun entries(): Set<InternalName> = emptySet()

    @Suppress("EmptyFunctionBlock")
    override fun close() {}
}

internal class CompositeClassPath(
    private val delegates: Array<ClassPath>,
) : ClassPath {
    override fun readBytes(name: InternalName): ByteArray? {
        for (delegate in delegates) {
            val resolved = delegate.readBytes(name)
            if (resolved != null) {
                return resolved
            }
        }
        return null
    }

    override fun entries(): Set<InternalName> {
        val result = LinkedHashSet<InternalName>()
        for (delegate in delegates) {
            result.addAll(delegate.entries())
        }
        return java.util.Collections.unmodifiableSet(result)
    }

    @Suppress("TooGenericExceptionCaught")
    override fun close() {
        var failure: Throwable? = null
        for (delegate in delegates) {
            try {
                delegate.close()
            } catch (ex: Throwable) {
                if (failure == null) {
                    failure = ex
                } else {
                    failure.addSuppressed(ex)
                }
            }
        }
        if (failure != null) {
            throw failure
        }
    }

    fun appendInto(target: MutableList<ClassPath>) {
        for (delegate in delegates) {
            target.add(delegate)
        }
    }
}

private fun combineClassPaths(
    primary: ClassPath,
    fallback: ClassPath,
): ClassPath =
    when {
        primary === EmptyClassPath -> {
            fallback
        }

        fallback === EmptyClassPath -> {
            primary
        }

        else -> {
            val parts = ArrayList<ClassPath>()
            appendClassPath(primary, parts)
            appendClassPath(fallback, parts)
            CompositeClassPath(parts.toTypedArray())
        }
    }

private fun appendClassPath(
    classPath: ClassPath,
    target: MutableList<ClassPath>,
) {
    if (classPath is CompositeClassPath) {
        classPath.appendInto(target)
    } else {
        target.add(classPath)
    }
}

@Suppress("TooGenericExceptionCaught")
internal fun closeAllSuppressing(
    paths: List<Closeable>,
    primary: Throwable,
) {
    for (item in paths) {
        try {
            item.close()
        } catch (suppressed: Throwable) {
            primary.addSuppressed(suppressed)
        }
    }
}
