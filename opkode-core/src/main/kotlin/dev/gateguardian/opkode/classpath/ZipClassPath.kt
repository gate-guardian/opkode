package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.util.Collections
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

private const val CLASS_SUFFIX: String = ".class"
private const val MODULE_INFO_CLASS: String = "module-info.class"
private const val META_INF_PREFIX: String = "META-INF/"
private const val MR_VERSIONS_PREFIX: String = "META-INF/versions/"
private const val JMOD_CLASSES_PREFIX: String = "classes/"
private const val JAVA_9_RELEASE: Int = 9

internal class ZipFileClassFileSource(
    private val zipFile: ZipFile,
    targetVersion: ClassVersion,
) : ClassFileSource {
    private val mrVersions: IntArray = collectMrVersions(zipFile, targetVersion)

    override fun readBytes(name: InternalName): ByteArray? = readJarEntry(zipFile, name, mrVersions)
}

@Suppress("TooGenericExceptionCaught")
internal class JarClassPath(
    path: Path,
    targetVersion: ClassVersion,
) : ClassPath {
    private val zipFile: ZipFile
    private val mrVersions: IntArray
    private val cachedEntries: Set<InternalName> by
        lazy(LazyThreadSafetyMode.PUBLICATION) {
            collectJarEntries(zipFile, mrVersions)
        }

    init {
        val normalized = path.toAbsolutePath().normalize()
        require(Files.isRegularFile(normalized)) {
            "JAR/ZIP archive does not exist: '$normalized'"
        }
        val opened = ZipFile(normalized.toFile())
        try {
            mrVersions = collectMrVersions(opened, targetVersion)
        } catch (ex: Throwable) {
            closeAllSuppressing(listOf(opened), ex)
            throw ex
        }
        zipFile = opened
    }

    override fun readBytes(name: InternalName): ByteArray? = readJarEntry(zipFile, name, mrVersions)

    override fun entries(): Set<InternalName> = cachedEntries

    override fun close() {
        zipFile.close()
    }
}

internal class JmodClassPath(path: Path) : ClassPath {
    private val zipFile: ZipFile
    private val cachedEntries: Set<InternalName> by
        lazy(LazyThreadSafetyMode.PUBLICATION) {
            collectJmodEntries(zipFile)
        }

    init {
        val normalized = path.toAbsolutePath().normalize()
        require(Files.isRegularFile(normalized)) {
            "JMOD archive does not exist: '$normalized'"
        }
        zipFile = ZipFile(normalized.toFile())
    }

    override fun readBytes(name: InternalName): ByteArray? {
        val entryName = if (name.isArray) null else "$JMOD_CLASSES_PREFIX${name.value}$CLASS_SUFFIX"
        return entryName?.let { readZipEntryBytes(zipFile, zipFile.getEntry(it)) }
    }

    override fun entries(): Set<InternalName> = cachedEntries

    override fun close() {
        zipFile.close()
    }
}

internal class DirectoryClassPath(root: Path) : ClassPath {
    private val normalizedRoot: Path = root.toAbsolutePath().normalize()
    private val cachedEntries: Set<InternalName> by
        lazy(LazyThreadSafetyMode.PUBLICATION) {
            collectDirectoryEntries(normalizedRoot)
        }

    init {
        require(Files.isDirectory(normalizedRoot)) {
            "Class directory does not exist: '$normalizedRoot'"
        }
    }

    override fun readBytes(name: InternalName): ByteArray? {
        var bytes: ByteArray? = null
        if (!name.isArray) {
            val classFile = normalizedRoot.resolve("${name.value}$CLASS_SUFFIX").normalize()
            if (classFile.startsWith(normalizedRoot) && Files.isRegularFile(classFile)) {
                bytes =
                    try {
                        Files.readAllBytes(classFile)
                    } catch (_: NoSuchFileException) {
                        null
                    }
            }
        }
        return bytes
    }

    override fun entries(): Set<InternalName> = cachedEntries

    @Suppress("EmptyFunctionBlock") override fun close() {}
}

private fun collectMrVersions(
    zipFile: ZipFile,
    targetVersion: ClassVersion,
): IntArray {
    val maxRelease = targetVersion.javaRelease
    if (maxRelease < JAVA_9_RELEASE || !isMultiReleaseJar(zipFile)) {
        return IntArray(0)
    }
    val versions = HashSet<Int>()
    val entries = zipFile.entries()
    while (entries.hasMoreElements()) {
        val name = entries.nextElement().name
        val version = parseMrVersionPrefix(name)
        if (version != null && version in JAVA_9_RELEASE..maxRelease) {
            versions.add(version)
        }
    }
    return versions.sortedDescending().toIntArray()
}

