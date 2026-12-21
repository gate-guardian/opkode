@file:JvmName("ControlFlow")
@file:JvmMultifileClass
@file:Suppress("MatchingDeclarationName")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.Label
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Control handle passed to structured loop bodies for `break` and `continue` jumps.
 */
@BytecodeDsl
public class LoopScope
    @PublishedApi
    internal constructor(
        public val continueLabel: Label,
        public val breakLabel: Label,
        private val emitter: CodeEmitter,
    ) {
        /**
         * Jumps unconditionally to the end of the enclosing loop.
         */
        public fun breakLoop(): Unit = emitter.goto(breakLabel)

        /**
         * Jumps unconditionally to the next iteration of the enclosing loop.
         */
        public fun continueLoop(): Unit = emitter.goto(continueLabel)

        /**
         * Exits the enclosing loop when the unary/tested [comparison] holds.
         */
        public fun breakIf(comparison: Comparison = Comparison.IsTrue): Unit = emitter.jumpIf(comparison, breakLabel)

        /**
         * Exits the enclosing loop when the two numeric operands of [type] on top of the operand
         * stack satisfy the relational [comparison].
         */
        public fun breakIf(
            comparison: Comparison,
            type: TypeDescriptor,
        ): Unit = emitter.jumpIfCompare(comparison, type, breakLabel)

        /**
         * Advances to the next iteration of the enclosing loop when the unary/tested [comparison] holds.
         */
        public fun continueIf(comparison: Comparison = Comparison.IsTrue): Unit =
            emitter.jumpIf(comparison, continueLabel)

        /**
         * Advances to the next iteration of the enclosing loop when the two numeric operands of
         * [type] on top of the operand stack satisfy the relational [comparison].
         */
        public fun continueIf(
            comparison: Comparison,
            type: TypeDescriptor,
        ): Unit = emitter.jumpIfCompare(comparison, type, continueLabel)
    }

/**
 * Emits an infinite loop until broken via [LoopScope.breakLoop], [LoopScope.breakIf], or `return`.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.loop(body: E.(LoopScope) -> Unit) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    val startLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(startLabel)
    body(LoopScope(continueLabel = startLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(startLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a pre-test loop: [condition] pushes the value tested by [comparison] before each iteration.
 * Reference identity comparisons consume two references.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.whileLoop(
    comparison: Comparison = Comparison.IsTrue,
    condition: E.() -> Unit,
    body: E.(LoopScope) -> Unit,
) {
    contract {
        callsInPlace(condition, InvocationKind.EXACTLY_ONCE)
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
    }
    val continueLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(continueLabel)
    condition()
    jumpIf(!comparison, breakLabel)
    body(LoopScope(continueLabel = continueLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(continueLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a pre-test loop comparing two numeric operands of [type] pushed by [condition],
 * repeating [body] while the relational [comparison] holds.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.whileLoop(
    comparison: Comparison,
    type: TypeDescriptor,
    condition: E.() -> Unit,
    body: E.(LoopScope) -> Unit,
) {
    contract {
        callsInPlace(condition, InvocationKind.EXACTLY_ONCE)
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
    }
    val continueLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(continueLabel)
    condition()
    jumpUnlessCompare(comparison, type, breakLabel)
    body(LoopScope(continueLabel = continueLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(continueLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a post-test loop: [condition] pushes the value tested by [comparison] after [body].
 * Reference identity comparisons consume two references.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.doWhileLoop(
    comparison: Comparison = Comparison.IsTrue,
    body: E.(LoopScope) -> Unit,
    condition: E.() -> Unit,
) {
    contract {
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
        callsInPlace(condition, InvocationKind.AT_MOST_ONCE)
    }
    val bodyStartLabel = newLabel()
    val condLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(bodyStartLabel)
    body(LoopScope(continueLabel = condLabel, breakLabel = breakLabel, emitter = this))
    markMergeLabelInternal(condLabel)
    if (isReachable) {
        condition()
        jumpIf(comparison, bodyStartLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a post-test loop comparing two numeric operands of [type] pushed by [condition]:
 * executes [body] once, then repeats while the relational [comparison] holds.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.doWhileLoop(
    comparison: Comparison,
    type: TypeDescriptor,
    body: E.(LoopScope) -> Unit,
    condition: E.() -> Unit,
) {
    contract {
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
        callsInPlace(condition, InvocationKind.AT_MOST_ONCE)
    }
    val bodyStartLabel = newLabel()
    val condLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(bodyStartLabel)
    body(LoopScope(continueLabel = condLabel, breakLabel = breakLabel, emitter = this))
    markMergeLabelInternal(condLabel)
    if (isReachable) {
        condition()
        jumpIfCompare(comparison, type, bodyStartLabel)
    }
    markMergeLabelInternal(breakLabel)
}
