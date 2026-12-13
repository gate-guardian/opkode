@file:JvmName("CodeEmitters")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.BootstrapMethods
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.SamMethod
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.normalizeBootstrapArgs
import org.objectweb.asm.ConstantDynamic
import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.TypePath
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty

private const val ALT_FLAG_MARKERS: Int = 2
private const val ALT_FLAG_BRIDGES: Int = 4

/**
 * Polymorphic streaming bytecode instruction emitter wrapping an ASM [MethodVisitor].
 */
@BytecodeDsl
public interface CodeEmitter {
    public val mv: MethodVisitor

    /**
     * Whether instructions emitted at the current position are statically reachable.
     */
    public val isReachable: Boolean
        get() = true

    public fun insn(opcode: Int): Unit = mv.visitInsn(opcode)

    public fun nop(): Unit = mv.visitInsn(Opcodes.NOP)

    public fun pop(): Unit = mv.visitInsn(Opcodes.POP)

    public fun pop2(): Unit = mv.visitInsn(Opcodes.POP2)

    /**
     * Pops one operand of [type] from the stack (`POP`, `POP2`, or no-op for `void`).
     */
    public fun pop(type: TypeDescriptor) {
        when (type.slotSize) {
            1 -> pop()
            2 -> pop2()
        }
    }

    public fun dup(): Unit = mv.visitInsn(Opcodes.DUP)

    /**
     * Duplicates the top operand of [type] on the stack (`DUP`, `DUP2`, or no-op for `void`).
     */
    public fun dup(type: TypeDescriptor) {
        when (type.slotSize) {
            1 -> dup()
            2 -> dup2()
        }
    }

    public fun dupX1(): Unit = mv.visitInsn(Opcodes.DUP_X1)

    public fun dupX2(): Unit = mv.visitInsn(Opcodes.DUP_X2)

    public fun dup2(): Unit = mv.visitInsn(Opcodes.DUP2)

    public fun dup2X1(): Unit = mv.visitInsn(Opcodes.DUP2_X1)

    public fun dup2X2(): Unit = mv.visitInsn(Opcodes.DUP2_X2)

    public fun swap(): Unit = mv.visitInsn(Opcodes.SWAP)

    public fun pushNull(): Unit = mv.visitInsn(Opcodes.ACONST_NULL)

    public fun push(value: Boolean): Unit = mv.visitInsn(if (value) Opcodes.ICONST_1 else Opcodes.ICONST_0)

    public fun push(value: Byte): Unit = emitPushInt(mv, value.toInt())

    public fun push(value: Short): Unit = emitPushInt(mv, value.toInt())

    public fun push(value: Char): Unit = emitPushInt(mv, value.code)

    public fun push(value: Int): Unit = emitPushInt(mv, value)

    public fun push(value: Long): Unit = emitPushLong(mv, value)

    public fun push(value: Float): Unit = emitPushFloat(mv, value)

    public fun push(value: Double): Unit = emitPushDouble(mv, value)

    public fun push(value: String): Unit = mv.visitLdcInsn(value)

    public fun push(type: TypeDescriptor): Unit = emitPushType(mv, type)

    public fun push(type: InternalName): Unit = mv.visitLdcInsn(type.toAsmType())

    public fun push(descriptor: MethodDescriptor): Unit = mv.visitLdcInsn(descriptor.toAsmType())

    public fun push(handle: Handle): Unit = mv.visitLdcInsn(handle)

    public fun push(constantDynamic: ConstantDynamic): Unit = mv.visitLdcInsn(constantDynamic)

    public fun pushConstant(value: Any?): Unit = emitPushConstant(mv, value)

    public fun pushDefault(type: TypeDescriptor): Unit = emitPushDefault(mv, type)

    public fun load(
        slot: Int,
        type: TypeDescriptor,
    ): Unit = mv.visitVarInsn(loadOpcodeFor(type), slot)

    public fun store(
        slot: Int,
        type: TypeDescriptor,
    ): Unit = mv.visitVarInsn(storeOpcodeFor(type), slot)

