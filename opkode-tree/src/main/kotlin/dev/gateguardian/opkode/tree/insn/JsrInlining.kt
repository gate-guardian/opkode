@file:JvmName("JsrInlining")

package dev.gateguardian.opkode.tree.insn

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.tree.node.classVersion
import org.objectweb.asm.Opcodes
import org.objectweb.asm.commons.JSRInlinerAdapter
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.MethodNode

/**
 * Returns `true` if this [MethodNode] contains any `JSR` or `RET` instructions.
 */
public fun MethodNode.hasJsrOrRet(): Boolean =
    instructions.anyRealInsn { it.opcode == Opcodes.JSR || it.opcode == Opcodes.RET }

/**
 * Inlines `JSR`/`RET` subroutines in this [MethodNode] using ASM [JSRInlinerAdapter] if present,
 * returning `true` when rewriting occurred.
 */
public fun MethodNode.inlineJsrIfNeeded(): Boolean {
    if (!hasJsrOrRet()) {
        return false
    }
    val exceptionArray = exceptions?.toTypedArray()
    val target = MethodNode(Opcodes.ASM9, access, name, desc, signature, exceptionArray)
    val inliner = JSRInlinerAdapter(target, access, name, desc, signature, exceptionArray)
    accept(inliner)
    instructions = target.instructions
    tryCatchBlocks = target.tryCatchBlocks
    localVariables = target.localVariables
    visibleLocalVariableAnnotations = target.visibleLocalVariableAnnotations
    invisibleLocalVariableAnnotations = target.invisibleLocalVariableAnnotations
    maxStack = target.maxStack
    maxLocals = target.maxLocals
    return true
}

/**
 * Inlines `JSR`/`RET` subroutines across all methods in this [ClassNode], optionally upgrading
 * classfile major versions older than Java 6 (`V1_6`) to `V1_6` when rewriting occurs.
 */
public fun ClassNode.inlineJsrIfNeeded(upgradeMinimumVersionToJava6: Boolean = false): Boolean {
    var inlinedAny = false
    for (method in methods.orEmpty()) {
        if (method.inlineJsrIfNeeded()) {
            inlinedAny = true
        }
    }
    val needsUpgrade =
        inlinedAny &&
            upgradeMinimumVersionToJava6 &&
            classVersion.major < ClassVersion.Java6.major
    if (needsUpgrade) {
        classVersion = ClassVersion.Java6
    }
    return inlinedAny
}
