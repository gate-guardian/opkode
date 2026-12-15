@file:JvmName("ControlFlow")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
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
 * JVM conditional branch opcodes with semantic negation support.
 */
public enum class Condition(
    public val opcode: Int,
) {
    EqZero(Opcodes.IFEQ),
    NeZero(Opcodes.IFNE),
    LtZero(Opcodes.IFLT),
    GeZero(Opcodes.IFGE),
    GtZero(Opcodes.IFGT),
    LeZero(Opcodes.IFLE),
    IsNull(Opcodes.IFNULL),
    IsNonNull(Opcodes.IFNONNULL),
    IntEq(Opcodes.IF_ICMPEQ),
    IntNe(Opcodes.IF_ICMPNE),
    IntLt(Opcodes.IF_ICMPLT),
    IntGe(Opcodes.IF_ICMPGE),
    IntGt(Opcodes.IF_ICMPGT),
    IntLe(Opcodes.IF_ICMPLE),
    RefSame(Opcodes.IF_ACMPEQ),
    RefNotSame(Opcodes.IF_ACMPNE),
    ;

    /**
     * Returns the logically negated [Condition] targeting the opposite branch.
     */
    @Suppress("CyclomaticComplexMethod")
    public operator fun not(): Condition =
        when (this) {
            EqZero -> NeZero
            NeZero -> EqZero
            LtZero -> GeZero
            GeZero -> LtZero
            GtZero -> LeZero
            LeZero -> GtZero
            IsNull -> IsNonNull
            IsNonNull -> IsNull
            IntEq -> IntNe
            IntNe -> IntEq
            IntLt -> IntGe
            IntGe -> IntLt
            IntGt -> IntLe
            IntLe -> IntGt
            RefSame -> RefNotSame
            RefNotSame -> RefSame
        }

    public companion object {
        public val IsTrue: Condition = NeZero
        public val IsFalse: Condition = EqZero
    }
}

/**
 * Relational comparison operators for `long`, `float`, and `double` jump helpers (`LCMP`,
 * `FCMPG`/`FCMPL`, `DCMPG`/`DCMPL`), with Java NaN semantics defaults.
 */
public enum class Comparison(
    public val branchOpcode: Int,
    public val defaultNanGreater: Boolean,
) {
    Eq(Opcodes.IFEQ, defaultNanGreater = false),
    Ne(Opcodes.IFNE, defaultNanGreater = false),
    Lt(Opcodes.IFLT, defaultNanGreater = true),
    Ge(Opcodes.IFGE, defaultNanGreater = false),
    Gt(Opcodes.IFGT, defaultNanGreater = false),
    Le(Opcodes.IFLE, defaultNanGreater = true),
    ;

    /**
     * Returns the logically negated [Comparison] targeting the opposite branch.
     */
    public operator fun not(): Comparison =
        when (this) {
            Eq -> Ne
            Ne -> Eq
            Lt -> Ge
            Ge -> Lt
            Gt -> Le
            Le -> Gt
        }
}

/**
 * Executes [thenBlock] when [condition] succeeds, skipping past it otherwise.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThen(
    condition: Condition = Condition.NeZero,
    thenBlock: E.() -> Unit,
) {
    contract { callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE) }
    val endLabel = newLabel()
    jumpIf(!condition, endLabel)
    thenBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Executes [thenBlock] when [condition] holds, or [elseBlock] otherwise, omitting any unreachable
 * trailing `GOTO` when [thenBlock] terminates abruptly.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.ifThenElse(
    condition: Condition = Condition.NeZero,
    thenBlock: E.() -> Unit,
    elseBlock: E.() -> Unit,
) {
    contract {
        callsInPlace(thenBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(elseBlock, InvocationKind.EXACTLY_ONCE)
    }
    val elseLabel = newLabel()
    val endLabel = newLabel()
    jumpIf(!condition, elseLabel)
    thenBlock()
    if (isReachable) {
        goto(endLabel)
    }
    markMergeLabelInternal(elseLabel)
    elseBlock()
    markMergeLabelInternal(endLabel)
}

/**
 * Scope for declaring the `try` body and catch handlers inside a structured [tryCatch] block.
 *
 * Handlers are entered with the caught exception reference on top of the operand stack.
 */
@BytecodeDsl
public class TryCatchScope<E : CodeEmitter> internal constructor() {
    internal class HandlerSpec<E : CodeEmitter>(
        val exceptionType: InternalName?,
        val handler: E.() -> Unit,
    )

    internal var tryBlockAction: (E.() -> Unit)? = null
    internal val handlers = ArrayList<HandlerSpec<E>>()

    /**
     * Declares the guarded `try` body.
     */
    public fun tryBlock(block: E.() -> Unit) {
        check(tryBlockAction == null) { "Duplicate tryBlock in tryCatch." }
        tryBlockAction = block
    }

    /**
     * Registers a catch handler for [exceptionType]; entered with the caught exception on top of stack.
     */
    public fun catch(
        exceptionType: InternalName,
        handler: E.() -> Unit,
    ) {
        handlers += HandlerSpec(exceptionType.requireClassName("Catch exception type"), handler)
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
        handlers += HandlerSpec(null, handler)
    }
}

