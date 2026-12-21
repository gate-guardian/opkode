@file:JvmName("InsnMatchers")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.BytecodeDsl
import dev.gateguardian.opkode.CodeEmitter
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.FrameNode
import org.objectweb.asm.tree.IincInsnNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InvokeDynamicInsnNode
import org.objectweb.asm.tree.JumpInsnNode
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.LookupSwitchInsnNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.TableSwitchInsnNode
import org.objectweb.asm.tree.TypeInsnNode
import org.objectweb.asm.tree.VarInsnNode

/**
 * Controls whether [InsnPattern] matching may cross label or basic-block boundaries.
 *
 * The default differs by receiver: `MethodNode` match/rewrite functions default to [BasicBlock] (the safe choice for
 * peephole rewrites, since `tryCatchBlocks` metadata is available), while `InsnList` functions default to [Label]
 * because a bare instruction list carries no try-catch table for identifying handler entry points.
 */
public enum class MatchBoundary {
    /**
     * Blocks crossing [FrameNode]s and control-flow labels (jumps, switches, try-catch), while allowing debug labels.
     */
    BasicBlock,

    /** Blocks crossing any [LabelNode] or [FrameNode]. */
    Label,

    /** Allows matching across all pseudo-nodes including labels and frames. */
    Unrestricted,
}

/**
 * Matched sequence of real bytecode instructions (with intermediate pseudo-nodes skipped) and optional named [capture]
 * slices.
 */
public class InsnMatch
internal constructor(
    public val instructions: List<AbstractInsnNode>,
    private val captureRanges: Map<String, IntRange>,
) {
    public val first: AbstractInsnNode
        get() = instructions.first()

    public val last: AbstractInsnNode
        get() = instructions.last()

    public val size: Int
        get() = instructions.size

    public operator fun get(index: Int): AbstractInsnNode = instructions[index]

    /** Subscript alias for [captureNode]. */
    public operator fun get(name: String): AbstractInsnNode = captureNode(name)

    /** Returns all instructions captured under [name]. */
    public fun captureNodes(name: String): List<AbstractInsnNode> {
        val range =
            captureRanges[name]
                ?: throw IllegalArgumentException("Unknown capture '$name'. Available: ${captureRanges.keys}")
        return instructions.subList(range.first, range.last + 1)
    }

    /** Returns all instructions captured under [name] verified to be instances of [T]. */
    @JvmName("captureNodesTyped")
    public inline fun <reified T : AbstractInsnNode> captureNodes(name: String): List<T> =
        captureNodes(name).map { node ->
            node as? T
                ?: throw IllegalStateException(
                    "Capture '$name' expected ${T::class.java.simpleName}, got ${node::class.java.simpleName}."
                )
        }

    /**
     * Returns the single instruction captured under [name], throwing if [name] is unknown or captured multiple
     * instructions.
     */
    public fun captureNode(name: String): AbstractInsnNode {
        val nodes = captureNodes(name)
        check(nodes.size == 1) {
            "Capture '$name' matched ${nodes.size} instructions; use captureNodes(\"$name\") instead"
        }
        return nodes[0]
    }

    /** Returns the single instruction captured under [name], or `null` if unknown or multi-step. */
    public fun captureNodeOrNull(name: String): AbstractInsnNode? {
        val range = captureRanges[name] ?: return null
        return if (range.first == range.last) instructions[range.first] else null
    }

    /** Returns the single instruction captured under [name] cast to [T]. */
    public inline fun <reified T : AbstractInsnNode> capture(name: String): T {
        val node = captureNode(name)
        return node as? T
            ?: throw IllegalStateException(
                "Capture '$name' expected ${T::class.java.simpleName}, got ${node::class.java.simpleName}."
            )
    }

    /**
     * Returns the single instruction captured under [name] cast to [T], or `null` if absent, multi-step, or of a
     * different node subtype.
     */
    public inline fun <reified T : AbstractInsnNode> captureOrNull(name: String): T? = captureNodeOrNull(name) as? T
}

/**
 * Compiled sequence pattern matching real instructions across pseudo-nodes (`LabelNode`, `LineNumberNode`,
 * `FrameNode`).
 */
public class InsnPattern
internal constructor(
    internal val predicates: List<(AbstractInsnNode) -> Boolean>,
    internal val captureRanges: Map<String, IntRange>,
) {
    init {
        require(predicates.isNotEmpty()) { "InsnPattern must contain at least one step" }
    }
}

/** DSL builder for constructing an [InsnPattern]. */
@BytecodeDsl
public class InsnPatternBuilder internal constructor() {
    private val steps = ArrayList<(AbstractInsnNode) -> Boolean>()
    private val captures = LinkedHashMap<String, IntRange>()