    public fun iinc(
        slot: Int,
        increment: Int = 1,
    ): Unit = mv.visitIincInsn(slot, increment)

    public fun returnVoid(): Unit = mv.visitInsn(Opcodes.RETURN)

    public fun returnValue(type: TypeDescriptor): Unit = mv.visitInsn(returnOpcodeFor(type))

    public fun returnDefault(type: TypeDescriptor) {
        pushDefault(type)
        mv.visitInsn(returnOpcodeFor(type))
    }

    public fun newArray(elementType: TypeDescriptor): Unit = emitNewArray(mv, elementType)

    /**
     * Emits `MULTIANEWARRAY` allocating [dimensions] dimensions of [arrayType].
     */
    public fun multiANewArray(
        arrayType: TypeDescriptor,
        dimensions: Int,
    ) {
        require(arrayType.isArray) {
            "MULTIANEWARRAY requires an array type descriptor, got '${arrayType.value}'."
        }
        val maxDims = arrayType.arrayDimensions
        require(dimensions in 1..maxDims) {
            "MULTIANEWARRAY dimensions must be in 1..$maxDims for '${arrayType.value}', got $dimensions."
        }
        mv.visitMultiANewArrayInsn(arrayType.value, dimensions)
    }

    public fun arrayLoad(elementType: TypeDescriptor): Unit = mv.visitInsn(arrayLoadOpcodeFor(elementType))

    public fun arrayStore(elementType: TypeDescriptor): Unit = mv.visitInsn(arrayStoreOpcodeFor(elementType))

    public fun arrayLength(): Unit = mv.visitInsn(Opcodes.ARRAYLENGTH)

    public fun add(type: TypeDescriptor): Unit =
        mv.visitInsn(numericOpcode(type, Opcodes.IADD, Opcodes.LADD, Opcodes.FADD, Opcodes.DADD))

    public fun sub(type: TypeDescriptor): Unit =
        mv.visitInsn(numericOpcode(type, Opcodes.ISUB, Opcodes.LSUB, Opcodes.FSUB, Opcodes.DSUB))

    public fun mul(type: TypeDescriptor): Unit =
        mv.visitInsn(numericOpcode(type, Opcodes.IMUL, Opcodes.LMUL, Opcodes.FMUL, Opcodes.DMUL))

    public fun div(type: TypeDescriptor): Unit =
        mv.visitInsn(numericOpcode(type, Opcodes.IDIV, Opcodes.LDIV, Opcodes.FDIV, Opcodes.DDIV))

    public fun rem(type: TypeDescriptor): Unit =
        mv.visitInsn(numericOpcode(type, Opcodes.IREM, Opcodes.LREM, Opcodes.FREM, Opcodes.DREM))

    public fun neg(type: TypeDescriptor): Unit =
        mv.visitInsn(numericOpcode(type, Opcodes.INEG, Opcodes.LNEG, Opcodes.FNEG, Opcodes.DNEG))

    public fun shl(type: TypeDescriptor): Unit = mv.visitInsn(integralOpcode(type, Opcodes.ISHL, Opcodes.LSHL))

    public fun shr(type: TypeDescriptor): Unit = mv.visitInsn(integralOpcode(type, Opcodes.ISHR, Opcodes.LSHR))

    public fun ushr(type: TypeDescriptor): Unit = mv.visitInsn(integralOpcode(type, Opcodes.IUSHR, Opcodes.LUSHR))

    public fun bitAnd(type: TypeDescriptor): Unit = mv.visitInsn(integralOpcode(type, Opcodes.IAND, Opcodes.LAND))

    public fun bitOr(type: TypeDescriptor): Unit = mv.visitInsn(integralOpcode(type, Opcodes.IOR, Opcodes.LOR))

    public fun bitXor(type: TypeDescriptor): Unit = mv.visitInsn(integralOpcode(type, Opcodes.IXOR, Opcodes.LXOR))

    /**
     * Emits `LCMP` comparing two `long` operands on the stack.
     */
    public fun compareLong(): Unit = insn(Opcodes.LCMP)

