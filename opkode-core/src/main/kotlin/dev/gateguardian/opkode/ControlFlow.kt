@file:JvmName("ControlFlow")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.requireClassName
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

private const val TABLE_HEADER_WORDS: Long = 4L
private const val LOOKUP_HEADER_WORDS: Long = 3L
private const val LOOKUP_ENTRY_WORDS: Long = 2L

/**
 * JVM comparison operators for conditional branches, unifying the operand-shape-specific opcode
 * families behind one vocabulary:
 *
 * - The six relational operators ([Eq], [Ne], [Lt], [Ge], [Gt], [Le]) test one `int` against zero
 *   (`IFEQ`..`IFLE`) in [jumpIf], compare two int-flavored operands directly (`IF_ICMPEQ`..) in
 *   `jumpIfCompare`, and compare `long`/`float`/`double` operands through `LCMP`/`FCMPx`/`DCMPx`
 *   plus a zero-test branch. [defaultNanGreater] carries the Java NaN-semantics default for
 *   floating-point comparisons.
 * - [IsNull]/[IsNonNull] test one reference against `null` (`IFNULL`/`IFNONNULL`).
 * - [RefSame]/[RefNotSame] compare two references by identity (`IF_ACMPEQ`/`IF_ACMPNE`).
 *
 * [opcode] is the direct branch opcode used by [jumpIf].
 */
public enum class Comparison(
    public val opcode: Int,
    internal val intBinaryOpcode: Int = 0,
    public val defaultNanGreater: Boolean = false,
) {
    Eq(Opcodes.IFEQ, Opcodes.IF_ICMPEQ),
    Ne(Opcodes.IFNE, Opcodes.IF_ICMPNE),
    Lt(Opcodes.IFLT, Opcodes.IF_ICMPLT, defaultNanGreater = true),
    Ge(Opcodes.IFGE, Opcodes.IF_ICMPGE),
    Gt(Opcodes.IFGT, Opcodes.IF_ICMPGT),
    Le(Opcodes.IFLE, Opcodes.IF_ICMPLE, defaultNanGreater = true),
    IsNull(Opcodes.IFNULL),
    IsNonNull(Opcodes.IFNONNULL),
    RefSame(Opcodes.IF_ACMPEQ),
    RefNotSame(Opcodes.IF_ACMPNE),
    ;

    /**
     * Whether this operator is one of the six relational operators valid for numeric comparisons.
     */
    public val isRelational: Boolean
        get() = intBinaryOpcode != 0

    /**
     * Returns the logically negated [Comparison] targeting the opposite branch.
     */
    @Suppress("CyclomaticComplexMethod")
    public operator fun not(): Comparison =
        when (this) {
            Eq -> Ne
            Ne -> Eq
            Lt -> Ge
            Ge -> Lt
            Gt -> Le
            Le -> Gt
            IsNull -> IsNonNull
            IsNonNull -> IsNull
            RefSame -> RefNotSame
            RefNotSame -> RefSame
        }

    public companion object {
        /** Alias for [Ne]: branches when the tested boolean/int is non-zero. */
        public val IsTrue: Comparison = Ne

        /** Alias for [Eq]: branches when the tested boolean/int is zero. */
        public val IsFalse: Comparison = Eq
    }
}

