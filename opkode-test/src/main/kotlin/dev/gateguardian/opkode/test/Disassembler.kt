@file:JvmName("Disassemblers")

package dev.gateguardian.opkode.test

import org.objectweb.asm.ClassReader
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.util.ASMifier
import org.objectweb.asm.util.Textifier
import org.objectweb.asm.util.TraceClassVisitor
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Disassembles these JVM classfile bytes into human-readable ASM [Textifier] output.
 */
public fun ByteArray.disassemble(parsingOptions: Int = 0): String {
    val buffer = StringWriter()
    PrintWriter(buffer).use { pw ->
        ClassReader(this).accept(TraceClassVisitor(null, Textifier(), pw), parsingOptions)
    }
    return buffer.toString()
}

/**
 * Disassembles this [ClassNode] into human-readable ASM [Textifier] output.
 */
public fun ClassNode.disassemble(): String {
    val buffer = StringWriter()
    PrintWriter(buffer).use { pw ->
        accept(TraceClassVisitor(null, Textifier(), pw))
    }
    return buffer.toString()
}

/**
 * Renders these JVM classfile bytes as Java ASM [ASMifier] API source code.
 */
public fun ByteArray.toAsmifierSource(parsingOptions: Int = 0): String {
    val buffer = StringWriter()
    PrintWriter(buffer).use { pw ->
        ClassReader(this).accept(TraceClassVisitor(null, ASMifier(), pw), parsingOptions)
    }
    return buffer.toString()
}

/**
 * Renders this [ClassNode] as Java ASM [ASMifier] API source code.
 */
public fun ClassNode.toAsmifierSource(): String {
    val buffer = StringWriter()
    PrintWriter(buffer).use { pw ->
        accept(TraceClassVisitor(null, ASMifier(), pw))
    }
    return buffer.toString()
}