    /**
     * Emits `FCMPG` or `FCMPL` comparing two `float` operands on the stack.
     */
    public fun compareFloat(nanGreater: Boolean = true): Unit = insn(if (nanGreater) Opcodes.FCMPG else Opcodes.FCMPL)

    /**
     * Emits `DCMPG` or `DCMPL` comparing two `double` operands on the stack.
     */
    public fun compareDouble(nanGreater: Boolean = true): Unit = insn(if (nanGreater) Opcodes.DCMPG else Opcodes.DCMPL)

    public fun convertPrimitive(
        from: TypeDescriptor,
        to: TypeDescriptor,
    ): Unit = emitConvertPrimitive(mv, from, to)

    public fun box(type: TypeDescriptor): Unit = emitBox(mv, type)

    public fun unbox(targetPrimitive: TypeDescriptor): Unit = emitUnbox(mv, targetPrimitive)

    public fun getField(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ) {
        requireFieldAccess(owner, name, type)
        mv.visitFieldInsn(Opcodes.GETFIELD, owner.value, name, type.value)
    }

    public fun getField(field: FieldRef): Unit =
        mv.visitFieldInsn(Opcodes.GETFIELD, field.owner.value, field.name, field.type.value)

    public fun putField(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ) {
        requireFieldAccess(owner, name, type)
        mv.visitFieldInsn(Opcodes.PUTFIELD, owner.value, name, type.value)
    }

    public fun putField(field: FieldRef): Unit =
        mv.visitFieldInsn(Opcodes.PUTFIELD, field.owner.value, field.name, field.type.value)

    public fun getStatic(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ) {
        requireFieldAccess(owner, name, type)
        mv.visitFieldInsn(Opcodes.GETSTATIC, owner.value, name, type.value)
    }

    public fun getStatic(field: FieldRef): Unit =
        mv.visitFieldInsn(Opcodes.GETSTATIC, field.owner.value, field.name, field.type.value)

    public fun putStatic(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ) {
        requireFieldAccess(owner, name, type)
        mv.visitFieldInsn(Opcodes.PUTSTATIC, owner.value, name, type.value)
    }

    public fun putStatic(field: FieldRef): Unit =
        mv.visitFieldInsn(Opcodes.PUTSTATIC, field.owner.value, field.name, field.type.value)

