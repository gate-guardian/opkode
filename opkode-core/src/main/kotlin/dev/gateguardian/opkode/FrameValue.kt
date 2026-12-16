@file:JvmName("Frames")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes

/**
 * A verification-type entry in a stack-map frame's `locals` or `stack` array (JVMS §4.7.4).
 *
 * Sealed over the JVMS `verification_type_info` union: singleton tags for the primitive/special
 * kinds, plus the two parameterized kinds — [ObjectType] (an `ITEM_Object` class reference) and
 * [Uninitialized] (an `ITEM_Uninitialized` label offset).
 */
public sealed interface FrameValue {
    public data object Top : FrameValue

    public data object Integer : FrameValue

    public data object Float : FrameValue

    public data object Double : FrameValue

    public data object Long : FrameValue

    public data object Null : FrameValue

    public data object UninitializedThis : FrameValue

    /** An `ITEM_Object` entry referencing class [type]. */
    public class ObjectType(
        public val type: InternalName,
    ) : FrameValue

    /** An `ITEM_Uninitialized` entry referencing the instruction at [label]. */
    public class Uninitialized(
        public val label: Label,
    ) : FrameValue
}

internal fun FrameValue.toAsm(): Any =
    when (this) {
        FrameValue.Top -> Opcodes.TOP
        FrameValue.Integer -> Opcodes.INTEGER
        FrameValue.Float -> Opcodes.FLOAT
        FrameValue.Double -> Opcodes.DOUBLE
        FrameValue.Long -> Opcodes.LONG
        FrameValue.Null -> Opcodes.NULL
        FrameValue.UninitializedThis -> Opcodes.UNINITIALIZED_THIS
        is FrameValue.ObjectType -> type.value
        is FrameValue.Uninitialized -> label
    }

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
