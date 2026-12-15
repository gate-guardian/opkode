@file:JvmName("JsrInlining")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.model.ClassVersion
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
 * Inlines `JSR`/`RET` subroutines in this [MethodNode] using ASM `JSRInlinerAdapter` if present,
 * returning `true` when rewriting occurred.
 *
 * Requires `org.ow2.asm:asm-commons` on the runtime classpath when `JSR`/`RET` instructions are
 * present; [hasJsrOrRet] works without `asm-commons`.
 */
public fun MethodNode.inlineJsrIfNeeded(): Boolean {
    if (!hasJsrOrRet()) {
        return false
    }
    return try {
        JsrInlinerBridge.inline(this)
        true
    } catch (ex: NoClassDefFoundError) {
        throw IllegalStateException(
            "inlineJsrIfNeeded() requires 'org.ow2.asm:asm-commons' on the runtime classpath.",
            ex,
        )
    }
}

private object JsrInlinerBridge {
    fun inline(method: MethodNode) {
        val exceptionArray = method.exceptions?.toTypedArray()
        val target =
            MethodNode(
                Opcodes.ASM9,
                method.access,
                method.name,
                method.desc,
                method.signature,
                exceptionArray,
            )
        val inliner =
            JSRInlinerAdapter(
                target,
                method.access,
                method.name,
                method.desc,
                method.signature,
                exceptionArray,
            )
        method.accept(inliner)
        method.instructions = target.instructions
        method.tryCatchBlocks = target.tryCatchBlocks
        method.localVariables = target.localVariables
        method.visibleLocalVariableAnnotations = target.visibleLocalVariableAnnotations
        method.invisibleLocalVariableAnnotations = target.invisibleLocalVariableAnnotations
        method.maxStack = target.maxStack
        method.maxLocals = target.maxLocals
    }
}

/**
 * Inlines `JSR`/`RET` subroutines across all methods in this [ClassNode], optionally upgrading
 * classfile major versions older than Java 6 (`V1_6`) to `V1_6` when rewriting occurs.
 *
 * Requires `org.ow2.asm:asm-commons` on the runtime classpath when any method contains `JSR`/`RET`.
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