    public fun invokeVirtual(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ): Unit = mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner.value, name, descriptor.value, isInterface)

    public fun invokeVirtual(method: MethodRef): Unit =
        mv.visitMethodInsn(
            Opcodes.INVOKEVIRTUAL,
            method.owner.value,
            method.name,
            method.descriptor.value,
            method.isInterface,
        )

    public fun invokeSpecial(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ): Unit = mv.visitMethodInsn(Opcodes.INVOKESPECIAL, owner.value, name, descriptor.value, isInterface)

    public fun invokeSpecial(method: MethodRef): Unit =
        mv.visitMethodInsn(
            Opcodes.INVOKESPECIAL,
            method.owner.value,
            method.name,
            method.descriptor.value,
            method.isInterface,
        )

    public fun invokeStatic(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ): Unit = mv.visitMethodInsn(Opcodes.INVOKESTATIC, owner.value, name, descriptor.value, isInterface)

    public fun invokeStatic(method: MethodRef): Unit =
        mv.visitMethodInsn(
            Opcodes.INVOKESTATIC,
            method.owner.value,
            method.name,
            method.descriptor.value,
            method.isInterface,
        )

    public fun invokeInterface(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
    ): Unit = mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, owner.value, name, descriptor.value, true)

    public fun invokeInterface(method: MethodRef): Unit =
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, method.owner.value, method.name, method.descriptor.value, true)

    /**
     * Emits an `INVOKEDYNAMIC` instruction with [bootstrapArgs] list.
     */
    public fun invokeDynamic(
        name: String,
        descriptor: MethodDescriptor,
        bootstrapMethod: Handle,
        bootstrapArgs: List<Any>,
    ) {
        require(name.isNotEmpty()) { "invokeDynamic name must not be empty." }
        val normalized = normalizeBootstrapArgs(bootstrapArgs)
        mv.visitInvokeDynamicInsn(name, descriptor.value, bootstrapMethod, *normalized)
    }

    /**
     * Emits an `INVOKEDYNAMIC` instruction with variadic [bootstrapArgs].
     */
    public fun invokeDynamic(
        name: String,
        descriptor: MethodDescriptor,
        bootstrapMethod: Handle,
        vararg bootstrapArgs: Any,
    ): Unit = invokeDynamic(name, descriptor, bootstrapMethod, bootstrapArgs.asList())

    /**
     * Emits a `LambdaMetafactory` (or `LambdaAltMetafactory` when [flags], [markerInterfaces], or
     * [bridges] are provided) `INVOKEDYNAMIC` call-site instantiating [sam] backed by [implementation].
     */
    public fun invokeLambda(
        sam: SamMethod,
        factoryDescriptor: MethodDescriptor,
        implementation: Handle,
        flags: Int = 0,
        markerInterfaces: List<InternalName> = emptyList(),
        bridges: List<MethodDescriptor> = emptyList(),
    ) {
        require(factoryDescriptor.returnType.isObject) {
            "Lambda factory descriptor must return the target functional interface, got '${factoryDescriptor.value}'."
        }
        if (flags == 0 && markerInterfaces.isEmpty() && bridges.isEmpty()) {
            mv.visitInvokeDynamicInsn(
                sam.name,
                factoryDescriptor.value,
                BootstrapMethods.LambdaMetafactory,
                sam.erasedDescriptor.toAsmType(),
                implementation,
                sam.instantiatedDescriptor.toAsmType(),
            )
            return
        }
        var effectiveFlags = flags
        if (markerInterfaces.isNotEmpty()) {
            effectiveFlags = effectiveFlags or ALT_FLAG_MARKERS
        }
        if (bridges.isNotEmpty()) {
            effectiveFlags = effectiveFlags or ALT_FLAG_BRIDGES
        }
        val altArgs =
            buildList {
                add(sam.erasedDescriptor.toAsmType())
                add(implementation)
                add(sam.instantiatedDescriptor.toAsmType())
                add(effectiveFlags)
                if (markerInterfaces.isNotEmpty()) {
                    add(markerInterfaces.size)
                    for (marker in markerInterfaces) {
                        add(marker.toAsmType())
                    }
                }
                if (bridges.isNotEmpty()) {
                    add(bridges.size)
                    for (bridge in bridges) {
                        add(bridge.toAsmType())
                    }
                }
            }
        mv.visitInvokeDynamicInsn(
            sam.name,
            factoryDescriptor.value,
            BootstrapMethods.LambdaAltMetafactory,
            *altArgs.toTypedArray(),
        )
    }

    /**
     * Emits a Java 9+ `StringConcatFactory.makeConcat` `INVOKEDYNAMIC` instruction.
     */
    public fun stringConcat(descriptor: MethodDescriptor) {
        require(descriptor.returnType == TypeDescriptor.String) {
            "String concat descriptor must return Ljava/lang/String;, got '${descriptor.value}'."
        }
        invokeDynamic("makeConcat", descriptor, BootstrapMethods.StringConcat)
    }

    /**
     * Emits a Java 9+ `StringConcatFactory.makeConcatWithConstants` `INVOKEDYNAMIC` instruction.
     */
    public fun stringConcat(
        recipe: String,
        descriptor: MethodDescriptor,
        constants: List<Any>,
    ) {
        require(descriptor.returnType == TypeDescriptor.String) {
            "String concat descriptor must return Ljava/lang/String;, got '${descriptor.value}'."
        }
        val args =
            buildList(constants.size + 1) {
                add(recipe)
                addAll(constants)
            }
        invokeDynamic("makeConcatWithConstants", descriptor, BootstrapMethods.StringConcatWithConstants, args)
    }

    /**
     * Emits a Java 9+ `StringConcatFactory.makeConcatWithConstants` `INVOKEDYNAMIC` instruction.
     */
    public fun stringConcat(
        recipe: String,
        descriptor: MethodDescriptor,
        vararg constants: Any,
    ): Unit = stringConcat(recipe, descriptor, constants.asList())

    public fun newObject(type: InternalName) {
        require(!type.isArray) {
            "NEW instruction target cannot be an array type ('${type.value}'); use newArray/multiANewArray."
        }
        mv.visitTypeInsn(Opcodes.NEW, type.value)
    }

    public fun checkCast(type: TypeDescriptor): Unit = mv.visitTypeInsn(Opcodes.CHECKCAST, type.toInternalName().value)

    public fun checkCast(type: InternalName): Unit = mv.visitTypeInsn(Opcodes.CHECKCAST, type.value)

    public fun instanceOf(type: TypeDescriptor): Unit =
        mv.visitTypeInsn(Opcodes.INSTANCEOF, type.toInternalName().value)

    public fun instanceOf(type: InternalName): Unit = mv.visitTypeInsn(Opcodes.INSTANCEOF, type.value)

    public fun throwException(): Unit = mv.visitInsn(Opcodes.ATHROW)

    public fun monitorEnter(): Unit = mv.visitInsn(Opcodes.MONITORENTER)

    public fun monitorExit(): Unit = mv.visitInsn(Opcodes.MONITOREXIT)

    /**
     * Creates a fresh unbound [Label].
     */
    public fun newLabel(): Label = Label()

    /**
     * Returns a named [Label] scoped to this emitter, creating it on first access.
     */
    public fun label(name: String): Label =
        throw UnsupportedOperationException("Named labels are not supported by ${this::class.java.name}.")

    /**
     * Visits [label] at the current bytecode position.
     */
    public fun markLabel(label: Label): Unit = mv.visitLabel(label)

    /**
     * Emits an unconditional `GOTO` to [target].
     */
    public fun goto(target: Label): Unit = mv.visitJumpInsn(Opcodes.GOTO, target)

    /**
     * Emits a conditional jump to [target] when [condition] holds.
     */
    public fun jumpIf(
        condition: Condition,
        target: Label,
    ): Unit = mv.visitJumpInsn(condition.opcode, target)

    /**
     * Creates and marks a fresh label at the current position and records [line] in `LineNumberTable`.
     */
    public fun lineNumber(line: Int) {
        val start = newLabel()
        markLabel(start)
        mv.visitLineNumber(line, start)
    }

    /**
     * Records [line] in `LineNumberTable` anchored at [start].
     */
    public fun lineNumber(
        line: Int,
        start: Label,
    ): Unit = mv.visitLineNumber(line, start)

    /**
     * Emits an instruction-level type annotation on the most recently emitted instruction
     * (`visitInsnAnnotation`). Call immediately after the target instruction — it
     * retro-annotates the last-emitted instruction.
     */
    public fun insnAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitInsnAnnotation(target, path, type, visible, block)

    /**
     * Emits an instruction-level type annotation on the most recently emitted instruction
     * (`visitInsnAnnotation`).
     */
    public fun insnAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitInsnAnnotation(target, path, type, visible, block)

    /**
     * Emits a type annotation on a catch block's exception parameter (`visitTryCatchAnnotation`).
     */
    public fun tryCatchAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitTryCatchAnnotation(target, path, type, visible, block)

    /**
     * Emits a type annotation on a catch block's exception parameter (`visitTryCatchAnnotation`).
     */
    public fun tryCatchAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitTryCatchAnnotation(target, path, type, visible, block)

    /**
     * Emits a type annotation on local variables occupying [index] slots over the parallel
     * [start]/[end] label ranges (`visitLocalVariableAnnotation`).
     */
    public fun localVariableAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        start: Array<out Label>,
        end: Array<out Label>,
        index: IntArray,
        type: TypeDescriptor,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitLocalVariableAnnotation(target, path, start, end, index, type, visible, block)

    /**
     * Emits a type annotation on local variables occupying [index] slots over the parallel
     * [start]/[end] label ranges (`visitLocalVariableAnnotation`).
     */
    public fun localVariableAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        start: Array<out Label>,
        end: Array<out Label>,
        index: IntArray,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitLocalVariableAnnotation(target, path, start, end, index, type, visible, block)
}

