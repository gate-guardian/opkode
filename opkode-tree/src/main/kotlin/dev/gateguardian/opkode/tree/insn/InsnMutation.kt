@file:JvmName("InsnMutations")
@file:Suppress("MatchingDeclarationName", "TooManyFunctions")

package dev.gateguardian.opkode.tree.insn

import dev.gateguardian.opkode.core.emit.CodeEmitter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.FrameNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.MethodNode
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Controls which pseudo-nodes inside a mutated `[first, last]` instruction range are kept intact.
 */
public enum class RangePreservation {
    /** Keeps both interior [LabelNode]s and [FrameNode]s (safest default for jump/frame integrity). */
    LabelsAndFrames,

    /** Keeps interior [LabelNode]s while removing interior [FrameNode]s. */
    LabelsOnly,

    /** Removes every node in `[first, last]`, including interior labels and frames. */
    None,
}

/**
 * Builds an [InsnList] using [CodeEmitter] primitives (including structured control flow).
 */
@OptIn(ExperimentalContracts::class)
public fun buildInsnList(block: CodeEmitter.() -> Unit): InsnList {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = MethodNode(Opcodes.ASM9)
    CodeEmitter(node).block()
    return node.instructions
}

/**
 * Appends instructions emitted by [block] to the end of this [InsnList].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.add(block: CodeEmitter.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    add(buildInsnList(block))
}

/**
 * Inserts instructions emitted by [block] immediately before [anchor].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.insertBefore(
    anchor: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    insertBefore(anchor, buildInsnList(block))
}

/**
 * Inserts instructions emitted by [block] immediately after [anchor].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.insertAfter(
    anchor: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    insert(anchor, buildInsnList(block))
}

/**
 * Replaces a single [target] instruction with [replacement].
 */
public fun InsnList.replace(
    target: AbstractInsnNode,
    replacement: InsnList,
) {
    require(contains(target)) { "Target instruction does not belong to this InsnList." }
    insertBefore(target, replacement)
    remove(target)
}

/**
 * Replaces a single [target] instruction with instructions emitted by [block].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replace(
    target: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    replace(target, buildInsnList(block))
}

/**
 * Replaces the inclusive instruction range `[first, last]` with [replacement], preserving
 * pseudo-nodes according to [preservation].
 */
public fun InsnList.replaceRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    replacement: InsnList,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
) {
    requireOrderedRange(first, last)
    insertBefore(first, replacement)
    removeNodesInRange(first, last, preservation)
}

/**
 * Replaces the inclusive instruction range `[first, last]` with instructions emitted by [block].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replaceRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    replaceRange(first, last, buildInsnList(block), preservation)
}

/**
 * Replaces all instructions spanned by [match] with [replacement], preserving pseudo-nodes
 * according to [preservation].
 */
public fun InsnList.replaceRange(
    match: InsnMatch,
    replacement: InsnList,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
): Unit = replaceRange(match.first, match.last, replacement, preservation)

/**
 * Replaces all instructions spanned by [match] with instructions emitted by [block].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replaceRange(
    match: InsnMatch,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    replaceRange(match.first, match.last, buildInsnList(block), preservation)
}

/**
 * Removes instructions in the inclusive range `[first, last]`, preserving pseudo-nodes according
 * to [preservation].
 */
public fun InsnList.removeRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
) {
    requireOrderedRange(first, last)
    removeNodesInRange(first, last, preservation)
}

/**
 * Removes all instructions spanned by [match], preserving pseudo-nodes according to [preservation].
 */
public fun InsnList.removeRange(
    match: InsnMatch,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
): Unit = removeRange(match.first, match.last, preservation)

private fun InsnList.requireOrderedRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
) {
    require(contains(first) && contains(last)) { "Range endpoints must belong to this InsnList." }
    var probe: AbstractInsnNode? = first
    while (probe != null && probe !== last) {
        probe = probe.next
    }
    require(probe === last) { "'last' must appear at or after 'first' in this InsnList." }
}

private fun InsnList.removeNodesInRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    preservation: RangePreservation,
) {
    var current: AbstractInsnNode? = first
    var reachedEnd = false
    while (!reachedEnd && current != null) {
        val nextNode = current.next
        reachedEnd = current === last
        val shouldKeep =
            when (preservation) {
                RangePreservation.LabelsAndFrames -> current is LabelNode || current is FrameNode
                RangePreservation.LabelsOnly -> current is LabelNode
                RangePreservation.None -> false
            }
        if (!shouldKeep) {
            remove(current)
        }
        current = nextNode
    }
}