private fun isMultiReleaseJar(zipFile: ZipFile): Boolean {
    val manifestEntry = zipFile.getEntry("META-INF/MANIFEST.MF")
    return if (manifestEntry == null || manifestEntry.isDirectory) {
        false
    } else {
        val manifest = zipFile.getInputStream(manifestEntry).use(::Manifest)
        val flag = manifest.mainAttributes.getValue("Multi-Release")
        flag?.trim().equals("true", ignoreCase = true)
    }
}

private fun parseMrVersionPrefix(entryName: String): Int? {
    val slash =
        if (entryName.startsWith(MR_VERSIONS_PREFIX)) {
            entryName.indexOf('/', MR_VERSIONS_PREFIX.length)
        } else {
            -1
        }
    return if (slash > MR_VERSIONS_PREFIX.length) {
        entryName.substring(MR_VERSIONS_PREFIX.length, slash).toIntOrNull()
    } else {
        null
    }
}

private fun readJarEntry(
    zipFile: ZipFile,
    name: InternalName,
    mrVersions: IntArray,
): ByteArray? {
    var result: ByteArray? = null
    if (!name.isArray) {
        val suffix = "${name.value}$CLASS_SUFFIX"
        var idx = 0
        while (result == null && idx < mrVersions.size) {
            result = readZipEntryBytes(zipFile, zipFile.getEntry("$MR_VERSIONS_PREFIX${mrVersions[idx]}/$suffix"))
            idx++
        }
        if (result == null) {
            result = readZipEntryBytes(zipFile, zipFile.getEntry(suffix))
        }
    }
    return result
}

internal fun readZipEntryBytes(
    zipFile: ZipFile,
    entry: ZipEntry?,
): ByteArray? {
    if (entry == null || entry.isDirectory) {
        return null
    }
    return zipFile.getInputStream(entry).use { it.readBytes() }
}

private fun collectJarEntries(
    zipFile: ZipFile,
    mrVersions: IntArray,
): Set<InternalName> {
    val allowedMr = mrVersions.toHashSet()
    val result = LinkedHashSet<InternalName>()
    val entries = zipFile.entries()
    while (entries.hasMoreElements()) {
        val entry = entries.nextElement()
        if (!entry.isDirectory && entry.name.endsWith(CLASS_SUFFIX)) {
            extractJarInternalName(entry.name, allowedMr)?.let(result::add)
        }
    }
    return Collections.unmodifiableSet(result)
}

private fun extractJarInternalName(
    entryName: String,
    allowedMr: Set<Int>,
): InternalName? {
    val relative =
        if (entryName.startsWith(MR_VERSIONS_PREFIX)) {
            val slash = entryName.indexOf('/', MR_VERSIONS_PREFIX.length)
            val version =
                if (slash > MR_VERSIONS_PREFIX.length) {
                    entryName.substring(MR_VERSIONS_PREFIX.length, slash).toIntOrNull()
                } else {
                    null
                }
            if (version != null && version in allowedMr) {
                entryName.substring(slash + 1)
            } else {
                null
            }
        } else if (!entryName.startsWith(META_INF_PREFIX)) {
            entryName
        } else {
            null
        }
    return relative?.let(::classFilePathToInternalName)
}

private fun collectJmodEntries(zipFile: ZipFile): Set<InternalName> {
    val result = LinkedHashSet<InternalName>()
    val entries = zipFile.entries()
    while (entries.hasMoreElements()) {
        val entry = entries.nextElement()
        val name = entry.name
        if (!entry.isDirectory && name.startsWith(JMOD_CLASSES_PREFIX) && name.endsWith(CLASS_SUFFIX)) {
            val relative = name.substring(JMOD_CLASSES_PREFIX.length)
            classFilePathToInternalName(relative)?.let(result::add)
        }
    }
    return Collections.unmodifiableSet(result)
}

private fun collectDirectoryEntries(normalizedRoot: Path): Set<InternalName> {
    val result = LinkedHashSet<InternalName>()
    Files.walk(normalizedRoot).use { stream ->
        val iterator = stream.iterator()
        while (iterator.hasNext()) {
            val candidate = iterator.next()
            if (Files.isRegularFile(candidate)) {
                val relative = normalizedRoot.relativize(candidate).toString().replace('\\', '/')
                classFilePathToInternalName(relative)?.let(result::add)
            }
        }
    }
    return Collections.unmodifiableSet(result)
}

internal fun classFilePathToInternalName(relativePath: String): InternalName? {
    if (
        !relativePath.endsWith(CLASS_SUFFIX) ||
            relativePath == MODULE_INFO_CLASS ||
            relativePath.startsWith(META_INF_PREFIX)
    ) {
        return null
    }
    val raw = relativePath.substring(0, relativePath.length - CLASS_SUFFIX.length)
    return if (raw.isEmpty() || raw.endsWith("/$MODULE_INFO_CLASS".removeSuffix(CLASS_SUFFIX))) {
        null
    } else {
        InternalName(raw)
    }
}