internal interface ReachabilityAwareEmitter : CodeEmitter {
    fun markMergeLabel(label: Label)
}

@PublishedApi
@JvmSynthetic
internal fun CodeEmitter.markMergeLabelInternal(label: Label) {
    if (this is ReachabilityAwareEmitter) {
        markMergeLabel(label)
    } else {
        markLabel(label)
    }
}

/**
 * Declares a named [Label] property delegate scoped to this [CodeEmitter], using the delegated
 * property's name.
 */
public fun CodeEmitter.label(): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, Label>> =
    PropertyDelegateProvider { _, property ->
        val resolved = label(property.name)
        ReadOnlyProperty { _, _ -> resolved }
    }

/**
 * Allocates and initializes an instance of [type] (`NEW`, `DUP`, arguments, `INVOKESPECIAL <init>`).
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.construct(
    type: InternalName,
    constructorDescriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
    crossinline pushArguments: E.() -> Unit = {},
) {
    contract { callsInPlace(pushArguments, InvocationKind.EXACTLY_ONCE) }
    require(constructorDescriptor.returnType.isVoid) {
        "Constructor descriptor must return 'V', got '${constructorDescriptor.value}'."
    }
    newObject(type)
    dup()
    pushArguments()
    invokeSpecial(type, "<init>", constructorDescriptor)
}

/**
 * Allocates and initializes an instance of reified type [T] (`NEW`, `DUP`, arguments, `INVOKESPECIAL <init>`).
 */
