package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

private const val MAJOR_MASK: Int = 0xFFFF
private const val MINOR_SHIFT: Int = 16
private const val PREVIEW_MINOR: Int = 0xFFFF
private const val MIN_MAJOR_VERSION: Int = 45
private const val JAVA_MAJOR_OFFSET: Int = 44
private const val DEFAULT_RUNTIME_RELEASE: Int = 8

/**
 * Typed wrapper around a JVM classfile `(minor, major)` version word (JVMS §4.1).
 */
@JvmInline
public value class ClassVersion(
    public val raw: Int,
) : Comparable<ClassVersion> {
    init {
        val majorVersion = raw and MAJOR_MASK
        require(majorVersion >= MIN_MAJOR_VERSION) {
            "Classfile major version must be >= $MIN_MAJOR_VERSION (Java 1.1), got $majorVersion (raw $raw)."
        }
    }

    /**
     * Classfile major version (`raw and 0xFFFF`, e.g. `52` for Java 8, `61` for Java 17).
     */
    public val major: Int
        get() = raw and MAJOR_MASK

    /**
     * Classfile minor version (`raw ushr 16`, or `0xFFFF` when preview features are enabled).
     */
    public val minor: Int
        get() = raw ushr MINOR_SHIFT

    /**
     * Whether preview features are enabled (`minor == 0xFFFF`).
     */
    public val isPreview: Boolean
        get() = minor == PREVIEW_MINOR

    /**
     * Java release number (`major - 44`, e.g. `17` for Java 17, `1` for Java 1.1).
     */
    public val javaRelease: Int
        get() = major - JAVA_MAJOR_OFFSET

    /**
     * Returns this classfile version with the preview minor marker (`0xFFFF`) enabled.
     */
    public fun withPreview(): ClassVersion = ClassVersion(major or (PREVIEW_MINOR shl MINOR_SHIFT))

    /**
     * Returns this classfile version with minor version `0` (preview disabled).
     */
    public fun withoutPreview(): ClassVersion = ClassVersion(major)

    override fun compareTo(other: ClassVersion): Int {
        val majorCmp = major.compareTo(other.major)
        return if (majorCmp != 0) majorCmp else minor.compareTo(other.minor)
    }

    override fun toString(): String {
        val label = if (major >= Opcodes.V1_5) "Java $javaRelease" else "Java 1.$javaRelease"
        return if (isPreview) {
            "$label (preview, raw=0x${raw.toUInt().toString(
                HEX_RADIX,
            )})"
        } else {
            "$label (v$major.$minor)"
        }
    }

    public companion object {
        private const val HEX_RADIX: Int = 16

        public val Java5: ClassVersion = ClassVersion(Opcodes.V1_5)
        public val Java6: ClassVersion = ClassVersion(Opcodes.V1_6)
        public val Java7: ClassVersion = ClassVersion(Opcodes.V1_7)
        public val Java8: ClassVersion = ClassVersion(Opcodes.V1_8)
        public val Java9: ClassVersion = ClassVersion(Opcodes.V9)
        public val Java10: ClassVersion = ClassVersion(Opcodes.V10)
        public val Java11: ClassVersion = ClassVersion(Opcodes.V11)
        public val Java12: ClassVersion = ClassVersion(Opcodes.V12)
        public val Java13: ClassVersion = ClassVersion(Opcodes.V13)
        public val Java14: ClassVersion = ClassVersion(Opcodes.V14)
        public val Java15: ClassVersion = ClassVersion(Opcodes.V15)
        public val Java16: ClassVersion = ClassVersion(Opcodes.V16)
        public val Java17: ClassVersion = ClassVersion(Opcodes.V17)
        public val Java18: ClassVersion = ClassVersion(Opcodes.V18)
        public val Java19: ClassVersion = ClassVersion(Opcodes.V19)
        public val Java20: ClassVersion = ClassVersion(Opcodes.V20)
        public val Java21: ClassVersion = ClassVersion(Opcodes.V21)
        public val Java22: ClassVersion = ClassVersion(Opcodes.V22)
        public val Java23: ClassVersion = ClassVersion(Opcodes.V23)
        public val Java24: ClassVersion = ClassVersion(Opcodes.V24)
        public val Java25: ClassVersion = ClassVersion(Opcodes.V25)
        public val Java26: ClassVersion = ClassVersion(Opcodes.V26)
        public val Java27: ClassVersion = ClassVersion(Opcodes.V27)
        public val Java28: ClassVersion = ClassVersion(Opcodes.V28)

        /**
         * Creates a [ClassVersion] from [major] and optional [minor] version components.
         */
        public fun of(
            major: Int,
            minor: Int = 0,
        ): ClassVersion {
            require(major in MIN_MAJOR_VERSION..MAJOR_MASK) {
                "Classfile major version must be in $MIN_MAJOR_VERSION..$MAJOR_MASK, got $major."
            }
            require(minor in 0..MAJOR_MASK) {
                "Classfile minor version must be in 0..$MAJOR_MASK, got $minor."
            }
            return ClassVersion(major or (minor shl MINOR_SHIFT))
        }

        /**
         * Creates a [ClassVersion] for the given Java release (`ofJava(21)` → major `65`).
         */
        public fun ofJava(release: Int): ClassVersion {
            require(release >= 1) { "Java release must be >= 1, got $release." }
            return ClassVersion(release + JAVA_MAJOR_OFFSET)
        }

        /**
         * Returns the [ClassVersion] corresponding to the running JVM specification release
         * (e.g., [Java8] on Java 8, [Java25] on Java 25).
         */
        public fun currentRuntime(): ClassVersion {
            val rawVersion =
                System.getProperty("java.specification.version")
                    ?: System.getProperty("java.version")
            return ofJava(parseJavaRelease(rawVersion))
        }
    }
}

internal fun parseJavaRelease(versionString: String?): Int {
    val trimmed = versionString?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_RUNTIME_RELEASE
    val start = if (trimmed.startsWith("1.")) 2 else 0
    var end = start
    while (end < trimmed.length && trimmed[end] in '0'..'9') {
        end++
    }
    val parsed = if (end > start) trimmed.substring(start, end).toIntOrNull() else null
    return if (parsed != null && parsed >= 1) parsed else DEFAULT_RUNTIME_RELEASE
}
