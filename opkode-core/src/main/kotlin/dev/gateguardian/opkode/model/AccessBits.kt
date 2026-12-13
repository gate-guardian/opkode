@file:JvmName("AccessBits")

package dev.gateguardian.opkode.model

import org.objectweb.asm.Opcodes

internal const val VISIBILITY_MASK: Int =
    Opcodes.ACC_PUBLIC or Opcodes.ACC_PRIVATE or Opcodes.ACC_PROTECTED

/**
 * JVM `ACC_*` flag names keyed by bit mask, shared by all access-flag wrappers.
 *
 * Several entries intentionally alias the same bit (for example `SUPER`, `SYNCHRONIZED`,
 * `OPEN`, and `TRANSITIVE` are all `0x0020`); each wrapper selects the names valid for its
 * JVMS location.
 */
internal enum class AccessFlag(
    val bit: Int,
) {
    PUBLIC(Opcodes.ACC_PUBLIC),
    PRIVATE(Opcodes.ACC_PRIVATE),
    PROTECTED(Opcodes.ACC_PROTECTED),
    STATIC(Opcodes.ACC_STATIC),
    FINAL(Opcodes.ACC_FINAL),
    SUPER(Opcodes.ACC_SUPER),
    SYNCHRONIZED(Opcodes.ACC_SYNCHRONIZED),
    OPEN(Opcodes.ACC_OPEN),
    TRANSITIVE(Opcodes.ACC_TRANSITIVE),
    VOLATILE(Opcodes.ACC_VOLATILE),
    BRIDGE(Opcodes.ACC_BRIDGE),
    STATIC_PHASE(Opcodes.ACC_STATIC_PHASE),
    TRANSIENT(Opcodes.ACC_TRANSIENT),
    VARARGS(Opcodes.ACC_VARARGS),
    NATIVE(Opcodes.ACC_NATIVE),
    INTERFACE(Opcodes.ACC_INTERFACE),
    ABSTRACT(Opcodes.ACC_ABSTRACT),
    STRICT(Opcodes.ACC_STRICT),
    SYNTHETIC(Opcodes.ACC_SYNTHETIC),
    ANNOTATION(Opcodes.ACC_ANNOTATION),
    ENUM(Opcodes.ACC_ENUM),
    MANDATED(Opcodes.ACC_MANDATED),
    MODULE(Opcodes.ACC_MODULE),
    RECORD(Opcodes.ACC_RECORD),
    DEPRECATED(Opcodes.ACC_DEPRECATED),
}

internal fun formatAccessFlags(
    typeName: String,
    raw: Int,
    flags: List<AccessFlag>,
): String =
    buildString {
        append(typeName).append("(0x").append(raw.toFlagHex())
        var remaining = raw
        for (flag in flags) {
            if (remaining == 0) {
                break
            }
            if (remaining.hasAll(flag.bit)) {
                append(if (remaining == raw) " = " else " | ").append(flag.name)
                remaining = remaining and flag.bit.inv()
            }
        }
        if (remaining != 0) {
            append(if (remaining == raw) " = 0x" else " | 0x").append(remaining.toFlagHex())
        } else if (raw == 0) {
            append(" = NONE")
        }
        append(')')
    }

private fun Int.toFlagHex(): String = "%04X".format(this)

internal fun Int.hasAll(mask: Int): Boolean = (this and mask) == mask

internal fun Int.hasAny(mask: Int): Boolean = (this and mask) != 0

internal fun Int.hasNone(mask: Int): Boolean = (this and mask) == 0

/**
 * JVM visibility derived from the `ACC_PUBLIC`/`ACC_PRIVATE`/`ACC_PROTECTED` bits; absence of all
 * three means [PackagePrivate].
 */
public enum class AccessVisibility {
    Public,
    Protected,
    Private,
    PackagePrivate,
}
