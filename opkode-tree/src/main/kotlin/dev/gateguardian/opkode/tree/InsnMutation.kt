@file:JvmName("InsnMutations")
@file:Suppress("MatchingDeclarationName", "TooManyFunctions")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.CodeEmitter
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.FrameNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.IntInsnNode
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.TryCatchBlockNode

/** Controls which pseudo-nodes inside a mutated `[first, last]` instruction range are kept intact. */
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
 *
 * Try/catch blocks declared by [block] (e.g. via `tryCatch { }`) have nowhere to land in a bare [InsnList], so emitting
 * them here fails fast; use the `InsnList` mutation overloads accepting a `MutableList<TryCatchBlockNode>` — or the
 * `MethodNode` variants — to merge them.
 */
@OptIn(ExperimentalContracts::class)
public fun buildInsnList(block: CodeEmitter.() -> Unit): InsnList {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val (insns, tryCatchBlocks) = buildInsnBlock(block)
    require(tryCatchBlocks.isEmpty()) {
        "Emitted fragment declares try/catch blocks that have nowhere to land; " +
            "use an overload accepting a MutableList<TryCatchBlockNode> (or a MethodNode variant) to merge them"
    }
    return insns
}

@OptIn(ExperimentalContracts::class)
private fun buildInsnBlock(block: CodeEmitter.() -> Unit): Pair<InsnList, List<TryCatchBlockNode>> {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val node = MethodNode(Opcodes.ASM9)
    CodeEmitter(node).block()
    return node.instructions to node.tryCatchBlocks.orEmpty()
}

private const val ICONST_FIVE: Int = 5

private fun MethodNode.requireTryCatchBlocks(): MutableList<TryCatchBlockNode> =
    tryCatchBlocks ?: ArrayList<TryCatchBlockNode>().also { tryCatchBlocks = it }

/**
 * Emits the prebuilt [node] at the current position (`AbstractInsnNode.accept`). Use this to splice hand-constructed,
 * cloned, or captured instructions into an `emit { }` stream.
 */
public fun CodeEmitter.emit(node: AbstractInsnNode): Unit = node.accept(mv)

/**
 * Emits every node of [insns] at the current position (`InsnList.accept`), merging a captured or rebuilt instruction
 * fragment into an `emit { }` stream. The source list keeps its nodes — they are visited, not moved.
 */
public fun CodeEmitter.emit(insns: InsnList): Unit = insns.accept(mv)

/** Appends instructions emitted by [block] to the end of this [InsnList]. */
@OptIn(ExperimentalContracts::class)
public fun InsnList.add(block: CodeEmitter.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    add(buildInsnList(block))
}

/**
 * Appends instructions emitted by [block] to the end of this [InsnList], merging any try/catch blocks declared by
 * [block] into [tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.add(
    tryCatchBlocks: MutableList<TryCatchBlockNode>,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val (insns, blocks) = buildInsnBlock(block)
    add(insns)
    tryCatchBlocks.addAll(blocks)
}

/** Inserts instructions emitted by [block] immediately before [anchor]. */
@OptIn(ExperimentalContracts::class)
public fun InsnList.insertBefore(
    anchor: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    insertBefore(anchor, buildInsnList(block))
}

/**
 * Inserts instructions emitted by [block] immediately before [anchor], merging any try/catch blocks declared by [block]
 * into [tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.insertBefore(
    anchor: AbstractInsnNode,
    tryCatchBlocks: MutableList<TryCatchBlockNode>,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val (insns, blocks) = buildInsnBlock(block)
    insertBefore(anchor, insns)
    tryCatchBlocks.addAll(blocks)
}

/** Replaces a single [target] instruction with instructions emitted by [block]. */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replace(
    target: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(contains(target)) { "Target instruction does not belong to this InsnList" }
    insertBefore(target, buildInsnList(block))
    remove(target)
}

/**
 * Replaces a single [target] instruction with instructions emitted by [block], merging any try/catch blocks declared by
 * [block] into [tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replace(
    target: AbstractInsnNode,
    tryCatchBlocks: MutableList<TryCatchBlockNode>,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(contains(target)) { "Target instruction does not belong to this InsnList" }
    val (insns, blocks) = buildInsnBlock(block)
    insertBefore(target, insns)
    remove(target)
    tryCatchBlocks.addAll(blocks)
}

/**
 * Replaces the inclusive instruction range `[first, last]` with [replacement], preserving pseudo-nodes according to
 * [preservation].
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

/** Replaces the inclusive instruction range `[first, last]` with instructions emitted by [block]. */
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
 * Replaces the inclusive instruction range `[first, last]` with instructions emitted by [block], merging any try/catch
 * blocks declared by [block] into [tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replaceRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    tryCatchBlocks: MutableList<TryCatchBlockNode>,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val (insns, blocks) = buildInsnBlock(block)
    replaceRange(first, last, insns, preservation)
    tryCatchBlocks.addAll(blocks)
}

/**
 * Replaces all instructions spanned by [match] with [replacement], preserving pseudo-nodes according to [preservation].
 */
public fun InsnList.replaceRange(
    match: InsnMatch,
    replacement: InsnList,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
): Unit = replaceRange(match.first, match.last, replacement, preservation)

