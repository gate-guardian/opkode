@file:JvmName("Frames")

package dev.gateguardian.opkode

import org.objectweb.asm.Opcodes

private const val MAX_CHOP_LOCALS: Int = 3

/**
 * Emits a `full_frame` (`F_FULL`) stack-map frame with explicit [locals] and [stack]
 * (JVMS §4.7.4). For use with `ClassWriteOptions.manualFrames()`.
 */
public fun CodeEmitter.frame(
    locals: Array<out FrameValue>,
    stack: Array<out FrameValue>,
) {
    mv.visitFrame(
        Opcodes.F_FULL,
        locals.size,
        locals.mapToArray(),
        stack.size,
        stack.mapToArray(),
    )
}

/**
 * Emits an `append_frame` (`F_APPEND`) declaring [locals] as newly-pushed local types.
 */
public fun CodeEmitter.appendFrame(locals: List<FrameValue>) {
    mv.visitFrame(Opcodes.F_APPEND, locals.size, locals.toTypedArray().mapToArray(), 0, null)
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

/**
 * Emits an expanded `same_frame_extended`-style frame (`F_NEW`) with explicit local/stack counts.
 * Prefer [frame] — `F_NEW` exists only for pre-1.6 tooling.
 */
public fun CodeEmitter.newFrame(
    locals: Array<out FrameValue>,
    stack: Array<out FrameValue>,
) {
    mv.visitFrame(
        Opcodes.F_NEW,
        locals.size,
        locals.mapToArray(),
        stack.size,
        stack.mapToArray(),
    )
}

internal fun Array<out FrameValue>.mapToArray(): Array<Any> = Array(size) { this[it].toAsm() }