/**
 * Emits a structured `try { ... } catch (...) { ... }` block using a single [TryCatchScope]
 * (`tryCatch { tryBlock { ... }; catch<Ex> { ... } }`).
 */
@OptIn(ExperimentalContracts::class)
public fun <E : CodeEmitter> E.tryCatch(build: TryCatchScope<E>.() -> Unit) {
    contract { callsInPlace(build, InvocationKind.EXACTLY_ONCE) }
    val scope = TryCatchScope<E>().apply(build)
    val body = checkNotNull(scope.tryBlockAction) { "tryCatch requires a tryBlock { ... }." }
    emitTryCatch(body, scope.handlers)
}

private fun <E : CodeEmitter> E.emitTryCatch(
    tryBlock: E.() -> Unit,
    handlerSpecs: List<TryCatchScope.HandlerSpec<E>>,
) {
    require(handlerSpecs.isNotEmpty()) { "tryCatch requires at least one catch or catchAll handler." }

    val tryStart = newLabel()
    val tryEnd = newLabel()
    val endLabel = newLabel()
    val handlerLabels = List(handlerSpecs.size) { newLabel() }

    for (index in handlerSpecs.indices) {
        val spec = handlerSpecs[index]
        mv.visitTryCatchBlock(tryStart, tryEnd, handlerLabels[index], spec.exceptionType?.value)
    }

    markMergeLabelInternal(tryStart)
    tryBlock()
    markMergeLabelInternal(tryEnd)
    if (isReachable) {
        goto(endLabel)
    }

    for (index in handlerSpecs.indices) {
        val spec = handlerSpecs[index]
        markMergeLabelInternal(handlerLabels[index])
        spec.handler(this)
        if (index < handlerSpecs.lastIndex && isReachable) {
            goto(endLabel)
        }
    }

    markMergeLabelInternal(endLabel)
}

/**
 * Convenience single-handler overload for `try { ... } catch (...) { ... }`.
 *
 * [catchBlock] is entered with the caught exception reference on top of the operand stack.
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
    require(exceptionType == null || !exceptionType.isArray) {
        "Catch exception type cannot be an array type ('${exceptionType?.value}')."
    }
    val tryStart = newLabel()
    val tryEnd = newLabel()
    val handlerLabel = newLabel()
    val endLabel = newLabel()

    mv.visitTryCatchBlock(tryStart, tryEnd, handlerLabel, exceptionType?.value)

    markMergeLabelInternal(tryStart)
    tryBlock()
    markMergeLabelInternal(tryEnd)
    if (isReachable) {
        goto(endLabel)
    }

    markMergeLabelInternal(handlerLabel)
    catchBlock()
    markMergeLabelInternal(endLabel)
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
         * Exits the enclosing loop when [condition] holds.
         */
        public fun breakIf(condition: Condition = Condition.NeZero): Unit = emitter.jumpIf(condition, breakLabel)

        /**
         * Advances to the next iteration of the enclosing loop when [condition] holds.
         */
        public fun continueIf(condition: Condition = Condition.NeZero): Unit = emitter.jumpIf(condition, continueLabel)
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
 * Emits a pre-test loop: evaluates [pushCondition] and repeats [body] while [condition] holds.
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.whileLoop(
    condition: Condition = Condition.NeZero,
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
    jumpIf(!condition, breakLabel)
    body(LoopScope(continueLabel = continueLabel, breakLabel = breakLabel, emitter = this))
    if (isReachable) {
        goto(continueLabel)
    }
    markMergeLabelInternal(breakLabel)
}

/**
 * Emits a post-test loop: executes [body] once, then repeats while [pushCondition] satisfies [condition].
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.doWhileLoop(
    condition: Condition = Condition.NeZero,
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
        jumpIf(condition, bodyStartLabel)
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
        require(keys.isNotEmpty()) { "Switch case requires at least one key." }
        registerKeys(keys.copyOf(), block)
    }

    /**
     * Registers a branch shared by all integer keys in [range].
     */
    public fun case(
        range: IntRange,
        block: E.() -> Unit,
    ) {
        require(!range.isEmpty()) { "Switch case range must not be empty ($range)." }
        val span = range.last.toLong() - range.first.toLong() + 1L
        require(span <= Int.MAX_VALUE) { "Switch case range too large ($span keys)." }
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
        require(list.isNotEmpty()) { "Switch case requires at least one key." }
        registerKeys(list.toIntArray(), block)
    }

    /**
     * Registers the fallback `default` branch.
     */
    public fun default(block: E.() -> Unit) {
        check(defaultBlock == null) { "Duplicate default branch in intSwitch." }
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
public fun <E : CodeEmitter> E.intSwitch(build: IntSwitchScope<E>.() -> Unit) {
    contract { callsInPlace(build, InvocationKind.EXACTLY_ONCE) }
    val scope = IntSwitchScope<E>().apply(build)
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
