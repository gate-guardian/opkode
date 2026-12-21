@file:JvmName("ControlFlow")
@file:JvmMultifileClass
@file:Suppress("MatchingDeclarationName")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.requireClassName
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Scope for declaring the `try` body and catch handlers inside a structured [tryCatch] block.
 *
 * Handlers are entered with the caught exception reference on top of the operand stack.
 */
@BytecodeDsl
public class TryCatchScope<E : CodeEmitter> internal constructor() {
    internal class HandlerSpec<E : CodeEmitter>(
        val exceptionTypes: Collection<InternalName?>,
        val handler: E.() -> Unit,
    )

    internal var tryBlockAction: (E.() -> Unit)? = null
    internal var finallyAction: (E.() -> Unit)? = null
    internal val handlers = ArrayList<HandlerSpec<E>>()
    private val registeredTypes = HashSet<InternalName>()

    /** Declares the guarded `try` body. */
    public fun tryBlock(block: E.() -> Unit) {
        check(tryBlockAction == null) { "tryCatch cannot declare multiple try blocks" }
        tryBlockAction = block
    }

    /** Registers a catch handler for [exceptionType]; entered with the caught exception on top of stack. */
    public fun catch(
        exceptionType: InternalName,
        handler: E.() -> Unit,
    ): Unit = catch(listOf(exceptionType), handler)

    /**
     * Registers a catch handler shared by all [exceptionTypes] (`catch (A | B e)` multi-catch): each type gets a
     * try/catch-table entry pointing at this one handler.
     */
    public fun catch(
        exceptionTypes: List<InternalName>,
        handler: E.() -> Unit,
    ) {
        require(exceptionTypes.isNotEmpty()) { "catch requires at least one exception type" }
        val pending = linkedSetOf<InternalName>()
        for (type in exceptionTypes) {
            type.requireClassName("Catch exception type")
            require(type !in registeredTypes && pending.add(type)) {
                "Catch exception type must be unique, got '${type.value}'"
            }
        }
        registeredTypes.addAll(pending)
        handlers += HandlerSpec(pending, handler)
    }

    /** Registers a catch handler for reified [Throwable] subtype [T]. */
    public inline fun <reified T : Throwable> catch(noinline handler: E.() -> Unit): Unit =
        catch(InternalName.of<T>(), handler)

    /** Registers a catch-all handler (`null` catch type); entered with the caught exception on top of stack. */
    public fun catchAll(handler: E.() -> Unit) {
        handlers += HandlerSpec(listOf(null), handler)
    }

    /**
     * Registers a `finally` block, duplicated onto every completion path javac-style: inlined after the `try` body,
     * after each handler body, before any `xRETURN` emitted inside the bodies, before unconditional `goto` escapes to
     * labels marked outside the region, and inside a synthetic catch-all guard covering try+handlers that rethrows the
     * in-flight exception.
     *
     * Three constraints apply:
     * - Forward `goto`/`jumpIf` escapes (targets marked after the region closes, e.g. `break`/`continue` out of an
     *   enclosing loop) are rejected at region close — restructure the control flow instead.
     * - Conditional-jump escapes to labels already outside are rejected on the spot.
     * - The guard copy runs with the in-flight throwable on the operand stack; the block must be stack-balanced so
     *   [CodeEmitter.throwException] can rethrow it.
     */
    public fun finally(block: E.() -> Unit) {
        check(finallyAction == null) { "tryCatch cannot declare multiple finally blocks" }
        finallyAction = block
    }
}

/**
 * Emits a structured `try { ... } catch (...) { ... }` block using a single [TryCatchScope] (`tryCatch { tryBlock { ...
 * }; catch<Ex> { ... } }`).
 */
@OptIn(ExperimentalContracts::class)
public fun <E : CodeEmitter> E.tryCatch(block: TryCatchScope<E>.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val scope = TryCatchScope<E>().apply(block)
    val body = checkNotNull(scope.tryBlockAction) { "tryCatch requires a tryBlock { ... }" }
    emitTryCatch(body, scope.handlers, scope.finallyAction)
}

/**
 * Convenience single-handler overload for `try { ... } catch (...) { ... }`.
 *
 * [catchBlock] is entered with the caught exception reference on top of the operand stack. For `finally` or multiple
 * handlers use the scope form `tryCatch { ... }`.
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

/** Convenience single-handler `try { ... } catch (...) { ... }` for reified [Throwable] subtype [T]. */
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
 * Registers a catch handler for [exceptionType] inside [MethodBuilder], storing the caught exception into a scoped
 * [Local] passed to [handler].
 */
public fun TryCatchScope<MethodBuilder>.catchLocal(
    exceptionType: InternalName,
    name: String? = null,
    handler: MethodBuilder.(Local) -> Unit,
) {
    catch(exceptionType) {
        withLocal(exceptionType.toTypeDescriptor(), name) { ex ->
            store(ex)
            handler(ex)
        }
    }
}

/**
 * Registers a catch handler for reified [Throwable] subtype [T] inside [MethodBuilder], storing the caught exception
 * into a scoped [Local] passed to [handler].
 */
public inline fun <reified T : Throwable> TryCatchScope<MethodBuilder>.catchLocal(
    name: String? = null,
    noinline handler: MethodBuilder.(Local) -> Unit,
): Unit = catchLocal(InternalName.of<T>(), name, handler)

/**
 * Registers a catch-all handler inside [MethodBuilder], storing the caught `Throwable` into a scoped [Local] passed to
 * [handler].
 */
public fun TryCatchScope<MethodBuilder>.catchAllLocal(
    name: String? = null,
    handler: MethodBuilder.(Local) -> Unit,
) {
    catchAll {
        withLocal(InternalName.Throwable.toTypeDescriptor(), name) { ex ->
            store(ex)
            handler(ex)
        }
    }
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

    val region = finallyBlock?.let { fb ->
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

@PublishedApi
internal fun CodeEmitter.requireEmittedInsns(emittedBefore: Int) {
    require(emittedInsnCount < 0 || emittedInsnCount > emittedBefore) {
        "tryBlock must emit at least one instruction (empty guarded ranges produce invalid class files)"
    }
}
