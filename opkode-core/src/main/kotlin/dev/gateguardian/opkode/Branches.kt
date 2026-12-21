@file:JvmName("ControlFlow")
@file:JvmMultifileClass

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.Label
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Executes [thenBlock] when [comparison] succeeds, skipping past it otherwise.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThen(
    comparison: Comparison = Comparison.IsTrue,
    thenBlock: E.() -> Unit,
) {
    contract { callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE) }
    val endLabel = newLabel()
    jumpIf(!comparison, endLabel)
    thenBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when the two numeric operands of [type] on top of the operand stack
 * satisfy the relational [comparison], skipping past it otherwise.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThen(
    comparison: Comparison,
    type: TypeDescriptor,
    thenBlock: E.() -> Unit,
) {
    contract { callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE) }
    val endLabel = newLabel()
    jumpUnlessCompare(comparison, type, endLabel)
    thenBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when [comparison] holds, or [elseBlock] otherwise, omitting any unreachable
 * trailing `GOTO` when [thenBlock] terminates abruptly.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThenElse(
    comparison: Comparison = Comparison.IsTrue,
    thenBlock: E.() -> Unit,
    elseBlock: E.() -> Unit,
) {
    contract {
        callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(elseBlock, InvocationKind.EXACTLY_ONCE)
    }
    val elseLabel = newLabel()
    val endLabel = newLabel()
    jumpIf(!comparison, elseLabel)
    thenBlock()
    if (isReachable) {
        goto(endLabel)
    }
    markMergeLabelInternal(elseLabel)
    elseBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when the two numeric operands of [type] on top of the operand stack
 * satisfy the relational [comparison], or [elseBlock] otherwise, omitting any unreachable
 * trailing `GOTO` when [thenBlock] terminates abruptly.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThenElse(
    comparison: Comparison,
    type: TypeDescriptor,
    thenBlock: E.() -> Unit,
    elseBlock: E.() -> Unit,
) {
    contract {
        callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(elseBlock, InvocationKind.EXACTLY_ONCE)
    }
    val elseLabel = newLabel()
    val endLabel = newLabel()
    jumpUnlessCompare(comparison, type, elseLabel)
    thenBlock()
    if (isReachable) {
        goto(endLabel)
    }
    markMergeLabelInternal(elseLabel)
    elseBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Emits [body] as a block with an `exit` label marked just after it, for early exits out of
 * arbitrarily nested structured control flow: `block { exit -> ... goto(exit) }`.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.block(body: E.(exit: Label) -> Unit) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    val exit = newLabel()
    body(exit)
    markMergeLabelInternal(exit)
}

// Inverting the branch must preserve how the original comparison orders NaN.
@PublishedApi
internal fun CodeEmitter.jumpUnlessCompare(
    comparison: Comparison,
    type: TypeDescriptor,
    target: Label,
) {
    jumpIfCompare(!comparison, type, target, nanGreater = comparison.defaultNanGreater)
}