/** Replaces all instructions spanned by [match] with instructions emitted by [block]. */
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
 * Replaces all instructions spanned by [match] with instructions emitted by [block], merging any try/catch blocks
 * declared by [block] into [tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun InsnList.replaceRange(
    match: InsnMatch,
    tryCatchBlocks: MutableList<TryCatchBlockNode>,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    replaceRange(match.first, match.last, tryCatchBlocks, preservation, block)
}

/**
 * Appends instructions emitted by [block] to this method's instruction list, merging any try/catch blocks declared by
 * [block] into [MethodNode.tryCatchBlocks].
 *
 * Equivalent to `emit { }` on the node, named after the [InsnList] mutation operations.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.addInsns(block: CodeEmitter.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    instructions.add(requireTryCatchBlocks(), block)
}

/**
 * Inserts instructions emitted by [block] into this method immediately before [anchor], merging any try/catch blocks
 * declared by [block] into [MethodNode.tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.insertInsnsBefore(
    anchor: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    instructions.insertBefore(anchor, requireTryCatchBlocks(), block)
}

/**
 * Replaces a single [target] instruction in this method with instructions emitted by [block], merging any try/catch
 * blocks declared by [block] into [MethodNode.tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.replaceInsn(
    target: AbstractInsnNode,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    instructions.replace(target, requireTryCatchBlocks(), block)
}

/**
 * Replaces this method's inclusive instruction range `[first, last]` with instructions emitted by [block], merging any
 * try/catch blocks declared by [block] into [MethodNode.tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.replaceInsnRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    instructions.replaceRange(first, last, requireTryCatchBlocks(), preservation, block)
}

/**
 * Replaces all instructions spanned by [match] in this method with instructions emitted by [block], merging any
 * try/catch blocks declared by [block] into [MethodNode.tryCatchBlocks].
 */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.replaceInsnRange(
    match: InsnMatch,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    block: CodeEmitter.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    instructions.replaceRange(match, requireTryCatchBlocks(), preservation, block)
}

/** Removes instructions in the inclusive range `[first, last]`, preserving pseudo-nodes according to [preservation]. */
public fun InsnList.removeRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
) {
    requireOrderedRange(first, last)
    removeNodesInRange(first, last, preservation)
}

/** Removes all instructions spanned by [match], preserving pseudo-nodes according to [preservation]. */
public fun InsnList.removeRange(
    match: InsnMatch,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
): Unit = removeRange(match.first, match.last, preservation)

private fun InsnList.requireOrderedRange(
    first: AbstractInsnNode,
    last: AbstractInsnNode,
) {
    require(contains(first) && contains(last)) { "Range endpoints must belong to this InsnList" }
    var probe: AbstractInsnNode? = first
    while (probe != null && probe !== last) {
        probe = probe.next
    }
    require(probe === last) { "'last' must appear at or after 'first' in this InsnList" }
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

/**
 * Builds the single [AbstractInsnNode] that pushes [value] with the most compact encoding (`ICONST_*` → `BIPUSH` →
 * `SIPUSH` → `LDC`), mirroring [CodeEmitter.push] for tree-side construction.
 */
public fun pushInsn(value: Int): AbstractInsnNode =
    when (value) {
        in -1..ICONST_FIVE -> InsnNode(Opcodes.ICONST_0 + value)
        in Byte.MIN_VALUE..Byte.MAX_VALUE -> IntInsnNode(Opcodes.BIPUSH, value)
        in Short.MIN_VALUE..Short.MAX_VALUE -> IntInsnNode(Opcodes.SIPUSH, value)
        else -> LdcInsnNode(value)
    }

/**
 * Builds the single [AbstractInsnNode] that pushes [value] (`LCONST_*` or `LDC`), mirroring [CodeEmitter.push] for
 * tree-side construction.
 */
public fun pushInsn(value: Long): AbstractInsnNode =
    when (value) {
        0L -> InsnNode(Opcodes.LCONST_0)
        1L -> InsnNode(Opcodes.LCONST_1)
        else -> LdcInsnNode(value)
    }

/**
 * Builds the single [AbstractInsnNode] that pushes [value] (`FCONST_*` or `LDC`), mirroring [CodeEmitter.push] for
 * tree-side construction. `-0.0f` goes through `LDC` to preserve its sign bit.
 */
public fun pushInsn(value: Float): AbstractInsnNode =
    when {
        java.lang.Float.floatToRawIntBits(value) == 0 -> InsnNode(Opcodes.FCONST_0)
        value == 1.0f -> InsnNode(Opcodes.FCONST_1)
        value == 2.0f -> InsnNode(Opcodes.FCONST_2)
        else -> LdcInsnNode(value)
    }

/**
 * Builds the single [AbstractInsnNode] that pushes [value] (`DCONST_*` or `LDC`), mirroring [CodeEmitter.push] for
 * tree-side construction. `-0.0` goes through `LDC` to preserve its sign bit.
 */
public fun pushInsn(value: Double): AbstractInsnNode =
    when {
        java.lang.Double.doubleToRawLongBits(value) == 0L -> InsnNode(Opcodes.DCONST_0)
        value == 1.0 -> InsnNode(Opcodes.DCONST_1)
        else -> LdcInsnNode(value)
    }
