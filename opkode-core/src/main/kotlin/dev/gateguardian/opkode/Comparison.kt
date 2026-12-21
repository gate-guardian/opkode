package dev.gateguardian.opkode

import org.objectweb.asm.Opcodes

/**
 * JVM comparison operators for conditional branches, unifying the operand-shape-specific opcode
 * families behind one vocabulary:
 *
 * - The six relational operators ([Eq], [Ne], [Lt], [Ge], [Gt], [Le]) test one `int` against zero
 *   (`IFEQ`..`IFLE`) in [jumpIf], compare two int-flavored operands directly (`IF_ICMPEQ`..) in
 *   `jumpIfCompare`, and compare `long`/`float`/`double` operands through `LCMP`/`FCMPx`/`DCMPx`
 *   plus a zero-test branch. [defaultNanGreater] carries the Java NaN-semantics default for
 *   floating-point comparisons.
 * - [IsNull]/[IsNonNull] test one reference against `null` (`IFNULL`/`IFNONNULL`).
 * - [RefSame]/[RefNotSame] compare two references by identity (`IF_ACMPEQ`/`IF_ACMPNE`).
 *
 * [opcode] is the direct branch opcode used by [jumpIf].
 */
public enum class Comparison(
    public val opcode: Int,
    internal val intBinaryOpcode: Int = 0,
    public val defaultNanGreater: Boolean = false,
) {
    Eq(Opcodes.IFEQ, Opcodes.IF_ICMPEQ),
    Ne(Opcodes.IFNE, Opcodes.IF_ICMPNE),
    Lt(Opcodes.IFLT, Opcodes.IF_ICMPLT, defaultNanGreater = true),
    Ge(Opcodes.IFGE, Opcodes.IF_ICMPGE),
    Gt(Opcodes.IFGT, Opcodes.IF_ICMPGT),
    Le(Opcodes.IFLE, Opcodes.IF_ICMPLE, defaultNanGreater = true),
    IsNull(Opcodes.IFNULL),
    IsNonNull(Opcodes.IFNONNULL),
    RefSame(Opcodes.IF_ACMPEQ),
    RefNotSame(Opcodes.IF_ACMPNE),
    ;

    /**
     * Whether this operator is one of the six relational operators valid for numeric comparisons.
     */
    public val isRelational: Boolean
        get() = intBinaryOpcode != 0

    /**
     * Returns the logically negated [Comparison] targeting the opposite branch.
     */
    @Suppress("CyclomaticComplexMethod")
    public operator fun not(): Comparison =
        when (this) {
            Eq -> Ne
            Ne -> Eq
            Lt -> Ge
            Ge -> Lt
            Gt -> Le
            Le -> Gt
            IsNull -> IsNonNull
            IsNonNull -> IsNull
            RefSame -> RefNotSame
            RefNotSame -> RefSame
        }

    public companion object {
        /** Alias for [Ne]: branches when the tested boolean/int is non-zero. */
        public val IsTrue: Comparison = Ne

        /** Alias for [Eq]: branches when the tested boolean/int is zero. */
        public val IsFalse: Comparison = Eq
    }
}
