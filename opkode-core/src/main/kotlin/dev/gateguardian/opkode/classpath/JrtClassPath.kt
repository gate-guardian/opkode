package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import java.io.Closeable
import java.net.URI
import java.net.URLClassLoader
import java.nio.file.FileSystem
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.ProviderNotFoundException
import java.util.Collections

private const val JRT_URI: String = "jrt:/"
private const val CLASS_SUFFIX: String = ".class"

internal fun isJdkHomeDirectory(path: Path): Boolean = resolveEffectiveJdkHome(path) != null

internal fun resolveEffectiveJdkHome(rawHome: Path): Path? {
    val normalized = rawHome.toAbsolutePath().normalize()
    if (!Files.isDirectory(normalized)) {
        return null
    }
    return when {
        hasJdkLayout(normalized) -> normalized
        hasJdkLayout(normalized.resolve("Contents/Home")) -> normalized.resolve("Contents/Home")
        else -> null
    }
}

private fun hasJdkLayout(home: Path): Boolean =
    Files.isRegularFile(home.resolve("lib/modules")) ||
        Files.isRegularFile(home.resolve("jre/lib/rt.jar")) ||
        Files.isRegularFile(home.resolve("lib/rt.jar"))

internal fun openCurrentJrtClassPath(): ClassPath {
    val fs =
        try {
            FileSystems.getFileSystem(URI.create(JRT_URI))
        } catch (ex: ProviderNotFoundException) {
            throw UnsupportedOperationException("jrt:/ runtime filesystem requires Java 9 or later.", ex)
        }
    return JrtClassPath(fs = fs, ownsFileSystem = false, ownedClassLoader = null)
}

internal fun openJdkHomeClassPath(jdkHome: Path): ClassPath {
    val effectiveHome =
        resolveEffectiveJdkHome(jdkHome)
            ?: throw IllegalArgumentException(
                "Directory '$jdkHome' does not contain a recognized JDK layout (lib/modules or lib/rt.jar)."
            )
    if (Files.isRegularFile(effectiveHome.resolve("lib/modules"))) {
        return openModularJdkHome(effectiveHome)
    }
    return openLegacyJdk8Home(effectiveHome)
}

@Suppress("TooGenericExceptionCaught")
private fun openModularJdkHome(effectiveHome: Path): ClassPath {
    val currentHome = Paths.get(System.getProperty("java.home")).toAbsolutePath().normalize()
    if (sameRealPath(effectiveHome, currentHome)) {
        return openCurrentJrtClassPath()
    }
    val jrtFsJar = effectiveHome.resolve("lib/jrt-fs.jar")
    require(Files.isRegularFile(jrtFsJar)) {
        "Modular JDK at '$effectiveHome' is missing 'lib/jrt-fs.jar'"
    }
    val loader = URLClassLoader(arrayOf(jrtFsJar.toUri().toURL()), null)
    val fs =
        try {
            FileSystems.newFileSystem(
                URI.create(JRT_URI),
                mapOf("java.home" to effectiveHome.toString()),
                loader,
            )
        } catch (ex: Throwable) {
            closeAllSuppressing(listOf(loader), ex)
            throw ex
        }
    return JrtClassPath(fs = fs, ownsFileSystem = true, ownedClassLoader = loader)
}

private fun sameRealPath(
    first: Path,
    second: Path,
): Boolean =
    try {
        first.toRealPath() == second.toRealPath()
    } catch (_: Throwable) {
        first == second
    }

