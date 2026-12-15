@file:JvmName("Frames")

package dev.gateguardian.opkode

import org.objectweb.asm.Opcodes

private const val MAX_CHOP_LOCALS: Int = 3

/**
 * Emits a `full_frame` (`F_FULL`) stack-map frame with explicit [locals] and [stack]
 * (JVMS §4.7.4). For use with `ClassWriteOptions.Manual`.
 */
public fun CodeEmitter.frame(
    locals: List<FrameValue>,
    stack: List<FrameValue> = emptyList(),
) {
    mv.visitFrame(
        Opcodes.F_FULL,
        locals.size,
        locals.toAsmArray(),
        stack.size,
        stack.toAsmArray(),
    )
}

/**
 * Emits an `append_frame` (`F_APPEND`) declaring [locals] as newly-pushed local types.
 */
public fun CodeEmitter.appendFrame(locals: List<FrameValue>) {
    mv.visitFrame(Opcodes.F_APPEND, locals.size, locals.toAsmArray(), 0, null)
}

/**
 * Emits a `chop_frame` (`F_CHOP`) dropping the last [count] locals.
 */
public fun CodeEmitter.chopFrame(count: Int) {
    require(count in 1..MAX_CHOP_LOCALS) { "F_CHOP frame count must be 1..$MAX_CHOP_LOCALS, got $count." }
    mv.visitFrame(Opcodes.F_CHOP, count, null, 0, null)
}

/**
 * Emits a `same_frame` (`F_SAME`) — locals unchanged, empty stack.
 */
public fun CodeEmitter.sameFrame() {
    mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null)
}

/**
 * Emits a `same_locals_1_stack_item_frame` (`F_SAME1`) — locals unchanged, single [stack] entry.
 */
public fun CodeEmitter.sameFrame(stack: FrameValue) {
    mv.visitFrame(Opcodes.F_SAME1, 0, null, 1, arrayOf(stack.toAsm()))
}

private fun List<FrameValue>.toAsmArray(): Array<Any> = Array(size) { this[it].toAsm() }