    /**
     * Groups one or more pattern steps emitted inside [block] under [name] for retrieval via [InsnMatch.capture] /
     * [InsnMatch.captureNodes].
     */
    @OptIn(ExperimentalContracts::class)
    public fun capture(
        name: String,
        block: InsnPatternBuilder.() -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
        require(name.isNotEmpty()) { "Capture name must not be empty" }
        require(name !in captures) { "Duplicate capture name: '$name'" }
        val startIndex = steps.size
        block()
        val endIndex = steps.size - 1
        require(endIndex >= startIndex) { "Capture '$name' must contain at least one pattern step" }
        captures[name] = startIndex..endIndex
    }

    public fun insn(predicate: (AbstractInsnNode) -> Boolean) {
        steps += predicate
    }

    /** Matches an instruction of subtype [T] satisfying [predicate]. */
    @JvmName("insnTyped")
    public inline fun <reified T : AbstractInsnNode> insn(crossinline predicate: (T) -> Boolean = { true }) {
        insn { node -> node is T && predicate(node) }
    }

    public fun anyReal() {
        steps += { true }
    }

    public fun opcode(opcode: Int) {
        steps += { it.opcode == opcode }
    }

    public fun opcodes(vararg expectedOpcodes: Int) {
        require(expectedOpcodes.isNotEmpty()) { "opcodes(...) requires at least one opcode" }
        val expected = expectedOpcodes.copyOf()
        steps += { insn -> insn.opcode in expected }
    }

    public fun intConstant(expected: Int? = null) {
        steps += { insn ->
            val value = insn.intConstantOrNull()
            value != null && (expected == null || value == expected)
        }
    }

    public fun longConstant(expected: Long? = null) {
        steps += { insn ->
            val value = insn.longConstantOrNull()
            value != null && (expected == null || value == expected)
        }
    }

    public fun floatConstant(expected: Float? = null) {
        steps += { insn ->
            val value = insn.floatConstantOrNull()
            value != null && (expected == null || value == expected)
        }
    }

    public fun doubleConstant(expected: Double? = null) {
        steps += { insn ->
            val value = insn.doubleConstantOrNull()
            value != null && (expected == null || value == expected)
        }
    }

    public fun stringConstant(expected: String? = null) {
        steps += { insn ->
            val value = insn.stringConstantOrNull()
            value != null && (expected == null || value == expected)
        }
    }

    public fun ldc(): Unit = ldc(null)

    public fun ldc(expected: Any? = null) {
        steps += { insn ->
            insn is LdcInsnNode && (expected == null || insn.cst == expected)
        }
    }

    /** Matches an `LDC` instruction whose constant payload is an instance of [T]. */
    @JvmName("ldcTyped")
    public inline fun <reified T : Any> ldc() {
        insn { node -> node is LdcInsnNode && node.cst is T }
    }

    public fun varInsn(
        opcode: Int? = null,
        slot: Int? = null,
    ) {
        steps += { insn ->
            insn is VarInsnNode && (opcode == null || insn.opcode == opcode) && (slot == null || insn.`var` == slot)
        }
    }

    public fun jumpInsn(opcode: Int? = null) {
        steps += { insn ->
            insn is JumpInsnNode && (opcode == null || insn.opcode == opcode)
        }
    }

    public fun iincInsn(
        slot: Int? = null,
        increment: Int? = null,
    ) {
        steps += { insn ->
            insn is IincInsnNode &&
                (slot == null || insn.`var` == slot) &&
                (increment == null || insn.incr == increment)
        }
    }

    public fun typeInsn(opcode: Int? = null): Unit = typeInsn(opcode, null)

    public fun typeInsn(
        opcode: Int? = null,
        type: InternalName? = null,
    ) {
        steps += { insn ->
            insn is TypeInsnNode &&
                (opcode == null || insn.opcode == opcode) &&
                (type == null || insn.desc == type.value)
        }
    }

    /** Matches a [TypeInsnNode] targeting reified type [T]. */
    @JvmName("typeInsnTyped")
    public inline fun <reified T : Any> typeInsn(opcode: Int? = null): Unit = typeInsn(opcode, InternalName.of<T>())

    public fun fieldInsn(
        opcode: Int? = null,
        name: String? = null,
    ): Unit = fieldInsn(opcode = opcode, owner = null, name = name, type = null)

    public fun fieldInsn(
        opcode: Int? = null,
        owner: InternalName? = null,
        name: String? = null,
        type: TypeDescriptor? = null,
    ) {
        steps += { insn ->
            insn is FieldInsnNode && matchesField(insn, opcode, owner, name, type)
        }
    }