private fun openLegacyJdk8Home(effectiveHome: Path): ClassPath {
    val jreRt = effectiveHome.resolve("jre/lib/rt.jar")
    val libDir = if (Files.isRegularFile(jreRt)) effectiveHome.resolve("jre/lib") else effectiveHome.resolve("lib")
    val jars = ArrayList<Path>()
    val rtJar = libDir.resolve("rt.jar")
    if (Files.isRegularFile(rtJar)) {
        jars.add(rtJar)
    }
    Files.list(libDir).use { stream ->
        val extraJars = ArrayList<Path>()
        val iterator = stream.iterator()
        while (iterator.hasNext()) {
            val candidate = iterator.next()
            if (
                Files.isRegularFile(candidate) &&
                    candidate.fileName.toString().endsWith(".jar", ignoreCase = true) &&
                    candidate != rtJar
            ) {
                extraJars.add(candidate)
            }
        }
        extraJars.sortBy { it.fileName.toString() }
        jars.addAll(extraJars)
    }
    return ClassPath.of(jars, targetVersion = ClassVersion.Java8)
}

private class JrtClassPath(
    private val fs: FileSystem,
    private val ownsFileSystem: Boolean,
    private val ownedClassLoader: Closeable?,
) : ClassPath {
    private val cachedEntries: Set<InternalName> by
        lazy(LazyThreadSafetyMode.PUBLICATION) {
            collectJrtEntries(fs)
        }

    override fun readBytes(name: InternalName): ByteArray? =
        when {
            name.isArray -> null
            name.packageName.isNotEmpty() -> readViaPackageIndex(name.packageName, name)
            else -> readFromAllModules(name)
        }

    private fun readViaPackageIndex(
        pkgName: String,
        name: InternalName,
    ): ByteArray? {
        val pkgDir = fs.getPath("/packages", pkgName)
        var bytes: ByteArray? = null
        if (Files.isDirectory(pkgDir)) {
            val relative = "${name.value}$CLASS_SUFFIX"
            Files.list(pkgDir).use { stream ->
                val iterator = stream.iterator()
                while (bytes == null && iterator.hasNext()) {
                    val moduleName = iterator.next().fileName.toString()
                    val candidate = fs.getPath("/modules", moduleName, relative)
                    if (Files.isRegularFile(candidate)) {
                        bytes = Files.readAllBytes(candidate)
                    }
                }
            }
        }
        return bytes
    }

    private fun readFromAllModules(name: InternalName): ByteArray? {
        val modulesDir = fs.getPath("/modules")
        var bytes: ByteArray? = null
        if (Files.isDirectory(modulesDir)) {
            val relative = "${name.value}$CLASS_SUFFIX"
            Files.list(modulesDir).use { stream ->
                val iterator = stream.iterator()
                while (bytes == null && iterator.hasNext()) {
                    val candidate = iterator.next().resolve(relative)
                    if (Files.isRegularFile(candidate)) {
                        bytes = Files.readAllBytes(candidate)
                    }
                }
            }
        }
        return bytes
    }

    override fun entries(): Set<InternalName> = cachedEntries

    @Suppress("TooGenericExceptionCaught")
    override fun close() {
        var failure: Throwable? = null
        if (ownsFileSystem) {
            try {
                fs.close()
            } catch (ex: Throwable) {
                failure = ex
            }
        }
        if (ownedClassLoader != null) {
            try {
                ownedClassLoader.close()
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
}

private fun collectJrtEntries(fs: FileSystem): Set<InternalName> {
    val modulesDir = fs.getPath("/modules")
    if (!Files.isDirectory(modulesDir)) {
        return emptySet()
    }
    val result = LinkedHashSet<InternalName>()
    Files.list(modulesDir).use { modStream ->
        val modIter = modStream.iterator()
        while (modIter.hasNext()) {
            val moduleRoot = modIter.next()
            if (Files.isDirectory(moduleRoot)) {
                collectModuleEntries(moduleRoot, result)
            }
        }
    }
    return Collections.unmodifiableSet(result)
}

private fun collectModuleEntries(
    moduleRoot: Path,
    target: MutableSet<InternalName>,
) {
    Files.walk(moduleRoot).use { stream ->
        val iter = stream.iterator()
        while (iter.hasNext()) {
            val candidate = iter.next()
            if (Files.isRegularFile(candidate)) {
                val relative = moduleRoot.relativize(candidate).toString().replace('\\', '/')
                classFilePathToInternalName(relative)?.let(target::add)
            }
        }
    }
}