/**
 * Executes [thenBlock] when [comparison] succeeds, skipping past it otherwise.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThen(
    comparison: Comparison = Comparison.Ne,
    thenBlock: E.() -> Unit,
) {
    contract { callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE) }
    val endLabel = newLabel()
    jumpIf(!comparison, endLabel)
    thenBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when the two numeric operands of [type] on top of the operand stack
 * satisfy the relational [comparison], skipping past it otherwise.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThen(
    comparison: Comparison,
    type: TypeDescriptor,
    thenBlock: E.() -> Unit,
) {
    contract { callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE) }
    val endLabel = newLabel()
    jumpIfCompare(!comparison, type, endLabel)
    thenBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when [comparison] holds, or [elseBlock] otherwise, omitting any unreachable
 * trailing `GOTO` when [thenBlock] terminates abruptly.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThenElse(
    comparison: Comparison = Comparison.Ne,
    thenBlock: E.() -> Unit,
    elseBlock: E.() -> Unit,
) {
    contract {
        callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(elseBlock, InvocationKind.EXACTLY_ONCE)
    }
    val elseLabel = newLabel()
    val endLabel = newLabel()
    jumpIf(!comparison, elseLabel)
    thenBlock()
    if (isReachable) {
        goto(endLabel)
    }
    markMergeLabelInternal(elseLabel)
    elseBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when the two numeric operands of [type] on top of the operand stack
 * satisfy the relational [comparison], or [elseBlock] otherwise, omitting any unreachable
 * trailing `GOTO` when [thenBlock] terminates abruptly.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThenElse(
    comparison: Comparison,
    type: TypeDescriptor,
    thenBlock: E.() -> Unit,
    elseBlock: E.() -> Unit,
) {
    contract {
        callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(elseBlock, InvocationKind.EXACTLY_ONCE)
    }
    val elseLabel = newLabel()
    val endLabel = newLabel()
    jumpIfCompare(!comparison, type, elseLabel)
    thenBlock()
    if (isReachable) {
        goto(endLabel)
    }
    markMergeLabelInternal(elseLabel)
    elseBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Emits [body] as a block with an `exit` label marked just after it, for early exits out of
 * arbitrarily nested structured control flow: `block { exit -> ... goto(exit) }`.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.block(body: E.(exit: Label) -> Unit) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    val exit = newLabel()
    body(exit)
    markMergeLabelInternal(exit)
}

/**
 * Scope for declaring the `try` body and catch handlers inside a structured [tryCatch] block.
 *
 * Handlers are entered with the caught exception reference on top of the operand stack.
 */
@BytecodeDsl
public class TryCatchScope<E : CodeEmitter> internal constructor() {
    internal class HandlerSpec<E : CodeEmitter>(
        val exceptionTypes: List<InternalName?>,
        val handler: E.() -> Unit,
    )

    internal var tryBlockAction: (E.() -> Unit)? = null
    internal var finallyAction: (E.() -> Unit)? = null
    internal val handlers = ArrayList<HandlerSpec<E>>()
    private val registeredTypes = HashSet<InternalName>()

    /**
     * Declares the guarded `try` body.
     */
    public fun tryBlock(block: E.() -> Unit) {
        check(tryBlockAction == null) { "Duplicate tryBlock in tryCatch" }
        tryBlockAction = block
    }

    /**
     * Registers a catch handler for [exceptionType]; entered with the caught exception on top of stack.
     */
    public fun catch(
        exceptionType: InternalName,
        handler: E.() -> Unit,
    ): Unit = catch(listOf(exceptionType), handler)

    /**
     * Registers a catch handler shared by all [exceptionTypes] (`catch (A | B e)` multi-catch):
     * each type gets a try/catch-table entry pointing at this one handler.
     */
    public fun catch(
        exceptionTypes: List<InternalName>,
        handler: E.() -> Unit,
    ) {
        require(exceptionTypes.isNotEmpty()) { "catch requires at least one exception type" }
        for (type in exceptionTypes) {
            type.requireClassName("Catch exception type")
            require(registeredTypes.add(type)) {
                "Catch exception type '${type.value}' is already handled by an earlier catch"
            }
        }
        handlers += HandlerSpec(exceptionTypes, handler)
    }

    /**
     * Registers a catch handler for reified [Throwable] subtype [T].
     */
    public inline fun <reified T : Throwable> catch(noinline handler: E.() -> Unit): Unit =
        catch(InternalName.of<T>(), handler)

    /**
     * Registers a catch-all handler (`null` catch type); entered with the caught exception on top of stack.
     */
    public fun catchAll(handler: E.() -> Unit) {
        handlers += HandlerSpec(listOf(null), handler)
    }

    /**
     * Registers a `finally` block, duplicated onto every completion path javac-style:
     * inlined after the `try` body, after each handler body, before any `xRETURN`
     * emitted inside the bodies, before unconditional `goto` escapes to labels marked
     * outside the region, and inside a synthetic catch-all guard covering try+handlers
     * that rethrows the in-flight exception.
     *
     * Three constraints apply:
     * - Forward `goto`/`jumpIf` escapes (targets marked after the region closes, e.g.
     *   `break`/`continue` out of an enclosing loop) are rejected at region close —
     *   restructure the control flow instead.
     * - Conditional-jump escapes to labels already outside are rejected on the spot.
     * - The guard copy runs with the in-flight throwable on the operand stack; the
     *   block must be stack-balanced so [throwException] can rethrow it.
     */
    public fun finally(block: E.() -> Unit) {
        check(finallyAction == null) { "Duplicate finally in tryCatch" }
        finallyAction = block
    }
}

