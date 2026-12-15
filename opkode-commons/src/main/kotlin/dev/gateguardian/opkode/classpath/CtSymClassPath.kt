package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Collections
import java.util.zip.ZipFile

private const val SIG_SUFFIX: String = ".sig"
private const val MODULE_INFO_SIG: String = "module-info.sig"
private const val MIN_CT_SYM_RELEASE: Int = 7
private const val MAX_CT_SYM_RELEASE: Int = 35
private const val DECIMAL_RADIX: Int = 10

@Suppress("TooGenericExceptionCaught")
internal fun openJdkReleaseClassPath(
    targetVersion: ClassVersion,
    jdkHome: Path?,
): ClassPath {
    val release = targetVersion.javaRelease
    val releaseChar = encodeCtSymReleaseChar(release)
    val rawHome = jdkHome ?: Paths.get(System.getProperty("java.home"))
    val effectiveHome = resolveEffectiveJdkHome(rawHome) ?: rawHome.toAbsolutePath().normalize()
    val ctSymFile = effectiveHome.resolve("lib/ct.sym")
    require(Files.isRegularFile(ctSymFile)) {
        "Historical JDK symbol archive 'lib/ct.sym' not found under '$effectiveHome'."
    }
    val zipFile = ZipFile(ctSymFile.toFile())
    val index =
        try {
            buildCtSymIndex(zipFile, releaseChar)
        } catch (ex: Throwable) {
            closeAllSuppressing(listOf(zipFile), ex)
            throw ex
        }
    if (index.isEmpty()) {
        zipFile.close()
        if (jdkHome == null && release == ClassVersion.currentRuntime().javaRelease) {
            return openJdkHomeClassPath(effectiveHome)
        }
        throw IllegalArgumentException(
            "Symbol archive '$ctSymFile' does not contain signatures for $targetVersion.",
        )
    }
    return CtSymClassPath(zipFile, index)
}

private fun encodeCtSymReleaseChar(release: Int): Char {
    require(release in MIN_CT_SYM_RELEASE..MAX_CT_SYM_RELEASE) {
        "ct.sym release must be in $MIN_CT_SYM_RELEASE..$MAX_CT_SYM_RELEASE, got $release."
    }
    return if (release < DECIMAL_RADIX) {
        ('0'.code + release).toChar()
    } else {
        ('A'.code + (release - DECIMAL_RADIX)).toChar()
    }
}

private fun buildCtSymIndex(
    zipFile: ZipFile,
    releaseChar: Char,
): Map<InternalName, String> {
    val modularLayout = detectModularCtSym(zipFile)
    val index = LinkedHashMap<InternalName, String>()
    val entries = zipFile.entries()
    while (entries.hasMoreElements()) {
        val entry = entries.nextElement()
        val entryName = entry.name
        if (!entry.isDirectory && entryName.endsWith(SIG_SUFFIX)) {
            extractCtSymInternalName(entryName, releaseChar, modularLayout)?.let { internal ->
                index[internal] = entryName
            }
        }
    }
    return index
}

private fun detectModularCtSym(zipFile: ZipFile): Boolean {
    val entries = zipFile.entries()
    while (entries.hasMoreElements()) {
        val name = entries.nextElement().name
        if (name.endsWith("/$MODULE_INFO_SIG")) {
            val firstSlash = name.indexOf('/')
            val secondSlash = if (firstSlash > 0) name.indexOf('/', firstSlash + 1) else -1
            if (secondSlash > firstSlash + 1 && name.indexOf('/', secondSlash + 1) == -1) {
                return true
            }
        }
    }
    return false
}

private fun extractCtSymInternalName(
    entryName: String,
    releaseChar: Char,
    modularLayout: Boolean,
): InternalName? {
    val firstSlash = entryName.indexOf('/')
    val prefix = if (firstSlash > 0) entryName.substring(0, firstSlash) else ""
    var result: InternalName? = null
    if (prefix.isNotEmpty() && isCtSymVersionPrefix(prefix) && releaseChar in prefix) {
        val classStart =
            if (modularLayout) {
                val secondSlash = entryName.indexOf('/', firstSlash + 1)
                if (secondSlash > firstSlash + 1) secondSlash + 1 else -1
            } else {
                firstSlash + 1
            }
        if (classStart > 0) {
            val relative = entryName.substring(classStart)
            if (relative != MODULE_INFO_SIG && !relative.endsWith("/$MODULE_INFO_SIG")) {
                val rawInternal = relative.substring(0, relative.length - SIG_SUFFIX.length)
                if (rawInternal.isNotEmpty()) {
                    result = InternalName(rawInternal)
                }
            }
        }
    }
    return result
}

private fun isCtSymVersionPrefix(prefix: String): Boolean {
    for (ch in prefix) {
        if (ch !in '0'..'9' && ch !in 'A'..'Z') {
            return false
        }
    }
    return true
}

private class CtSymClassPath(
    private val zipFile: ZipFile,
    private val index: Map<InternalName, String>,
) : ClassPath {
    private val entrySet: Set<InternalName> = Collections.unmodifiableSet(index.keys)

    override fun readBytes(name: InternalName): ByteArray? =
        if (name.isArray) {
            null
        } else {
            index[name]?.let { entryName -> readZipEntryBytes(zipFile, zipFile.getEntry(entryName)) }
        }

    override fun entries(): Set<InternalName> = entrySet

    override fun close() {
        zipFile.close()
    }
}
