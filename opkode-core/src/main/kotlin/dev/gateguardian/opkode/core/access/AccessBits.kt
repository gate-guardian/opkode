@file:JvmName("AccessBits")

package dev.gateguardian.opkode.core.access

import org.objectweb.asm.Opcodes

internal const val VISIBILITY_MASK: Int =
    Opcodes.ACC_PUBLIC or Opcodes.ACC_PRIVATE or Opcodes.ACC_PROTECTED

internal fun formatAccessFlags(
    typeName: String,
    raw: Int,
    flagNames: List<Pair<Int, String>>,
): String {
    if (raw == 0) {
        return "$typeName(NONE)"
    }
    var remaining = raw
    val parts = ArrayList<String>()
    for ((bit, name) in flagNames) {
        if ((remaining and bit) == bit) {
            parts.add(name)
            remaining = remaining and bit.inv()
        }
    }
    if (remaining != 0) {
        parts.add("0x${remaining.toUInt().toString(HEX_RADIX)}")
    }
    return "$typeName(${parts.joinToString(" | ")})"
}

private const val HEX_RADIX: Int = 16

@Suppress("NOTHING_TO_INLINE")
internal inline fun Int.hasAll(mask: Int): Boolean = (this and mask) == mask

@Suppress("NOTHING_TO_INLINE")
internal inline fun Int.hasAny(mask: Int): Boolean = (this and mask) != 0

@Suppress("NOTHING_TO_INLINE")
internal inline fun Int.hasNone(mask: Int): Boolean = (this and mask) == 0