/**
 * Emits a structured `try { ... } catch (...) { ... }` block using a single [TryCatchScope]
 * (`tryCatch { tryBlock { ... }; catch<Ex> { ... } }`).
 */
@OptIn(ExperimentalContracts::class)
public fun <E : CodeEmitter> E.tryCatch(block: TryCatchScope<E>.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val scope = TryCatchScope<E>().apply(block)
    val body = checkNotNull(scope.tryBlockAction) { "tryCatch requires a tryBlock { ... }" }
    emitTryCatch(body, scope.handlers, scope.finallyAction)
}

private fun <E : CodeEmitter> E.emitTryCatch(
    tryBlock: E.() -> Unit,
    handlerSpecs: List<TryCatchScope.HandlerSpec<E>>,
    finallyBlock: (E.() -> Unit)?,
) {
    require(handlerSpecs.isNotEmpty() || finallyBlock != null) {
        "tryCatch requires at least one catch/catchAll handler or a finally block"
    }

    val tryStart = newLabel()
    val tryEnd = newLabel()
    val endLabel = newLabel()
    val guardEnd = newLabel()
    val guardHandler = newLabel()
    val handlerLabels = List(handlerSpecs.size) { newLabel() }

    for (index in handlerSpecs.indices) {
        val spec = handlerSpecs[index]
        for (type in spec.exceptionTypes) {
            mv.visitTryCatchBlock(tryStart, tryEnd, handlerLabels[index], type?.value)
        }
    }
    if (finallyBlock != null) {
        mv.visitTryCatchBlock(tryStart, guardEnd, guardHandler, null)
    }

    val region =
        finallyBlock?.let { fb ->
            (mv as? CodeReachabilityVisitor)?.pushFinallyRegion { fb(this) }
        }

    markMergeLabelInternal(tryStart)
    val emittedBefore = emittedInsnCount
    tryBlock()
    requireEmittedInsns(emittedBefore)
    markMergeLabelInternal(tryEnd)
    if (isReachable) {
        emitFinallyCopy(finallyBlock, region)
        goto(endLabel)
    }

    for (index in handlerSpecs.indices) {
        val spec = handlerSpecs[index]
        markMergeLabelInternal(handlerLabels[index])
        spec.handler(this)
        if (isReachable && (index < handlerSpecs.lastIndex || finallyBlock != null)) {
            emitFinallyCopy(finallyBlock, region)
            goto(endLabel)
        }
    }

    if (finallyBlock != null) {
        markMergeLabelInternal(guardEnd)
        markMergeLabelInternal(guardHandler)
        emitFinallyCopy(finallyBlock, region)
        throwException()
    }

    markMergeLabelInternal(endLabel)
    region?.let { (mv as CodeReachabilityVisitor).popFinallyRegion(it) }
}

private fun <E : CodeEmitter> E.emitFinallyCopy(
    finallyBlock: (E.() -> Unit)?,
    region: FinallyRegion?,
) {
    if (finallyBlock == null) {
        return
    }
    if (region != null) {
        region.emitCopy()
    } else {
        finallyBlock(this)
    }
}

