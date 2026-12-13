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