@OptIn(ExperimentalContracts::class)
public inline fun <reified T : Any> CodeEmitter.construct(
    constructorDescriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
    crossinline pushArguments: CodeEmitter.() -> Unit = {},
) {
    contract { callsInPlace(pushArguments, InvocationKind.EXACTLY_ONCE) }
    construct(InternalName.of<T>(), constructorDescriptor, pushArguments)
}

/**
 * Allocates and initializes an instance using [constructor] (`NEW`, `DUP`, arguments, `INVOKESPECIAL <init>`).
 */
@OptIn(ExperimentalContracts::class)
public inline fun <E : CodeEmitter> E.construct(
    constructor: MethodRef,
    crossinline pushArguments: E.() -> Unit = {},
) {
    contract { callsInPlace(pushArguments, InvocationKind.EXACTLY_ONCE) }
    require(constructor.name == "<init>") { "construct(MethodRef) requires '<init>', got '${constructor.name}'." }
    construct(constructor.owner, constructor.descriptor, pushArguments)
}

private fun requireFieldAccess(
    owner: InternalName,
    name: String,
    type: TypeDescriptor,
) {
    require(!owner.isArray) { "Field owner for '$name' cannot be an array type ('${owner.value}')." }
    require(!type.isVoid) { "Field '$name' cannot have void ('V') type." }
}

/**
 * Wraps [mv] in a [CodeEmitter] with lightweight reachability tracking.
 */
public fun CodeEmitter(mv: MethodVisitor): CodeEmitter = MethodVisitorCodeEmitter(mv)

/**
 * Opens a [CodeEmitter] DSL scope over this [MethodVisitor].
 */
@OptIn(ExperimentalContracts::class)
public inline fun MethodVisitor.emit(crossinline block: CodeEmitter.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    CodeEmitter(this).block()
}

private class MethodVisitorCodeEmitter(
    rawMv: MethodVisitor,
) : ReachabilityAwareEmitter {
    private val tracker = CodeReachabilityVisitor(rawMv, startLabel = null)
    private val namedLabels by lazy(LazyThreadSafetyMode.NONE) { HashMap<String, Label>() }

    override val mv: MethodVisitor
        get() = tracker

    override val isReachable: Boolean
        get() = tracker.isReachable

    override fun label(name: String): Label = namedLabels.getOrPut(name, ::Label)

    override fun markMergeLabel(label: Label): Unit = tracker.visitMergeLabel(label)
}
