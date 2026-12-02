package dev.gateguardian.opkode.core

import org.objectweb.asm.Opcodes

private const val MAJOR_MASK: Int = 0xFFFF
private const val MINOR_SHIFT: Int = 16
private const val PREVIEW_MINOR: Int = 0xFFFF
private const val MIN_MAJOR_VERSION: Int = 45
private const val JAVA_MAJOR_OFFSET: Int = 44

/**
 * Zero-overhead wrapper around a JVM classfile `(minor, major)` version word (JVMS §4.1).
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
        val javaRelease = major - JAVA_MAJOR_OFFSET
        val label = if (major >= Opcodes.V1_5) "Java $javaRelease" else "major=$major"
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
        private const val MAJOR_V22: Int = 66
        private const val MAJOR_V23: Int = 67
        private const val MAJOR_V24: Int = 68
        private const val MAJOR_V25: Int = 69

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
        public val Java22: ClassVersion = ClassVersion(MAJOR_V22)
        public val Java23: ClassVersion = ClassVersion(MAJOR_V23)
        public val Java24: ClassVersion = ClassVersion(MAJOR_V24)
        public val Java25: ClassVersion = ClassVersion(MAJOR_V25)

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
    }
}
