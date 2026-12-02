@file:JvmName("MethodBuilders")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.access.ParameterAccess
import dev.gateguardian.opkode.core.annotation.AnnotationBuilder
import dev.gateguardian.opkode.core.annotation.buildAnnotation
import dev.gateguardian.opkode.core.annotation.emitAnnotation
import dev.gateguardian.opkode.core.annotation.emitParameterAnnotation
import dev.gateguardian.opkode.core.annotation.emitTypeAnnotation
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import dev.gateguardian.opkode.core.emit.CodeReachabilityVisitor
import dev.gateguardian.opkode.core.emit.ReachabilityAwareEmitter
import dev.gateguardian.opkode.core.emit.TryCatchScope
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.tryCatch
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference
import java.util.TreeSet
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.properties.PropertyDelegateProvider
import kotlin.reflect.KProperty

/**
 * Strongly typed immutable handle to a JVM local variable or parameter slot.
 */
public class Local public constructor(
    public val slot: Int,
    public val type: TypeDescriptor,
    public val name: String? = null,
) {
    init {
        require(slot >= 0) { "Local variable slot must be >= 0, got $slot" }
        require(!type.isVoid) { "Local variable cannot have void ('V') type." }
    }

    /**
     * Number of JVM local-variable slots occupied by this variable (`1` or `2`).
     */
    public val slotSize: Int
        get() = type.slotSize

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is Local && slot == other.slot && type == other.type && name == other.name)

    override fun hashCode(): Int {
        var result = slot
        result = 31 * result + type.hashCode()
        result = 31 * result + (name?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "Local(slot=$slot, type=${type.value}, name=$name)"

    public operator fun component1(): Int = slot

    public operator fun component2(): TypeDescriptor = type

    public operator fun component3(): String? = name

    public operator fun getValue(
        thisRef: Any?,
        property: KProperty<*>,
    ): Local = this
}

@PublishedApi
internal class ScopedLocalHandle(
    val local: Local,
    val start: Label,
    val end: Label,
)

/**
 * Structured method-body DSL scope built on top of `CodeEmitter` with automatic slot allocation,
 * scoped slot reuse, reachability tracking, and optional `LocalVariableTable` metadata emission.
 */
@BytecodeDsl
public class MethodBuilder internal constructor(
    rawMv: MethodVisitor,
    public val owner: InternalName,
    public val access: MethodAccess,
    public val name: String,
    public val descriptor: MethodDescriptor,
) : ReachabilityAwareEmitter,
    ParameterAnnotatableBuilder {
    private class LvtEntry(
        val name: String,
        val type: TypeDescriptor,
        val start: Label,
        val end: Label,
        val slot: Int,
    )

    private val methodStartLabel = Label()
    private val methodEndLabel = Label()
    private val parameterTypes: List<TypeDescriptor> by lazy(LazyThreadSafetyMode.NONE) {
        descriptor.parameterTypes
    }

    internal val tracker: CodeReachabilityVisitor = CodeReachabilityVisitor(rawMv, methodStartLabel)

    override val mv: MethodVisitor
        get() = tracker

    private var nextLocalSlot: Int = descriptor.totalParameterSlots(access.isStatic)
    private val freeScopedSlots = TreeSet<Int>()
    private val namedLabels = HashMap<String, Label>()
    private val permanentLocals = LinkedHashMap<Int, Local>()
    private val scopedLvtEntries = ArrayList<LvtEntry>()

    /**
     * Whether the method belongs to the class (`ACC_STATIC`) rather than an instance.
     */
    public val isStatic: Boolean
        get() = access.isStatic

    /**
     * Whether instructions emitted at the current position are statically reachable.
     */
    override val isReachable: Boolean
        get() = tracker.isReachable

    /**
     * Strongly typed handle to slot `0` (`this`) for instance methods and constructors.
     */
    public val thisLocal: Local
        get() {
            check(!isStatic) { "Static method '$name${descriptor.value}' has no 'this' receiver." }
            return Local(0, owner.toTypeDescriptor(), "this")
        }

    /**
     * Loads `this` onto the operand stack.
     */
    public fun loadThis(): Unit = load(thisLocal)

    /**
     * Returns a typed [Local] for parameter [index], optionally registering [name] in the LVT.
     */
    public fun parameter(
        index: Int,
        name: String? = null,
    ): Local {
        val slot = descriptor.parameterSlotOffset(index, isStatic)
        val type = parameterTypes[index]
        val local = Local(slot, type, name)
        if (name != null) {
            permanentLocals[slot] = local
        }
        return local
    }

    /**
     * Loads parameter [index] onto the operand stack.
     */
    public fun loadParameter(index: Int): Unit = load(parameter(index))

    /**
     * Loads all declared method parameters onto the operand stack in order.
     */
    public fun loadAllParameters() {
        for (index in parameterTypes.indices) {
            loadParameter(index)
        }
    }

    /**
     * Allocates a fresh method-wide local variable slot of [type] (advancing by `2` for `J`/`D`).
     */
    public fun newLocal(
        type: TypeDescriptor,
        name: String? = null,
    ): Local {
        val slot = nextLocalSlot
        val local = Local(slot, type, name)
        nextLocalSlot += local.slotSize
        if (name != null) {
            permanentLocals[slot] = local
        }
        return local
    }

    /**
     * Allocates a fresh method-wide local variable slot of reified type [T].
     */
    public inline fun <reified T> newLocal(name: String? = null): Local = newLocal(TypeDescriptor.of<T>(), name)

    /**
     * Declares a method-wide [Local] property delegate of [type], automatically using the property's
     * name for `LocalVariableTable` metadata.
     */
    public fun local(type: TypeDescriptor): PropertyDelegateProvider<Any?, Local> =
        PropertyDelegateProvider { _, property -> newLocal(type, property.name) }

    /**
     * Declares a method-wide [Local] property delegate of reified type [T], automatically using the
     * property's name for `LocalVariableTable` metadata.
     */
    public inline fun <reified T> local(): PropertyDelegateProvider<Any?, Local> = local(TypeDescriptor.of<T>())

    /**
     * Declares a parameter [Local] property delegate for [index], automatically using the property's
     * name for `LocalVariableTable` metadata.
     */
    public fun param(index: Int): PropertyDelegateProvider<Any?, Local> =
        PropertyDelegateProvider { _, property -> parameter(index, property.name) }

    @PublishedApi
    @JvmSynthetic
    internal fun enterScopedLocal(
        type: TypeDescriptor,
        name: String?,
    ): ScopedLocalHandle {
        val size = type.slotSize
        val slot = acquireScopedSlot(size)
        val local = Local(slot, type, name)
        val scopeStart = newLabel()
        val scopeEnd = newLabel()
        tracker.visitMergeLabel(scopeStart)
        return ScopedLocalHandle(local, scopeStart, scopeEnd)
    }

    @PublishedApi
    @JvmSynthetic
    internal fun exitScopedLocal(handle: ScopedLocalHandle) {
        val local = handle.local
        tracker.visitMergeLabel(handle.end)
        val localName = local.name
        if (localName != null) {
            scopedLvtEntries.add(LvtEntry(localName, local.type, handle.start, handle.end, local.slot))
        }
        releaseScopedSlot(local.slot, local.slotSize)
    }

    /**
     * Allocates a block-scoped local variable [Local] of [type], executes [block] returning [R],
     * records an exact `[scopeStart, scopeEnd]` LVT entry when [name] is provided, and releases
     * the slot(s) for reuse.
     */
    @OptIn(ExperimentalContracts::class)
    public inline fun <R> withLocal(
        type: TypeDescriptor,
        name: String? = null,
        block: MethodBuilder.(Local) -> R,
    ): R {
        contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
        val handle = enterScopedLocal(type, name)
        return try {
            block(handle.local)
        } finally {
            exitScopedLocal(handle)
        }
    }

    /**
     * Allocates a block-scoped local variable [Local] of reified type [T], executes [block],
     * records an exact `[scopeStart, scopeEnd]` LVT entry when [name] is provided, and releases
     * the slot(s) for reuse.
     */
    @OptIn(ExperimentalContracts::class)
    public inline fun <reified T> withLocal(
        name: String? = null,
        block: MethodBuilder.(Local) -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
        withLocal(TypeDescriptor.of<T>(), name, block)
    }

    /**
     * Loads [local] onto the operand stack using its declared [TypeDescriptor].
     */
    public fun load(local: Local): Unit = load(local.slot, local.type)

    /**
     * Stores the top of the operand stack into [local].
     */
    public fun store(local: Local): Unit = store(local.slot, local.type)

    /**
     * Increments an `int` [local] variable by [increment] (`IINC`).
     */
    public fun iinc(
        local: Local,
        increment: Int = 1,
    ) {
        require(local.type == TypeDescriptor.Int) {
            "IINC requires an int local variable, got '${local.type.value}'"
        }
        iinc(local.slot, increment)
    }

    override fun label(name: String): Label = namedLabels.getOrPut(name, ::Label)

    override fun markMergeLabel(label: Label): Unit = tracker.visitMergeLabel(label)

    /**
     * Emits an annotation onto this method before emitting any code instructions.
     */
    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ) {
        ensureBeforeCode("Method annotations")
        mv.emitAnnotation(type, visible, block)
    }

    /**
     * Emits an annotation onto parameter [parameterIndex] before emitting any code instructions.
     */
    override fun parameterAnnotation(
        parameterIndex: Int,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ) {
        ensureBeforeCode("Parameter annotations")
        checkParameterIndex(parameterIndex)
        mv.emitParameterAnnotation(parameterIndex, type, visible, block)
    }

    /**
     * Emits a type annotation on this method's signature/return/receiver/parameter/throws before
     * emitting code (`visitTypeAnnotation`).
     */
    override fun typeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath?,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ) {
        ensureBeforeCode("Method type annotations")
        mv.emitTypeAnnotation(typeRef, typePath, type, visible, block)
    }

    /**
     * Emits a type annotation on a local variable (`visitLocalVariableAnnotation`).
     */
    public fun localVariableTypeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath? = null,
        start: Array<Label>,
        end: Array<Label>,
        index: IntArray,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        require(type.isObject) { "Type annotation requires object type descriptor, got '${type.value}'." }
        tracker.ensureCodeStarted()
        mv
            .visitLocalVariableAnnotation(
                typeRef.value,
                typePath,
                start,
                end,
                index,
                type.value,
                visible,
            )?.buildAnnotation(block)
    }

    /**
     * Emits a type annotation on a local variable (`visitLocalVariableAnnotation`).
     */
    public fun localVariableTypeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath? = null,
        start: Array<Label>,
        end: Array<Label>,
        index: IntArray,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit =
        localVariableTypeAnnotation(
            typeRef,
            typePath,
            start,
            end,
            index,
            type.toTypeDescriptor(),
            visible,
            block,
        )

    /**
     * Emits a type annotation of reified annotation [A] on a local variable.
     */
    public inline fun <reified A : Annotation> localVariableTypeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath? = null,
        start: Array<Label>,
        end: Array<Label>,
        index: IntArray,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = localVariableTypeAnnotation(typeRef, typePath, start, end, index, TypeDescriptor.of<A>(), visible, block)

    /**
     * Allocates and initializes an instance of reified type [T] inside this [MethodBuilder].
     */
    @OptIn(ExperimentalContracts::class)
    public inline fun <reified T : Any> construct(
        constructorDescriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
        crossinline pushArguments: MethodBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(pushArguments, InvocationKind.EXACTLY_ONCE) }
        construct(InternalName.of<T>(), constructorDescriptor, pushArguments)
    }

    /**
     * Convenience single-handler `try { ... } catch (...) { ... }` for reified [Throwable] subtype [T].
     */
    @OptIn(ExperimentalContracts::class)
    public inline fun <reified T : Throwable> tryCatch(
        tryBlock: MethodBuilder.() -> Unit,
        catchBlock: MethodBuilder.() -> Unit,
    ) {
        contract {
            callsInPlace(tryBlock, InvocationKind.EXACTLY_ONCE)
            callsInPlace(catchBlock, InvocationKind.EXACTLY_ONCE)
        }
        tryCatch(InternalName.of<T>(), tryBlock, catchBlock)
    }

    /**
     * Records a `MethodParameters` entry (`visitParameter`) before emitting any code instructions.
     */
    override fun parameterInfo(
        name: String?,
        access: ParameterAccess,
    ) {
        ensureBeforeCode("Method parameter metadata")
        mv.visitParameter(name, access.raw)
    }

    private fun acquireScopedSlot(size: Int): Int {
        val recycled = if (size == 1) freeScopedSlots.pollFirst() else pollContiguousSlotPair()
        if (recycled != null) return recycled
        val allocated = nextLocalSlot
        nextLocalSlot += size
        return allocated
    }

    private fun pollContiguousSlotPair(): Int? {
        val candidate = freeScopedSlots.firstOrNull { (it + 1) in freeScopedSlots }
        if (candidate != null) {
            freeScopedSlots.remove(candidate)
            freeScopedSlots.remove(candidate + 1)
        }
        return candidate
    }

    private fun releaseScopedSlot(
        slot: Int,
        size: Int,
    ) {
        freeScopedSlots.add(slot)
        if (size == 2) {
            freeScopedSlots.add(slot + 1)
        }
    }

    private fun ensureBeforeCode(feature: String) {
        check(!tracker.codeStarted) { "$feature must be declared before emitting method bytecode instructions." }
    }

    private fun checkParameterIndex(parameterIndex: Int) {
        val count = descriptor.parameterCount
        require(parameterIndex in 0 until count) {
            "Parameter index $parameterIndex out of bounds for method '$name${descriptor.value}' ($count parameters)."
        }
    }

    internal fun endCode() {
        tracker.ensureCodeStarted()
        tracker.visitMergeLabel(methodEndLabel)
        for (local in permanentLocals.values) {
            val localName = local.name ?: continue
            mv.visitLocalVariable(
                localName,
                local.type.value,
                null,
                methodStartLabel,
                methodEndLabel,
                local.slot,
            )
        }
        for (entry in scopedLvtEntries) {
            mv.visitLocalVariable(
                entry.name,
                entry.type.value,
                null,
                entry.start,
                entry.end,
                entry.slot,
            )
        }
        mv.visitMaxs(0, 0)
        mv.visitEnd()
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

/**
 * Convenience single-handler `try { ... } catch (...) { ex -> ... }` inside [MethodBuilder] that
 * binds the caught exception to a scoped [Local].
 */
@OptIn(ExperimentalContracts::class)
public inline fun MethodBuilder.tryCatchLocal(
    exceptionType: InternalName?,
    localName: String? = null,
    tryBlock: MethodBuilder.() -> Unit,
    catchBlock: MethodBuilder.(Local) -> Unit,
) {
    contract {
        callsInPlace(tryBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(catchBlock, InvocationKind.EXACTLY_ONCE)
    }
    val exType = (exceptionType ?: InternalName.Throwable).toTypeDescriptor()
    tryCatch(
        exceptionType = exceptionType,
        tryBlock = tryBlock,
        catchBlock = {
            withLocal(exType, localName) { ex ->
                store(ex)
                catchBlock(ex)
            }
        },
    )
}

/**
 * Convenience single-handler `try { ... } catch (...) { ex -> ... }` for reified [Throwable]
 * subtype [T] inside [MethodBuilder].
 */
@OptIn(ExperimentalContracts::class)
@JvmName("tryCatchLocalTyped")
public inline fun <reified T : Throwable> MethodBuilder.tryCatchLocal(
    localName: String? = null,
    tryBlock: MethodBuilder.() -> Unit,
    catchBlock: MethodBuilder.(Local) -> Unit,
) {
    contract {
        callsInPlace(tryBlock, InvocationKind.EXACTLY_ONCE)
        callsInPlace(catchBlock, InvocationKind.EXACTLY_ONCE)
    }
    tryCatchLocal(InternalName.of<T>(), localName, tryBlock, catchBlock)
}

/**
 * Populates a concrete method on this [MethodVisitor] (such as an ASM `MethodNode` or visitor
 * obtained from `ClassVisitor.visitMethod`) using [MethodBuilder] and closes it automatically.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.buildMethod(
    owner: InternalName,
    access: MethodAccess,
    name: String,
    descriptor: MethodDescriptor,
    body: MethodBuilder.() -> Unit,
) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    val builder = MethodBuilder(this, owner, access, name, descriptor)
    builder.body()
    builder.endCode()
}