    public fun fieldInsn(
        field: FieldRef,
        opcode: Int? = null,
    ): Unit = fieldInsn(opcode = opcode, owner = field.owner, name = field.name, type = field.type)

    /** Matches a [FieldInsnNode] belonging to [Owner] of field type [Type]. */
    @JvmName("fieldInsnTyped")
    public inline fun <reified Owner : Any, reified Type> fieldInsn(
        opcode: Int? = null,
        name: String? = null,
    ): Unit =
        fieldInsn(opcode = opcode, owner = InternalName.of<Owner>(), name = name, type = TypeDescriptor.of<Type>())

    public fun methodInsn(
        opcode: Int? = null,
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ): Unit = methodInsn(opcode = opcode, owner = null, name = name, descriptor = descriptor)

    public fun methodInsn(
        opcode: Int? = null,
        owner: InternalName? = null,
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ) {
        steps += { insn ->
            insn is MethodInsnNode && matchesMethod(insn, opcode, owner, name, descriptor)
        }
    }

    public fun methodInsn(
        method: MethodRef,
        opcode: Int? = null,
    ): Unit = methodInsn(opcode = opcode, owner = method.owner, name = method.name, descriptor = method.descriptor)

    /** Matches a [MethodInsnNode] belonging to [Owner]. */
    @JvmName("methodInsnTyped")
    public inline fun <reified Owner : Any> methodInsn(
        opcode: Int? = null,
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ): Unit = methodInsn(opcode = opcode, owner = InternalName.of<Owner>(), name = name, descriptor = descriptor)

    public fun invokeDynamicInsn(
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ) {
        steps += { insn ->
            insn is InvokeDynamicInsnNode &&
                (name == null || insn.name == name) &&
                (descriptor == null || insn.desc == descriptor.value)
        }
    }

    internal fun build(): InsnPattern = InsnPattern(steps.toList(), captures.toMap())
}

/** Builds an [InsnPattern] using [InsnPatternBuilder]. */
@OptIn(ExperimentalContracts::class)
public fun insnPattern(block: InsnPatternBuilder.() -> Unit): InsnPattern {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return InsnPatternBuilder().apply(block).build()
}

/** Finds the first match of [pattern] in this [InsnList], obeying [boundary] (default [MatchBoundary.Label]). */
public fun InsnList.findFirstMatch(
    pattern: InsnPattern,
    boundary: MatchBoundary = MatchBoundary.Label,
): InsnMatch? {
    val blockedLabels = if (boundary == MatchBoundary.BasicBlock) collectControlFlowLabels(null) else null
    return findFirstMatchWithPolicy(pattern, blockedLabels, boundary)
}

/** Finds the first match of an inline [pattern] in this [InsnList], obeying [boundary]. */
@OptIn(ExperimentalContracts::class)
public fun InsnList.findFirstMatch(
    boundary: MatchBoundary = MatchBoundary.Label,
    pattern: InsnPatternBuilder.() -> Unit,
): InsnMatch? {
    contract { callsInPlace(pattern, InvocationKind.EXACTLY_ONCE) }
    return findFirstMatch(insnPattern(pattern), boundary)
}

/** Finds all matches of [pattern] in this [InsnList], obeying [boundary] (default [MatchBoundary.Label]). */
public fun InsnList.findMatches(
    pattern: InsnPattern,
    allowOverlapping: Boolean = false,
    boundary: MatchBoundary = MatchBoundary.Label,
): List<InsnMatch> {
    val blockedLabels = if (boundary == MatchBoundary.BasicBlock) collectControlFlowLabels(null) else null
    return findMatchesWithPolicy(pattern, allowOverlapping, blockedLabels, boundary)
}

/** Finds all matches of an inline [pattern] in this [InsnList], obeying [boundary]. */
@OptIn(ExperimentalContracts::class)
public fun InsnList.findMatches(
    allowOverlapping: Boolean = false,
    boundary: MatchBoundary = MatchBoundary.Label,
    pattern: InsnPatternBuilder.() -> Unit,
): List<InsnMatch> {
    contract { callsInPlace(pattern, InvocationKind.EXACTLY_ONCE) }
    return findMatches(insnPattern(pattern), allowOverlapping, boundary)
}

/** Removes non-overlapping matches and returns the number removed. */
public fun InsnList.removeAllMatches(
    pattern: InsnPattern,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    boundary: MatchBoundary = MatchBoundary.Label,
): Int = replaceAllMatches(pattern, preservation, boundary) { InsnList() }

