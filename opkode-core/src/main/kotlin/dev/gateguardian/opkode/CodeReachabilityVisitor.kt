package dev.gateguardian.opkode

import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.util.IdentityHashMap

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

    /**
     * Count of real instructions emitted so far (frames, labels, line numbers, and metadata
     * do not count). `-1`-capable consumers use this to detect empty instruction ranges.
     */
    var emittedInsnCount: Int = 0
        private set

    private val targetedLabels = HashSet<Label>()

    private val finallyRegions = ArrayDeque<FinallyRegion>()

    private val labelMarkIndex = IdentityHashMap<Label, Int>()

    /**
     * Monotonic sequence bumped on every instruction and label mark, so a label marked
     * immediately before a region opens and a label marked at the region's first position
     * are always distinguishable (unlike [emittedInsnCount], which labels do not advance).
     */
    private var eventSeq = 0

    /**
     * Opens a `try { } finally { }` region covering subsequently emitted code. While open,
     * `xRETURN` instructions and backward `GOTO` escapes trigger an inlined copy of the
     * finally body before the exit instruction (javac-style); unresolved forward jumps are
     * validated as non-escaping at [popFinallyRegion].
     */
    fun pushFinallyRegion(body: () -> Unit): FinallyRegion {
        val region = FinallyRegion(body, eventSeq)
        finallyRegions.addLast(region)
        return region
    }

    fun popFinallyRegion(region: FinallyRegion) {
        check(finallyRegions.lastOrNull() === region) { "Finally region closed out of order" }
        require(region.pendingForwardLabels.isEmpty()) {
            "goto from a try-finally body escapes the region; the finally copy cannot be " +
                "injected for a label marked outside — restructure (e.g. hoist the work or " +
                "use a flag local)"
        }
        finallyRegions.removeLast()
    }

    /**
     * Emits pending finally copies for every enclosing region, innermost first (matching
     * javac's duplication order for `return` crossing nested try-finally regions).
     */
    private fun emitPendingFinally() {
        for (region in finallyRegions.reversed()) {
            if (!region.executing) {
                region.emitCopy()
            }
        }
    }

    /**
     * Handles a jump inside an open finally region: backward `GOTO`s to labels marked before
     * the region escape it and get finally copies injected; conditional-jump escapes are
     * rejected outright (the copy cannot be made path-conditional); forward jumps to unmarked
     * labels are recorded per region and resolved at [recordMark]/[popFinallyRegion].
     */
    private fun checkJumpEscape(
        opcode: Int,
        label: Label,
    ) {
        if (finallyRegions.isEmpty()) {
            return
        }
        val markIndex = labelMarkIndex[label]
        val escapees = ArrayList<FinallyRegion>()
        for (region in finallyRegions.reversed()) {
            when {
                markIndex == null -> region.pendingForwardLabels.add(label)
                markIndex < region.startSeq -> escapees.add(region)
                else -> break
            }
        }
        if (escapees.isEmpty()) {
            return
        }
        require(opcode == Opcodes.GOTO) {
            "conditional jump escapes a try-finally region; the finally copy cannot be made " +
                "path-conditional — restructure the control flow"
        }
        for (region in escapees) {
            if (!region.executing) {
                region.emitCopy()
            }
        }
    }

    /**
     * Switch targets are multi-way conditional jumps: any target escaping a finally region is
     * rejected (no path-conditional injection), unmarked targets are recorded as pending.
     */
    private fun checkSwitchEscape(labels: List<Label>) {
        if (finallyRegions.isEmpty()) {
            return
        }
        for (label in labels) {
            val markIndex = labelMarkIndex[label]
            for (region in finallyRegions.reversed()) {
                when {
                    markIndex == null -> {
                        region.pendingForwardLabels.add(label)
                    }

                    markIndex < region.startSeq -> {
                        throw IllegalArgumentException(
                            "switch target escapes a try-finally region; the finally copy " +
                                "cannot be made path-conditional — restructure the control flow",
                        )
                    }

                    else -> {
                        break
                    }
                }
            }
        }
    }

    private fun recordMark(label: Label) {
        if (label !in labelMarkIndex) {
            labelMarkIndex[label] = eventSeq
        }
        eventSeq++
        for (region in finallyRegions) {
            region.pendingForwardLabels.remove(label)
        }
    }

    private fun onInsn() {
        emittedInsnCount++
        eventSeq++
        ensureCodeStarted()
    }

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
        recordMark(label)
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
        if (opcode in Opcodes.IRETURN..Opcodes.RETURN) {
            emitPendingFinally()
        }
        onInsn()
        super.visitInsn(opcode)
        if (opcode in Opcodes.IRETURN..Opcodes.RETURN || opcode == Opcodes.ATHROW) {
            isReachable = false
        }
    }

    override fun visitIntInsn(
        opcode: Int,
        operand: Int,
    ) {
        onInsn()
        super.visitIntInsn(opcode, operand)
    }

    override fun visitVarInsn(
        opcode: Int,
        varIndex: Int,
    ) {
        onInsn()
        super.visitVarInsn(opcode, varIndex)
    }

    override fun visitTypeInsn(
        opcode: Int,
        type: String,
    ) {
        onInsn()
        super.visitTypeInsn(opcode, type)
    }

    override fun visitFieldInsn(
        opcode: Int,
        owner: String,
        name: String,
        descriptor: String,
    ) {
        onInsn()
        super.visitFieldInsn(opcode, owner, name, descriptor)
    }

    override fun visitMethodInsn(
        opcode: Int,
        owner: String,
        name: String,
        descriptor: String,
        isInterface: Boolean,
    ) {
        onInsn()
        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
    }

    override fun visitInvokeDynamicInsn(
        name: String,
        descriptor: String,
        bootstrapMethodHandle: Handle,
        vararg bootstrapMethodArguments: Any,
    ) {
        onInsn()
        super.visitInvokeDynamicInsn(name, descriptor, bootstrapMethodHandle, *bootstrapMethodArguments)
    }

    override fun visitJumpInsn(
        opcode: Int,
        label: Label,
    ) {
        checkJumpEscape(opcode, label)
        onInsn()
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
        recordMark(label)
        isReachable = true
    }

    override fun visitLdcInsn(value: Any) {
        onInsn()
        super.visitLdcInsn(value)
    }

    override fun visitIincInsn(
        varIndex: Int,
        increment: Int,
    ) {
        onInsn()
        super.visitIincInsn(varIndex, increment)
    }

    override fun visitTableSwitchInsn(
        min: Int,
        max: Int,
        dflt: Label,
        vararg labels: Label,
    ) {
        checkSwitchEscape(listOf(dflt) + labels.asList())
        onInsn()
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
        checkSwitchEscape(listOf(dflt) + labels.asList())
        onInsn()
        super.visitLookupSwitchInsn(dflt, keys, labels)
        targetedLabels.add(dflt)
        targetedLabels.addAll(labels)
        isReachable = false
    }

    override fun visitMultiANewArrayInsn(
        descriptor: String,
        numDimensions: Int,
    ) {
        onInsn()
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

/**
 * A `try { } finally { }` region being emitted, tracked so exit instructions inside it run an
 * inlined copy of the finally body first. [executing] suppresses self-interception while a
 * copy is mid-flight — a `return` inside the finally body skips this region (outer regions
 * still fire, matching javac).
 *
 * [pendingForwardLabels] holds `goto`/`jumpIf` targets not yet marked anywhere; a mark inside
 * the region resolves them as internal, and any left over at region close are proven escapes
 * that cannot be retroactively patched — the region close rejects them.
 */
internal class FinallyRegion(
    private val body: () -> Unit,
    val startSeq: Int,
) {
    var executing = false
        private set

    val pendingForwardLabels = LinkedHashSet<Label>()

    fun emitCopy() {
        check(!executing)
        executing = true
        try {
            body()
        } finally {
            executing = false
        }
    }
}