/**
 * Convenience single-handler overload for `try { ... } catch (...) { ... }`.
 *
 * [catchBlock] is entered with the caught exception reference on top of the operand stack.
 * For `finally` or multiple handlers use the scope form `tryCatch { ... }`.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.tryCatch(
    exceptionType: InternalName?,
    tryBlock: E.() -> Unit,
    catchBlock: E.() -> Unit,
) {
    contract {
        callsInPlace(tryBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(catchBlock, InvocationKind.EXACTLY_ONCE)
    }
    exceptionType?.requireClassName("Catch exception type")
    val tryStart = newLabel()
    val tryEnd = newLabel()
    val handlerLabel = newLabel()
    val endLabel = newLabel()

    mv.visitTryCatchBlock(tryStart, tryEnd, handlerLabel, exceptionType?.value)

    markMergeLabelInternal(tryStart)
    val emittedBefore = emittedInsnCount
    tryBlock()
    requireEmittedInsns(emittedBefore)
    markMergeLabelInternal(tryEnd)
    if (isReachable) {
        goto(endLabel)
    }

    markMergeLabelInternal(handlerLabel)
    catchBlock()
    markMergeLabelInternal(endLabel)
}

@PublishedApi
internal fun CodeEmitter.requireEmittedInsns(emittedBefore: Int) {
    require(emittedInsnCount < 0 || emittedInsnCount > emittedBefore) {
        "tryBlock must emit at least one instruction (empty guarded ranges produce invalid class files)"
    }
}

/**
 * Convenience single-handler `try { ... } catch (...) { ... }` for reified [Throwable] subtype [T].
 */