/**
 * Replaces every non-overlapping match of [pattern] using [transform] (skipping matches where [transform] returns
 * `null`) and returns the number of replacements applied.
 */
public fun InsnList.replaceAllMatches(
    pattern: InsnPattern,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    boundary: MatchBoundary = MatchBoundary.Label,
    transform: (InsnMatch) -> InsnList?,
): Int =
    applyReplacements(
        matches = findMatches(pattern, allowOverlapping = false, boundary = boundary),
        preservation = preservation,
        transform = transform,
    )

/**
 * Rewrites every non-overlapping match of [pattern] in this [InsnList] using [CodeEmitter] and returns the number of
 * replacements applied.
 */
public fun InsnList.rewriteAllMatches(
    pattern: InsnPattern,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    boundary: MatchBoundary = MatchBoundary.Label,
    emit: CodeEmitter.(InsnMatch) -> Unit,
): Int =
    replaceAllMatches(pattern, preservation, boundary) { match ->
        buildInsnList { emit(match) }
    }

/** Finds the first match of [pattern] in this [MethodNode], obeying [boundary] (default [MatchBoundary.BasicBlock]). */
public fun MethodNode.findFirstMatch(
    pattern: InsnPattern,
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
): InsnMatch? {
    val blockedLabels = if (boundary == MatchBoundary.BasicBlock) instructions.collectControlFlowLabels(this) else null
    return instructions.findFirstMatchWithPolicy(pattern, blockedLabels, boundary)
}

/** Finds the first match of an inline [pattern] in this [MethodNode], obeying [boundary]. */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.findFirstMatch(
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
    pattern: InsnPatternBuilder.() -> Unit,
): InsnMatch? {
    contract { callsInPlace(pattern, InvocationKind.EXACTLY_ONCE) }
    return findFirstMatch(insnPattern(pattern), boundary)
}

/** Finds all matches of [pattern] in this [MethodNode], obeying [boundary] (default [MatchBoundary.BasicBlock]). */
public fun MethodNode.findMatches(
    pattern: InsnPattern,
    allowOverlapping: Boolean = false,
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
): List<InsnMatch> {
    val blockedLabels = if (boundary == MatchBoundary.BasicBlock) instructions.collectControlFlowLabels(this) else null
    return instructions.findMatchesWithPolicy(pattern, allowOverlapping, blockedLabels, boundary)
}

/** Finds all matches of an inline [pattern] in this [MethodNode], obeying [boundary]. */
@OptIn(ExperimentalContracts::class)
public fun MethodNode.findMatches(
    allowOverlapping: Boolean = false,
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
    pattern: InsnPatternBuilder.() -> Unit,
): List<InsnMatch> {
    contract { callsInPlace(pattern, InvocationKind.EXACTLY_ONCE) }
    return findMatches(insnPattern(pattern), allowOverlapping, boundary)
}

/** Removes non-overlapping matches and returns the number removed. */
public fun MethodNode.removeAllMatches(
    pattern: InsnPattern,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
): Int = replaceAllMatches(pattern, preservation, boundary) { InsnList() }

/**
 * Replaces every non-overlapping match of [pattern] in this [MethodNode] using [transform] (skipping matches where
 * [transform] returns `null`) and returns the number of replacements applied.
 */
public fun MethodNode.replaceAllMatches(
    pattern: InsnPattern,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
    transform: (InsnMatch) -> InsnList?,
): Int =
    instructions.applyReplacements(
        matches = findMatches(pattern, allowOverlapping = false, boundary = boundary),
        preservation = preservation,
        transform = transform,
    )

/**
 * Rewrites every non-overlapping match of [pattern] in this [MethodNode] using [CodeEmitter] and returns the number of
 * replacements applied.
 */
public fun MethodNode.rewriteAllMatches(
    pattern: InsnPattern,
    preservation: RangePreservation = RangePreservation.LabelsAndFrames,
    boundary: MatchBoundary = MatchBoundary.BasicBlock,
    emit: CodeEmitter.(InsnMatch) -> Unit,
): Int =
    replaceAllMatches(pattern, preservation, boundary) { match ->
        buildInsnList { emit(match) }
    }

private fun InsnList.applyReplacements(
    matches: List<InsnMatch>,
    preservation: RangePreservation,
    transform: (InsnMatch) -> InsnList?,
): Int {
    var count = 0
    for (match in matches) {
        val replacement = transform(match) ?: continue
        replaceRange(
            first = match.first,
            last = match.last,
            replacement = replacement,
            preservation = preservation,
        )
        count++
    }
    return count
}

