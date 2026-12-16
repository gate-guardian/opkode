package dev.gateguardian.opkode.util

import org.objectweb.asm.tree.AbstractInsnNode
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.util.Textifier
import org.objectweb.asm.util.TraceClassVisitor
import org.objectweb.asm.util.TraceMethodVisitor
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Renders this single instruction node (including its label/frame pseudo-nodes) via [Textifier] —
 * a debug `preview()` counterpart for tree-side bytecode, without wiring up visitors.
 */
public fun AbstractInsnNode.toText(): String {
    val textifier = Textifier()
    this.accept(TraceMethodVisitor(textifier))
    return renderTextifier(textifier)
}

/**
 * Renders this instruction list via [Textifier].
 */
public fun InsnList.toText(): String {
    val textifier = Textifier()
    this.accept(TraceMethodVisitor(textifier))
    return renderTextifier(textifier)
}

/**
 * Renders this method node (signature, attributes, instructions, try/catch blocks) via [Textifier].
 */
public fun MethodNode.toText(): String {
    val textifier = Textifier()
    // `accept` skips `visitMethod`, so feed the declaration line explicitly to include the signature.
    textifier.visitMethod(access, name, desc, signature, exceptions.toTypedArray())
    this.accept(TraceMethodVisitor(textifier))
    return renderTextifier(textifier)
}

/**
 * Renders this whole class node via [Textifier] (equivalent to `javap -v`-style text output).
 */
public fun ClassNode.toText(): String {
    val sw = StringWriter()
    this.accept(TraceClassVisitor(null, Textifier(), PrintWriter(sw)))
    return sw.toString()
}

private fun renderTextifier(textifier: Textifier): String {
    val sw = StringWriter()
    textifier.print(PrintWriter(sw))
    return sw.toString()
}