@OptIn(ExperimentalContracts::class)
@JvmName("tryCatchTyped")
public inline fun <reified T : Throwable> CodeEmitter.tryCatch(
    tryBlock: CodeEmitter.() -> Unit,
    catchBlock: CodeEmitter.() -> Unit,
) {
    contract {
        callsInPlace(tryBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(catchBlock, InvocationKind.EXACTLY_ONCE)
    }
    tryCatch(InternalName.of<T>(), tryBlock, catchBlock)
}

/**
 * Control handle passed to structured loop bodies for `break` and `continue` jumps.
 */
@BytecodeDsl
public class LoopScope<E : CodeEmitter>
    @PublishedApi
    internal constructor(
        public val continueLabel: Label,
        public val breakLabel: Label,
        private val emitter: E,
    ) {
        /**
         * Jumps unconditionally to the end of the enclosing loop.
         */
        public fun breakLoop(): Unit = emitter.goto(breakLabel)

        /**
         * Jumps unconditionally to the next iteration of the enclosing loop.
         */
        public fun continueLoop(): Unit = emitter.goto(continueLabel)

        /**
         * Exits the enclosing loop when the unary/tested [comparison] holds.
         */
        public fun breakIf(comparison: Comparison = Comparison.Ne): Unit = emitter.jumpIf(comparison, breakLabel)

        /**
         * Exits the enclosing loop when the two numeric operands of [type] on top of the operand
         * stack satisfy the relational [comparison].
         */
        public fun breakIf(
            comparison: Comparison,
            type: TypeDescriptor,
        ): Unit = emitter.jumpIfCompare(comparison, type, breakLabel)

        /**
         * Advances to the next iteration of the enclosing loop when the unary/tested [comparison] holds.
         */
        public fun continueIf(comparison: Comparison = Comparison.Ne): Unit = emitter.jumpIf(comparison, continueLabel)

        /**
         * Advances to the next iteration of the enclosing loop when the two numeric operands of
         * [type] on top of the operand stack satisfy the relational [comparison].
         */
        public fun continueIf(
            comparison: Comparison,
            type: TypeDescriptor,
        ): Unit = emitter.jumpIfCompare(comparison, type, continueLabel)
    }

/**
 * Emits an infinite loop until broken via [LoopScope.breakLoop], [LoopScope.breakIf], or `return`.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.loop(body: E.(LoopScope<E>) -> Unit) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    val startLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(startLabel)
    body(LoopScope(continueLabel = startLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(startLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a pre-test loop: evaluates [pushCondition] and repeats [body] while [comparison] holds.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.whileLoop(
    comparison: Comparison = Comparison.Ne,
    pushCondition: E.() -> Unit,
    body: E.(LoopScope<E>) -> Unit,
) {
    contract {
        callsInPlace(pushCondition, InvocationKind.EXACTLY_ONCE)
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
    }
    val continueLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(continueLabel)
    pushCondition()
    jumpIf(!comparison, breakLabel)
    body(LoopScope(continueLabel = continueLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(continueLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a pre-test loop comparing two numeric operands of [type] pushed by [pushCondition],
 * repeating [body] while the relational [comparison] holds.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.whileLoop(
    comparison: Comparison,
    type: TypeDescriptor,
    pushCondition: E.() -> Unit,
    body: E.(LoopScope<E>) -> Unit,
) {
    contract {
        callsInPlace(pushCondition, InvocationKind.EXACTLY_ONCE)
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
    }
    val continueLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(continueLabel)
    pushCondition()
    jumpIfCompare(!comparison, type, breakLabel)
    body(LoopScope(continueLabel = continueLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(continueLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a post-test loop: executes [body] once, then repeats while [pushCondition] satisfies [comparison].
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.doWhileLoop(
    comparison: Comparison = Comparison.Ne,
    body: E.(LoopScope<E>) -> Unit,
    pushCondition: E.() -> Unit,
) {
    contract {
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
        callsInPlace(pushCondition, InvocationKind.AT_MOST_ONCE)
    }
    val bodyStartLabel = newLabel()
    val condLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(bodyStartLabel)
    body(LoopScope(continueLabel = condLabel, breakLabel = breakLabel, emitter = this))
    markMergeLabelInternal(condLabel)
    if (isReachable) {
        pushCondition()
        jumpIf(comparison, bodyStartLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a post-test loop comparing two numeric operands of [type] pushed by [pushCondition]:
 * executes [body] once, then repeats while the relational [comparison] holds.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.doWhileLoop(
    comparison: Comparison,
    type: TypeDescriptor,
    body: E.(LoopScope<E>) -> Unit,
    pushCondition: E.() -> Unit,
) {
    contract {
        callsInPlace(body, InvocationKind.EXACTLY_ONCE)
        callsInPlace(pushCondition, InvocationKind.AT_MOST_ONCE)
    }
    val bodyStartLabel = newLabel()
    val condLabel = newLabel()
    val breakLabel = newLabel()
    markLabel(bodyStartLabel)
    body(LoopScope(continueLabel = condLabel, breakLabel = breakLabel, emitter = this))
    markMergeLabelInternal(condLabel)
    if (isReachable) {
        pushCondition()
        jumpIfCompare(comparison, type, bodyStartLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Scope for declaring branches of a structured [intSwitch] without C-style fallthrough.
 */
@BytecodeDsl
public class IntSwitchScope<E : CodeEmitter> internal constructor() {
    internal class CaseSpec<E : CodeEmitter>(
        val keys: IntArray,
        val label: Label,
        val block: E.() -> Unit,
    )

    internal val cases = ArrayList<CaseSpec<E>>()
    internal val keyToLabel = HashMap<Int, Label>()
    internal var defaultBlock: (E.() -> Unit)? = null

    /**
     * Registers a single-key branch.
     */
    public fun case(
        key: Int,
        block: E.() -> Unit,
    ) {
        registerKeys(intArrayOf(key), block)
    }

    /**
     * Registers a branch shared by multiple [keys].
     */
    public fun case(
        vararg keys: Int,
        block: E.() -> Unit,
    ) {
        require(keys.isNotEmpty()) { "Switch case requires at least one key" }
        registerKeys(keys.copyOf(), block)
    }

    /**
     * Registers a branch shared by all integer keys in [range].
     */
    public fun case(
        range: IntRange,
        block: E.() -> Unit,
    ) {
        require(!range.isEmpty()) { "Switch case range must not be empty ($range)" }
        val span = range.last.toLong() - range.first.toLong() + 1L
        require(span <= Int.MAX_VALUE) { "Switch case range too large ($span keys)" }
        val keys = IntArray(span.toInt()) { offset -> range.first + offset }
        registerKeys(keys, block)
    }

    /**
     * Registers a branch shared by all [keys].
     */
    public fun case(
        keys: Iterable<Int>,
        block: E.() -> Unit,
    ) {
        val list = keys.toList()
        require(list.isNotEmpty()) { "Switch case requires at least one key" }
        registerKeys(list.toIntArray(), block)
    }

    /**
     * Registers the fallback `default` branch.
     */
    public fun default(block: E.() -> Unit) {
        check(defaultBlock == null) { "Duplicate default branch in intSwitch" }
        defaultBlock = block
    }

    private fun registerKeys(
        keys: IntArray,
        block: E.() -> Unit,
    ) {
        val target = Label()
        for (key in keys) {
            require(!keyToLabel.containsKey(key)) { "Duplicate switch case key: $key" }
            keyToLabel[key] = target
        }
        cases += CaseSpec(keys, target, block)
    }
}

/**
 * Emits an `int` switch consuming the top `int` operand and automatically choosing between
 * `TABLESWITCH` (dense keys) and `LOOKUPSWITCH` (sparse keys) without fallthrough between cases.
 */
@OptIn(ExperimentalContracts::class)
public fun <E : CodeEmitter> E.intSwitch(block: IntSwitchScope<E>.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val scope = IntSwitchScope<E>().apply(block)
    if (scope.cases.isEmpty()) {
        pop()
        scope.defaultBlock?.invoke(this)
        return
    }

    val endLabel = newLabel()
    val defaultBlock = scope.defaultBlock
    val defaultTarget = if (defaultBlock != null) newLabel() else endLabel

    emitSwitchInstruction(scope.keyToLabel, defaultTarget)
    emitSwitchBodies(scope.cases, defaultBlock, defaultTarget, endLabel)
    markMergeLabelInternal(endLabel)
}

private fun CodeEmitter.emitSwitchInstruction(
    keyToLabel: Map<Int, Label>,
    defaultTarget: Label,
) {
    val sortedKeys = keyToLabel.keys.sorted().toIntArray()
    val minKey = sortedKeys[0]
    val maxKey = sortedKeys[sortedKeys.lastIndex]
    val range = maxKey.toLong() - minKey.toLong() + 1L
    val tableCost = TABLE_HEADER_WORDS + range
    val lookupCost = LOOKUP_HEADER_WORDS + LOOKUP_ENTRY_WORDS * sortedKeys.size.toLong()

    if (range > 0L && tableCost <= lookupCost) {
        val tableLabels =
            Array(range.toInt()) { offset ->
                keyToLabel[minKey + offset] ?: defaultTarget
            }
        tableSwitch(minKey, maxKey, defaultTarget, *tableLabels)
    } else {
        val lookupLabels = Array(sortedKeys.size) { index -> keyToLabel.getValue(sortedKeys[index]) }
        lookupSwitch(defaultTarget, sortedKeys, lookupLabels)
    }
}

private fun <E : CodeEmitter> E.emitSwitchBodies(
    cases: List<IntSwitchScope.CaseSpec<E>>,
    defaultBlock: (E.() -> Unit)?,
    defaultTarget: Label,
    endLabel: Label,
) {
    for (index in cases.indices) {
        val spec = cases[index]
        markMergeLabelInternal(spec.label)
        spec.block(this)
        val hasFollowingBody = defaultBlock != null || index < cases.lastIndex
        if (hasFollowingBody && isReachable) {
            goto(endLabel)
        }
    }
    if (defaultBlock != null) {
        markMergeLabelInternal(defaultTarget)
        defaultBlock(this)
    }
}

/**
 * Registers a catch handler for [exceptionType] inside [MethodBuilder], storing the caught
 * exception into a scoped [Local] passed to [handler].
 */
public fun TryCatchScope<MethodBuilder>.catchLocal(
    exceptionType: InternalName,
    localName: String? = null,
    handler: MethodBuilder.(Local) -> Unit,
) {
    catch(exceptionType) {
        withLocal(exceptionType.toTypeDescriptor(), localName) { ex ->
            store(ex)
            handler(ex)
        }
    }
}

/**
 * Registers a catch handler for reified [Throwable] subtype [T] inside [MethodBuilder], storing
 * the caught exception into a scoped [Local] passed to [handler].
 */
public inline fun <reified T : Throwable> TryCatchScope<MethodBuilder>.catchLocal(
    localName: String? = null,
    noinline handler: MethodBuilder.(Local) -> Unit,
): Unit = catchLocal(InternalName.of<T>(), localName, handler)

/**
 * Registers a catch-all handler inside [MethodBuilder], storing the caught `Throwable` into a
 * scoped [Local] passed to [handler].
 */
public fun TryCatchScope<MethodBuilder>.catchAllLocal(
    localName: String? = null,
    handler: MethodBuilder.(Local) -> Unit,
) {
    catchAll {
        withLocal(InternalName.Throwable.toTypeDescriptor(), localName) { ex ->
            store(ex)
            handler(ex)
        }
    }
}