private fun InsnList.findFirstMatchWithPolicy(
    pattern: InsnPattern,
    blockedLabels: Set<LabelNode>?,
    boundary: MatchBoundary,
): InsnMatch? {
    var cursor = firstRealInsn
    var found: InsnMatch? = null
    while (found == null && cursor != null) {
        found = tryMatchAt(cursor, pattern, blockedLabels, boundary)
        cursor = cursor.nextRealInsn
    }
    return found
}

private fun InsnList.findMatchesWithPolicy(
    pattern: InsnPattern,
    allowOverlapping: Boolean,
    blockedLabels: Set<LabelNode>?,
    boundary: MatchBoundary,
): List<InsnMatch> {
    val matches = ArrayList<InsnMatch>()
    var cursor = firstRealInsn
    while (cursor != null) {
        val matched = tryMatchAt(cursor, pattern, blockedLabels, boundary)
        if (matched != null) {
            matches += matched
            cursor = if (allowOverlapping) cursor.nextRealInsn else matched.last.nextRealInsn
        } else {
            cursor = cursor.nextRealInsn
        }
    }
    return matches
}

private fun tryMatchAt(
    start: AbstractInsnNode,
    pattern: InsnPattern,
    blockedLabels: Set<LabelNode>?,
    boundary: MatchBoundary,
): InsnMatch? {
    val predicates = pattern.predicates
    val matched = ArrayList<AbstractInsnNode>(predicates.size)
    var cursor: AbstractInsnNode? = start
    var allMatched = true
    var index = 0
    while (allMatched && index < predicates.size) {
        val node = cursor
        if (node == null || !predicates[index](node)) {
            allMatched = false
        } else {
            matched += node
            index++
            if (index < predicates.size) {
                val nextNode = node.nextRealInsn
                if (nextNode == null || !canCrossGap(node, nextNode, blockedLabels, boundary)) {
                    allMatched = false
                } else {
                    cursor = nextNode
                }
            }
        }
    }
    return if (allMatched) InsnMatch(matched, pattern.captureRanges) else null
}

private fun canCrossGap(
    after: AbstractInsnNode,
    before: AbstractInsnNode,
    blockedLabels: Set<LabelNode>?,
    boundary: MatchBoundary,
): Boolean {
    if (boundary == MatchBoundary.Unrestricted) {
        return true
    }
    var canCross = true
    var current: AbstractInsnNode? = after.next
    while (canCross && current != null && current !== before) {
        if (isBoundaryNode(current, blockedLabels, boundary)) {
            canCross = false
        }
        current = current.next
    }
    return canCross
}

private fun isBoundaryNode(
    node: AbstractInsnNode,
    blockedLabels: Set<LabelNode>?,
    boundary: MatchBoundary,
): Boolean =
    when (node) {
        is FrameNode -> true
        is LabelNode -> boundary == MatchBoundary.Label || blockedLabels == null || node in blockedLabels
        else -> false
    }

private fun InsnList.collectControlFlowLabels(methodNode: MethodNode?): Set<LabelNode> {
    val labels = HashSet<LabelNode>()
    var current = first
    while (current != null) {
        when (current) {
            is JumpInsnNode -> {
                labels.add(current.label)
            }

            is TableSwitchInsnNode -> {
                labels.add(current.dflt)
                labels.addAll(current.labels)
            }

            is LookupSwitchInsnNode -> {
                labels.add(current.dflt)
                labels.addAll(current.labels)
            }
        }
        current = current.next
    }
    if (methodNode != null) {
        for (block in methodNode.tryCatchBlocks.orEmpty()) {
            block.start?.let(labels::add)
            block.end?.let(labels::add)
            block.handler?.let(labels::add)
        }
    }
    return labels
}

private fun matchesField(
    insn: FieldInsnNode,
    opcode: Int?,
    owner: InternalName?,
    name: String?,
    type: TypeDescriptor?,
): Boolean {
    val opOk = opcode == null || insn.opcode == opcode
    val ownerOk = owner == null || insn.owner == owner.value
    val nameOk = name == null || insn.name == name
    val typeOk = type == null || insn.desc == type.value
    return opOk && ownerOk && nameOk && typeOk
}

private fun matchesMethod(
    insn: MethodInsnNode,
    opcode: Int?,
    owner: InternalName?,
    name: String?,
    descriptor: MethodDescriptor?,
): Boolean {
    val opOk = opcode == null || insn.opcode == opcode
    val ownerOk = owner == null || insn.owner == owner.value
    val nameOk = name == null || insn.name == name
    val descOk = descriptor == null || insn.desc == descriptor.value
    return opOk && ownerOk && nameOk && descOk
}
