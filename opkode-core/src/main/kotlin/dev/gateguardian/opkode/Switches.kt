@file:OptIn(ExperimentalContracts::class)
@file:JvmName("ControlFlow")
@file:JvmMultifileClass

package dev.gateguardian.opkode

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.Label

private const val TABLE_HEADER_WORDS: Long = 4L
private const val LOOKUP_HEADER_WORDS: Long = 3L
private const val LOOKUP_ENTRY_WORDS: Long = 2L

/** Scope for declaring branches of a structured [intSwitch] without C-style fallthrough. */
@BytecodeDsl
public class IntSwitchScope<E : CodeEmitter> internal constructor() {
    internal class CaseSpec<E : CodeEmitter>(
        val label: Label,
        val block: E.() -> Unit,
    )

    internal val cases = ArrayList<CaseSpec<E>>()
    internal val keyToLabel = HashMap<Int, Label>()
    internal var defaultBlock: (E.() -> Unit)? = null

    /** Registers a single-key branch. */
    public fun case(
        key: Int,
        block: E.() -> Unit,
    ) {
        case(listOf(key), block)
    }

    /** Registers a branch shared by multiple [keys]. */
    public fun case(
        vararg keys: Int,
        block: E.() -> Unit,
    ) {
        case(keys.asIterable(), block)
    }

    /** Registers a branch shared by all integer keys in [range]. */
    public fun case(
        range: IntRange,
        block: E.() -> Unit,
    ) {
        require(!range.isEmpty()) { "Switch case range must not be empty, got $range" }
        val span = range.last.toLong() - range.first.toLong() + 1L
        require(span <= Int.MAX_VALUE) { "Switch case range must contain at most ${Int.MAX_VALUE} keys, got $span" }
        case(keys = range, block = block)
    }

    /** Registers a branch shared by all [keys]. */
    public fun case(
        keys: Iterable<Int>,
        block: E.() -> Unit,
    ) {
        val pending = HashSet<Int>()
        for (key in keys) {
            require(key !in keyToLabel && pending.add(key)) { "Switch case key must be unique, got $key" }
        }
        require(pending.isNotEmpty()) { "Switch case requires at least one key" }
        val target = Label()
        for (key in pending) keyToLabel[key] = target
        cases += CaseSpec(target, block)
    }

    /** Registers the fallback `default` branch. */
    public fun default(block: E.() -> Unit) {
        check(defaultBlock == null) { "intSwitch cannot declare multiple default branches" }
        defaultBlock = block
    }
}

/**
 * Emits an `int` switch consuming the top `int` operand and automatically choosing between `TABLESWITCH` (dense keys)
 * and `LOOKUPSWITCH` (sparse keys) without fallthrough between cases.
 */
public fun <E : CodeEmitter> E.intSwitch(block: IntSwitchScope<E>.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val scope = IntSwitchScope<E>().apply(block)
    if (scope.cases.isEmpty()) {
        pop()
        scope.defaultBlock?.invoke(this)
        return
    }

    val endLabel = newLabel()
    val defaultBlock = scope.defaultBlock
    val defaultTarget = if (defaultBlock != null) newLabel() else endLabel

    emitSwitchInstruction(scope.keyToLabel, defaultTarget)
    emitSwitchBodies(scope.cases, defaultBlock, defaultTarget, endLabel)
    markMergeLabelInternal(endLabel)
}

private fun CodeEmitter.emitSwitchInstruction(
    keyToLabel: Map<Int, Label>,
    defaultTarget: Label,
) {
    val sortedKeys = keyToLabel.keys.sorted().toIntArray()
    val minKey = sortedKeys[0]
    val maxKey = sortedKeys[sortedKeys.lastIndex]
    val range = maxKey.toLong() - minKey.toLong() + 1L
    val tableCost = TABLE_HEADER_WORDS + range
    val lookupCost = LOOKUP_HEADER_WORDS + LOOKUP_ENTRY_WORDS * sortedKeys.size.toLong()

    if (range > 0L && tableCost <= lookupCost) {
        val tableLabels =
            Array(range.toInt()) { offset ->
                keyToLabel[minKey + offset] ?: defaultTarget
            }
        tableSwitch(minKey, maxKey, defaultTarget, *tableLabels)
    } else {
        val lookupLabels = Array(sortedKeys.size) { index -> keyToLabel.getValue(sortedKeys[index]) }
        lookupSwitch(defaultTarget, sortedKeys, lookupLabels)
    }
}

private fun <E : CodeEmitter> E.emitSwitchBodies(
    cases: List<IntSwitchScope.CaseSpec<E>>,
    defaultBlock: (E.() -> Unit)?,
    defaultTarget: Label,
    endLabel: Label,
) {
    for (index in cases.indices) {
        val spec = cases[index]
        markMergeLabelInternal(spec.label)
        spec.block(this)
        val hasFollowingBody = defaultBlock != null || index < cases.lastIndex
        if (hasFollowingBody && isReachable) {
            goto(endLabel)
        }
    }
    if (defaultBlock != null) {
        markMergeLabelInternal(defaultTarget)
        defaultBlock(this)
    }
}
