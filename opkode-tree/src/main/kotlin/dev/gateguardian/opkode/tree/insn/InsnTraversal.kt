@file:JvmName("InsnLists")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree.insn

import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.IntInsnNode
import org.objectweb.asm.tree.LdcInsnNode

private const val ICONST_THREE: Int = 3
private const val ICONST_FOUR: Int = 4
private const val ICONST_FIVE: Int = 5

/**
 * Whether this node represents a real JVM bytecode instruction (`opcode >= 0`) rather than a
 * pseudo-node such as `LabelNode`, `LineNumberNode`, or `FrameNode`.
 */
public val AbstractInsnNode.isRealInsn: Boolean
    get() = opcode >= 0

/**
 * Returns the next real bytecode instruction after this node, skipping pseudo-nodes.
 */
public val AbstractInsnNode.nextRealInsn: AbstractInsnNode?
    get() {
        var cursor = next
        while (cursor != null && !cursor.isRealInsn) {
            cursor = cursor.next
        }
        return cursor
    }

/**
 * Returns the previous real bytecode instruction before this node, skipping pseudo-nodes.
 */
public val AbstractInsnNode.previousRealInsn: AbstractInsnNode?
    get() {
        var cursor = previous
        while (cursor != null && !cursor.isRealInsn) {
            cursor = cursor.previous
        }
        return cursor
    }

/**
 * Extracts an `int` constant from `ICONST_M1..ICONST_5`, `BIPUSH`, `SIPUSH`, or `LDC Int`.
 */
public fun AbstractInsnNode.intConstantOrNull(): Int? =
    when (opcode) {
        Opcodes.ICONST_M1 -> -1
        Opcodes.ICONST_0 -> 0
        Opcodes.ICONST_1 -> 1
        Opcodes.ICONST_2 -> 2
        Opcodes.ICONST_3 -> ICONST_THREE
        Opcodes.ICONST_4 -> ICONST_FOUR
        Opcodes.ICONST_5 -> ICONST_FIVE
        Opcodes.BIPUSH, Opcodes.SIPUSH -> (this as IntInsnNode).operand
        Opcodes.LDC -> (this as LdcInsnNode).cst as? Int
        else -> null
    }

/**
 * Extracts a `long` constant from `LCONST_0`, `LCONST_1`, or `LDC Long`.
 */
public fun AbstractInsnNode.longConstantOrNull(): Long? =
    when (opcode) {
        Opcodes.LCONST_0 -> 0L
        Opcodes.LCONST_1 -> 1L
        Opcodes.LDC -> (this as LdcInsnNode).cst as? Long
        else -> null
    }

/**
 * Extracts a `float` constant from `FCONST_0..FCONST_2` or `LDC Float`.
 */
public fun AbstractInsnNode.floatConstantOrNull(): Float? =
    when (opcode) {
        Opcodes.FCONST_0 -> 0.0f
        Opcodes.FCONST_1 -> 1.0f
        Opcodes.FCONST_2 -> 2.0f
        Opcodes.LDC -> (this as LdcInsnNode).cst as? Float
        else -> null
    }

/**
 * Extracts a `double` constant from `DCONST_0`, `DCONST_1`, or `LDC Double`.
 */
public fun AbstractInsnNode.doubleConstantOrNull(): Double? =
    when (opcode) {
        Opcodes.DCONST_0 -> 0.0
        Opcodes.DCONST_1 -> 1.0
        Opcodes.LDC -> (this as LdcInsnNode).cst as? Double
        else -> null
    }

/**
 * Extracts a `String` constant from `LDC String`.
 */
public fun AbstractInsnNode.stringConstantOrNull(): String? =
    if (opcode == Opcodes.LDC) (this as LdcInsnNode).cst as? String else null

/**
 * Extracts any non-null constant value (`Int`, `Long`, `Float`, `Double`, `String`, ASM `Type`,
 * `Handle`, or `ConstantDynamic`) pushed by this instruction, or `null` otherwise.
 */
