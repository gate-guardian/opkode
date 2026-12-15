package dev.gateguardian.opkode

import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * Delegating [MethodVisitor] tracking basic-block reachability and branch target labels so
 * structured control flow can omit unreachable trailing `GOTO` instructions.
 *
 * When [startLabel] is non-null (used by `MethodBuilder`), `visitCode()` and [startLabel] are
 * emitted lazily on the first code-section event so method/parameter annotations can still be
 * declared first inside the builder block.
 */
@Suppress("TooManyFunctions")
internal class CodeReachabilityVisitor(
    delegate: MethodVisitor,
    private val startLabel: Label? = null,
) : MethodVisitor(Opcodes.ASM9, delegate) {
    var codeStarted: Boolean = startLabel == null
        private set

    var isReachable: Boolean = true
        private set

    private val targetedLabels = HashSet<Label>()

    fun ensureCodeStarted() {
        if (!codeStarted) {
            codeStarted = true
            super.visitCode()
            startLabel?.let { super.visitLabel(it) }
        }
    }

    fun visitMergeLabel(label: Label) {
        ensureCodeStarted()
        super.visitLabel(label)
        if (label in targetedLabels) {
            isReachable = true
        }
    }

    override fun visitCode() {
        if (!codeStarted) {
            codeStarted = true
            super.visitCode()
            startLabel?.let { super.visitLabel(it) }
        } else {
            super.visitCode()
        }
    }

    override fun visitFrame(
        type: Int,
        numLocal: Int,
        local: Array<out Any>?,
        numStack: Int,
        stack: Array<out Any>?,
    ) {
        ensureCodeStarted()
        super.visitFrame(type, numLocal, local, numStack, stack)
    }

    override fun visitInsn(opcode: Int) {
        ensureCodeStarted()
        super.visitInsn(opcode)
        if (opcode in Opcodes.IRETURN..Opcodes.RETURN || opcode == Opcodes.ATHROW) {
            isReachable = false
        }
    }

    override fun visitIntInsn(
        opcode: Int,
        operand: Int,
    ) {
        ensureCodeStarted()
        super.visitIntInsn(opcode, operand)
    }

    override fun visitVarInsn(
        opcode: Int,
        varIndex: Int,
    ) {
        ensureCodeStarted()
        super.visitVarInsn(opcode, varIndex)
    }

    override fun visitTypeInsn(
        opcode: Int,
        type: String,
    ) {
        ensureCodeStarted()
        super.visitTypeInsn(opcode, type)
    }

    override fun visitFieldInsn(
        opcode: Int,
        owner: String,
        name: String,
        descriptor: String,
    ) {
        ensureCodeStarted()
        super.visitFieldInsn(opcode, owner, name, descriptor)
    }

    override fun visitMethodInsn(
        opcode: Int,
        owner: String,
        name: String,
        descriptor: String,
        isInterface: Boolean,
    ) {
        ensureCodeStarted()
        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
    }

    override fun visitInvokeDynamicInsn(
        name: String,
        descriptor: String,
        bootstrapMethodHandle: Handle,
        vararg bootstrapMethodArguments: Any,
    ) {
        ensureCodeStarted()
        super.visitInvokeDynamicInsn(name, descriptor, bootstrapMethodHandle, *bootstrapMethodArguments)
    }

    override fun visitJumpInsn(
        opcode: Int,
        label: Label,
    ) {
        ensureCodeStarted()
        super.visitJumpInsn(opcode, label)
        targetedLabels.add(label)
        if (opcode == Opcodes.GOTO) {
            isReachable = false
        }
    }

    /**
     * Marks code as reachable unconditionally: backward jumps (loop backedges) visit their target
     * label before the jump is emitted, so the label is not yet in [targetedLabels] at this point.
     * The trade-off is that an untargeted label after `RETURN`/`ATHROW` also re-enables emission,
     * producing harmless dead instructions.
     */
    override fun visitLabel(label: Label) {
        ensureCodeStarted()
        super.visitLabel(label)
        isReachable = true
    }

    override fun visitLdcInsn(value: Any) {
        ensureCodeStarted()
        super.visitLdcInsn(value)
    }

    override fun visitIincInsn(
        varIndex: Int,
        increment: Int,
    ) {
        ensureCodeStarted()
        super.visitIincInsn(varIndex, increment)
    }

    override fun visitTableSwitchInsn(
        min: Int,
        max: Int,
        dflt: Label,
        vararg labels: Label,
    ) {
        ensureCodeStarted()
        super.visitTableSwitchInsn(min, max, dflt, *labels)
        targetedLabels.add(dflt)
        targetedLabels.addAll(labels)
        isReachable = false
    }

    override fun visitLookupSwitchInsn(
        dflt: Label,
        keys: IntArray,
        labels: Array<out Label>,
    ) {
        ensureCodeStarted()
        super.visitLookupSwitchInsn(dflt, keys, labels)
        targetedLabels.add(dflt)
        targetedLabels.addAll(labels)
        isReachable = false
    }

    override fun visitMultiANewArrayInsn(
        descriptor: String,
        numDimensions: Int,
    ) {
        ensureCodeStarted()
        super.visitMultiANewArrayInsn(descriptor, numDimensions)
    }

    override fun visitTryCatchBlock(
        start: Label,
        end: Label,
        handler: Label,
        type: String?,
    ) {
        ensureCodeStarted()
        super.visitTryCatchBlock(start, end, handler, type)
        targetedLabels.add(handler)
    }

    override fun visitLineNumber(
        line: Int,
        start: Label,
    ) {
        ensureCodeStarted()
        super.visitLineNumber(line, start)
    }
}
