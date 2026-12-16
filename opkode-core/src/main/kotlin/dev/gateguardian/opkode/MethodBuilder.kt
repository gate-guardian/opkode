@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ParameterAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.requireClassName
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.TypePath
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
) : PropertyDelegateProvider<Any?, Local> {
    internal var registrar: ((String) -> Local)? = null

    init {
        require(slot >= 0) { "Local variable slot must be >= 0, got $slot" }
        require(!type.isVoid) { "Local variable cannot have void ('V') type" }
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

    /**
     * Names this variable after the delegated property and registers it in the LVT when the
     * owning builder wired a registrar; returns the (possibly re-created) named [Local].
     */
    override fun provideDelegate(
        thisRef: Any?,
        property: KProperty<*>,
    ): Local = registrar?.invoke(property.name) ?: this

    public operator fun getValue(
        thisRef: Any?,
        property: KProperty<*>,
    ): Local = this
}

@BytecodeDsl
public class MethodBuilder internal constructor(
    rawMv: MethodVisitor,
    public val owner: InternalName,
    public val access: MethodAccess,
    public val name: String,
    public val descriptor: MethodDescriptor,
) : CodeEmitter,
    AnnotatableBuilder {
    private class LvtEntry(
        val name: String,
        val type: TypeDescriptor,
        val start: Label,
        val end: Label,
        val slot: Int,
    )

    private val methodStartLabel = Label()

    init {
        owner.requireClassName("Method owner")
    }

    /**
     * [TypeDescriptor] of the owning class declaring this method (`L<owner>;`).
     */
    public val ownerType: TypeDescriptor
        get() = owner.toTypeDescriptor()
    private val methodEndLabel = Label()
    private val parameterTypes: List<TypeDescriptor> by lazy(LazyThreadSafetyMode.NONE) {
        descriptor.parameterTypes
    }

    internal val tracker: CodeReachabilityVisitor = CodeReachabilityVisitor(rawMv, methodStartLabel)

    override val mv: MethodVisitor
        get() = tracker

    private var nextLocalSlot: Int = descriptor.totalParameterSlots(access.isStatic)
    private var ended: Boolean = false
    private val headerEvents = ArrayList<() -> Unit>()
    private var requestedMaxs: Pair<Int, Int>? = null
    private val freeScopedSlots = TreeSet<Int>()
    private val namedLabels = HashMap<Any, Label>()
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

    override val emittedInsnCount: Int
        get() = tracker.emittedInsnCount

    /**
     * Strongly typed handle to slot `0` (`this`) for instance methods and constructors.
     */
    public val thisLocal: Local
        get() {
            check(!isStatic) { "Static method '$name${descriptor.value}' has no 'this' receiver" }
            return Local(0, ownerType, "this")
        }

    /**
     * Loads `this` onto the operand stack.
     */
    public fun loadThis(): Unit = load(thisLocal)

    /**
     * Returns a typed [Local] for parameter [index], optionally registering [name] in the LVT.
     * The result is its own delegate provider: `val x by param(0)` names the variable after
     * the property automatically.
     */
    public fun param(
        index: Int,
        name: String? = null,
    ): Local {
        val slot = descriptor.parameterSlotOffset(index, isStatic)
        val type = parameterTypes[index]
        val local = Local(slot, type, name)
        local.registrar = { propertyName -> param(index, propertyName) }
        if (name != null) {
            permanentLocals[slot] = local
        }
        return local
    }

    /**
     * Loads parameter [index] onto the operand stack.
     */
    public fun loadParam(index: Int): Unit = load(param(index))

    /**
     * Loads all declared method parameters onto the operand stack in order.
     */
    public fun loadAllParams() {
        for (index in parameterTypes.indices) {
            loadParam(index)
        }
    }

    /**
     * Returns the top operand using the return instruction matching this method's declared
     * [descriptor] return type.
     */
    public fun returnValue(): Unit = returnValue(descriptor.returnType)

    /**
     * Allocates a fresh method-wide local variable slot of [type] (advancing by `2` for `J`/`D`).
     * The result is its own delegate provider: `val x by newLocal(type)` names the variable
     * after the property automatically.
     */
    public fun newLocal(
        type: TypeDescriptor,
        name: String? = null,
    ): Local {
        val slot = nextLocalSlot
        val local = Local(slot, type, name)
        nextLocalSlot += local.slotSize
        local.registrar = { propertyName ->
            val named = Local(slot, type, propertyName)
            permanentLocals[slot] = named
            named
        }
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
     * Allocates a block-scoped local variable [Local] of [type], executes [block] returning [R],
     * records an exact `[scopeStart, scopeEnd]` LVT entry when [name] is provided, and releases
     * the slot(s) for reuse.
     */
    @OptIn(ExperimentalContracts::class)
    public fun <R> withLocal(
        type: TypeDescriptor,
        name: String? = null,
        block: MethodBuilder.(Local) -> R,
    ): R {
        contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
        val size = type.slotSize
        val slot = acquireScopedSlot(size)
        val local = Local(slot, type, name)
        val scopeStart = newLabel()
        val scopeEnd = newLabel()
        tracker.visitMergeLabel(scopeStart)
        return try {
            block(local)
        } finally {
            tracker.visitMergeLabel(scopeEnd)
            val localName = local.name
            if (localName != null) {
                scopedLvtEntries.add(LvtEntry(localName, local.type, scopeStart, scopeEnd, local.slot))
            }
            releaseScopedSlot(local.slot, local.slotSize)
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
        noinline block: MethodBuilder.(Local) -> Unit,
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

    override fun label(key: Any): Label = namedLabels.getOrPut(key, ::Label)

    internal fun markMergeLabel(label: Label): Unit = tracker.visitMergeLabel(label)

    /**
     * Emits an annotation onto this method. Header events are buffered and flushed when the
     * method closes, so annotations can be declared at any point inside the method block,
     * even interleaved with instructions.
     */
    override fun annotation(
        type: InternalName,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ) {
        ensureOpen("Method annotations")
        headerEvents.add { mv.annotate(type, visible, block) }
    }

    /**
     * Emits an annotation onto parameter [parameterIndex]. Buffered like [annotation]; can be
     * declared at any point inside the method block.
     */
    public fun paramAnnotation(
        parameterIndex: Int,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        ensureOpen("Parameter annotations")
        checkParameterIndex(parameterIndex)
        headerEvents.add { mv.emitParameterAnnotation(parameterIndex, type, visible, block) }
    }

    /**
     * Emits a reified parameter annotation of annotation class [A] onto [parameterIndex].
     */
    public inline fun <reified A : Annotation> paramAnnotation(
        parameterIndex: Int,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = paramAnnotation(parameterIndex, InternalName.of<A>(), visible, block)

    /**
     * Emits a type annotation on this method's signature/return/receiver/parameter/throws
     * (`visitTypeAnnotation`). Buffered like [annotation]; can be declared at any point inside
     * the method block.
     */
    public fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ) {
        ensureOpen("Method type annotations")
        headerEvents.add { mv.emitTypeAnnotation(target, path, type, visible, block) }
    }

    /**
     * Emits a reified type annotation of annotation class [A] on this method, buffered like [annotation].
     */
    public inline fun <reified A : Annotation> typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(target, path, InternalName.of<A>(), visible, block)

    /**
     * Emits a custom method-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
     * Buffered like [annotation]; can be declared at any point inside the method block.
     */
    public fun attribute(
        name: String,
        data: ByteArray,
    ) {
        ensureOpen("Method attributes")
        headerEvents.add { mv.visitAttribute(rawAttribute(name, data)) }
    }

    /**
     * Requests explicit `maxStack`/`maxLocals` written by [endCode] instead of the default `0, 0`,
     * for use with `ClassWriter(0)` (frames can be emitted via `sameFrame` / `frame`).
     */
    public fun maxs(
        maxStack: Int,
        maxLocals: Int,
    ) {
        requestedMaxs = maxStack to maxLocals
    }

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
     * Emits the mandatory superclass constructor call inside a `<init>` method:
     * `ALOAD 0`, [pushArguments], `INVOKESPECIAL <superName>.<init>`.
     *
     * Must be invoked inside a `constructor { }` (or `<init>` method) body before this object's
     * fields are touched; the JVM verifier requires every constructor to delegate before
     * returning.
     */
    @OptIn(ExperimentalContracts::class)
    public fun invokeSuperConstructor(
        superName: InternalName,
        descriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
        pushArguments: MethodBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(pushArguments, InvocationKind.EXACTLY_ONCE) }
        require(name == "<init>") {
            "invokeSuperConstructor can only be emitted inside a constructor ('<init>'), found '$name'"
        }
        require(descriptor.returnType.isVoid) {
            "Superclass constructor descriptor must return 'V', got '${descriptor.value}'"
        }
        loadThis()
        pushArguments()
        invokeSpecial(superName, "<init>", descriptor)
    }

    /**
     * Emits the mandatory superclass constructor call inside a `<init>` method for reified
     * superclass [T] (`ALOAD 0`, [pushArguments], `INVOKESPECIAL T.<init>`).
     */
    public inline fun <reified T : Any> invokeSuperConstructor(
        descriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
        noinline pushArguments: MethodBuilder.() -> Unit = {},
    ): Unit = invokeSuperConstructor(InternalName.of<T>(), descriptor, pushArguments)

    /**
     * Records a `MethodParameters` entry (`visitParameter`). Buffered like [annotation]; can be
     * declared at any point inside the method block.
     */
    public fun paramInfo(
        name: String?,
        access: ParameterAccess = ParameterAccess.None,
    ) {
        ensureOpen("Method parameter metadata")
        headerEvents.add { mv.visitParameter(name, access.raw) }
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

    private fun ensureOpen(feature: String) {
        check(!ended) { "$feature must be declared before method '$name${descriptor.value}' is closed" }
    }

    private fun checkParameterIndex(parameterIndex: Int) {
        val count = descriptor.parameterCount
        require(parameterIndex in 0 until count) {
            "Parameter index $parameterIndex out of bounds for method '$name${descriptor.value}' ($count parameters)"
        }
    }

    internal fun endCode() {
        ended = true
        for (event in headerEvents) {
            event()
        }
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
        val (maxStack, maxLocals) = requestedMaxs ?: (0 to 0)
        mv.visitMaxs(maxStack, maxLocals)
        mv.visitEnd()
    }
}