public fun AbstractInsnNode.constantValueOrNull(): Any? =
    intConstantOrNull()
        ?: longConstantOrNull()
        ?: floatConstantOrNull()
        ?: doubleConstantOrNull()
        ?: (this as? LdcInsnNode)?.cst

/**
 * Returns a [Sequence] iterating over all nodes in this [InsnList].
 */
public fun InsnList.asSequence(): Sequence<AbstractInsnNode> = generateSequence(first) { it.next }

/**
 * Returns a [Sequence] iterating only over real bytecode instructions (`opcode >= 0`).
 */
public fun InsnList.realInsns(): Sequence<AbstractInsnNode> = asSequence().filter { it.isRealInsn }

/**
 * Returns the first real instruction in this [InsnList], or `null` if none exists.
 */
public val InsnList.firstRealInsn: AbstractInsnNode?
    get() {
        val head = first
        return if (head == null || head.isRealInsn) head else head.nextRealInsn
    }

/**
 * Returns the last real instruction in this [InsnList], or `null` if none exists.
 */
public val InsnList.lastRealInsn: AbstractInsnNode?
    get() {
        val tail = last
        return if (tail == null || tail.isRealInsn) tail else tail.previousRealInsn
    }

/**
 * Counts the number of real bytecode instructions in this [InsnList].
 */
public val InsnList.realInsnCount: Int
    get() {
        var count = 0
        forEachRealInsn { count++ }
        return count
    }

/**
 * Iterates over every real instruction, pre-fetching `current.next` so [action] can safely remove
 * or replace the current instruction in place.
 */
public inline fun InsnList.forEachRealInsn(action: (AbstractInsnNode) -> Unit) {
    var current = first
    while (current != null) {
        val nextNode = current.next
        if (current.isRealInsn) {
            action(current)
        }
        current = nextNode
    }
}

/**
 * Returns `true` if any real instruction matches [predicate].
 */
public inline fun InsnList.anyRealInsn(predicate: (AbstractInsnNode) -> Boolean): Boolean {
    var matched = false
    var current = first
    while (!matched && current != null) {
        if (current.isRealInsn && predicate(current)) {
            matched = true
        }
        current = current.next
    }
    return matched
}

/**
 * Returns `true` if all real instructions match [predicate].
 */
public inline fun InsnList.allRealInsns(predicate: (AbstractInsnNode) -> Boolean): Boolean {
    var allMatch = true
    var current = first
    while (allMatch && current != null) {
        if (current.isRealInsn && !predicate(current)) {
            allMatch = false
        }
        current = current.next
    }
    return allMatch
}

/**
 * Returns the first real instruction matching [predicate], or `null` if none matches.
 */
public inline fun InsnList.firstRealInsnOrNull(
    predicate: (AbstractInsnNode) -> Boolean = { true },
): AbstractInsnNode? {
    var found: AbstractInsnNode? = null
    var current = first
    while (found == null && current != null) {
        if (current.isRealInsn && predicate(current)) {
            found = current
        }
        current = current.next
    }
    return found
}

/**
 * Returns a [Sequence] of real instructions that are instances of [T].
 */
public inline fun <reified T : AbstractInsnNode> InsnList.realInsnsOfType(): Sequence<T> =
    realInsns().filterIsInstance<T>()

/**
 * Mutation-safe iteration over every real instruction of subtype [T], pre-fetching `current.next`.
 */
public inline fun <reified T : AbstractInsnNode> InsnList.forEachInsnOfType(action: (T) -> Unit) {
    forEachRealInsn { node ->
        if (node is T) {
            action(node)
        }
    }
}

/**
 * Returns the first real instruction of subtype [T] matching [predicate], or `null` if none matches.
 */
public inline fun <reified T : AbstractInsnNode> InsnList.firstInsnOfTypeOrNull(
    predicate: (T) -> Boolean = { true },
): T? {
    var found: T? = null
    var current = first
    while (found == null && current != null) {
        if (current.isRealInsn && current is T && predicate(current)) {
            found = current
        }
        current = current.next
    }
    return found
}
