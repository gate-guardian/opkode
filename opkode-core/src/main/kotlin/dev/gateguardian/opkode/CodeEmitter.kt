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
import dev.gateguardian.opkode.model.TypeKind
import dev.gateguardian.opkode.model.normalizeBootstrapArgs
import dev.gateguardian.opkode.model.requireClassName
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
 *
 * Designed for emitting instruction fragments into an ongoing [MethodVisitor] (via
 * `MethodVisitor.emit`) and as the instruction surface of `MethodBuilder` (which adds slot
 * allocation and lifecycle management for complete methods via `ClassVisitor.emitMethod` or
 * `MethodVisitor.emitCode`).
 */
@BytecodeDsl
public interface CodeEmitter {
    public val mv: MethodVisitor

    /**
     * Whether instructions emitted at the current position are statically reachable.
     */
    public val isReachable: Boolean
        get() = true

    /**
     * Number of real instructions emitted so far (frames, labels, line numbers, and metadata
     * excluded), or `-1` when this emitter does not track them. Used by structured control flow
     * to reject ranges that would produce invalid class files.
     */
    public val emittedInsnCount: Int
        get() = -1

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

    /**
     * Returns the top reference operand (`ARETURN`).
     */

    public fun returnValue(type: TypeDescriptor): Unit = mv.visitInsn(returnOpcodeFor(type))

    /**
     * Pushes `null` (`ACONST_NULL`) and returns it (`ARETURN`).
     */
    public fun returnNull() {
        pushNull()
        mv.visitInsn(Opcodes.ARETURN)
    }

    public fun returnDefault(type: TypeDescriptor) {
        pushDefault(type)
        mv.visitInsn(returnOpcodeFor(type))
    }

    public fun newArray(elementType: TypeDescriptor): Unit = emitNewArray(mv, elementType)

    /**
     * Emits `MULTIANEWARRAY` allocating [dimensions] dimensions of [arrayType].
     */
    public fun newMultiArray(
        arrayType: TypeDescriptor,
        dimensions: Int,
    ) {
        require(arrayType.isArray) {
            "MULTIANEWARRAY requires an array type descriptor, got '${arrayType.value}'"
        }
        val maxDims = arrayType.arrayDimensions
        require(dimensions in 1..maxDims) {
            "MULTIANEWARRAY dimensions must be in 1..$maxDims for '${arrayType.value}', got $dimensions"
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

    /**
     * Unboxes the top reference operand into [targetPrimitive] using an exact wrapper `CHECKCAST`
     * (matching JLS §5.1.8 / `javac`), throwing `ClassCastException` on mismatched wrapper types.
     */
    public fun unbox(targetPrimitive: TypeDescriptor): Unit = emitUnbox(mv, targetPrimitive)

    /**
     * Unboxes a `java.lang.Number` (`CHECKCAST java/lang/Number` + `<type>Value()`) into numeric
     * primitive [targetPrimitive] (`byte`, `short`, `int`, `long`, `float`, `double`).
     */
    public fun unboxNumber(targetPrimitive: TypeDescriptor): Unit = emitUnboxNumber(mv, targetPrimitive)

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
    ) {
        require(!(owner.isArray && isInterface)) {
            "Array method owner ('${owner.value}') cannot be invoked as an interface"
        }
        mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner.value, name, descriptor.value, isInterface)
    }

    public fun invokeVirtual(method: MethodRef) {
        require(!(method.owner.isArray && method.isInterface)) {
            "Array method owner ('${method.owner.value}') cannot be invoked as an interface"
        }
        mv.visitMethodInsn(
            Opcodes.INVOKEVIRTUAL,
            method.owner.value,
            method.name,
            method.descriptor.value,
            method.isInterface,
        )
    }

    public fun invokeSpecial(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ) {
        owner.requireClassName("INVOKESPECIAL owner")
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, owner.value, name, descriptor.value, isInterface)
    }

    public fun invokeSpecial(method: MethodRef) {
        method.owner.requireClassName("INVOKESPECIAL owner")
        mv.visitMethodInsn(
            Opcodes.INVOKESPECIAL,
            method.owner.value,
            method.name,
            method.descriptor.value,
            method.isInterface,
        )
    }

    public fun invokeStatic(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ) {
        owner.requireClassName("INVOKESTATIC owner")
        mv.visitMethodInsn(Opcodes.INVOKESTATIC, owner.value, name, descriptor.value, isInterface)
    }

    public fun invokeStatic(method: MethodRef) {
        method.owner.requireClassName("INVOKESTATIC owner")
        mv.visitMethodInsn(
            Opcodes.INVOKESTATIC,
            method.owner.value,
            method.name,
            method.descriptor.value,
            method.isInterface,
        )
    }

    public fun invokeInterface(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
    ) {
        owner.requireClassName("INVOKEINTERFACE owner")
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, owner.value, name, descriptor.value, true)
    }

    public fun invokeInterface(method: MethodRef) {
        method.owner.requireClassName("INVOKEINTERFACE owner")
        mv.visitMethodInsn(Opcodes.INVOKEINTERFACE, method.owner.value, method.name, method.descriptor.value, true)
    }

    /**
     * Emits an `INVOKEDYNAMIC` instruction with [bootstrapArgs] list.
     */
    public fun invokeDynamic(
        name: String,
        descriptor: MethodDescriptor,
        bootstrapMethod: Handle,
        bootstrapArgs: List<Any>,
    ) {
        require(name.isNotEmpty()) { "invokeDynamic name must not be empty" }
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
    public fun lambda(
        sam: SamMethod,
        factoryDescriptor: MethodDescriptor,
        implementation: Handle,
        flags: Int = 0,
        markerInterfaces: List<InternalName> = emptyList(),
        bridges: List<MethodDescriptor> = emptyList(),
    ) {
        require(factoryDescriptor.returnType.isObject) {
            "Lambda factory descriptor must return the target functional interface, got '${factoryDescriptor.value}'"
        }
        for (marker in markerInterfaces) {
            marker.requireClassName("Lambda marker interface")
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
            "String concat descriptor must return Ljava/lang/String;, got '${descriptor.value}'"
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
            "String concat descriptor must return Ljava/lang/String;, got '${descriptor.value}'"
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
            "NEW instruction target cannot be an array type ('${type.value}'); use newArray/newMultiArray"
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
     * Returns the [Label] registered under [key] in this emitter's scope, creating it on first
     * access. Keys are matched by `equals`/`hashCode`, so any stable object works — strings,
     * enum entries, or domain-specific sentinels.
     */
    public fun label(key: Any): Label

    /**
     * Visits [label] at the current bytecode position.
     */
    public fun markLabel(label: Label): Unit = mv.visitLabel(label)

    /**
     * Emits an unconditional `GOTO` to [target].
     */
    public fun goto(target: Label): Unit = mv.visitJumpInsn(Opcodes.GOTO, target)

    /**
     * Emits a legacy `JSR` subroutine jump to [target], pushing a return address onto the stack.
     *
     * `JSR`/`RET` are only verifiable in classfile versions up to 50.0 (Java 5); modern JVMs
     * reject them, so prefer `tryCatch`/`ifThenElse`-style structured control flow.
     */
    public fun jsr(target: Label): Unit = mv.visitJumpInsn(Opcodes.JSR, target)

    /**
     * Emits a legacy `RET` returning from a `jsr` subroutine to the return address stored in
     * local variable [slot].
     *
     * `RET` is only verifiable in classfile versions up to 50.0 (Java 5); modern JVMs reject it.
     */
    public fun ret(slot: Int): Unit = mv.visitVarInsn(Opcodes.RET, slot)

    /**
     * Emits a conditional jump to [target] when [comparison] holds, using the comparison's direct
     * branch opcode. Operand shape depends on the [Comparison] member: the six relational
     * operators test one `int` against zero, [Comparison.IsNull]/[Comparison.IsNonNull] test one
     * reference, and [Comparison.RefSame]/[Comparison.RefNotSame] compare two references.
     */
    public fun jumpIf(
        comparison: Comparison,
        target: Label,
    ): Unit = mv.visitJumpInsn(comparison.opcode, target)

    /**
     * Compares two numeric operands of [type] and jumps to [target] when the relational
     * [comparison] holds. Int-flavored types (`boolean`/`byte`/`char`/`short`/`int`) branch
     * directly (`IF_ICMPxx`); `long` compares through `LCMP` and `float`/`double` through
     * `FCMPG`/`FCMPL`/`DCMPG`/`DCMPL` followed by a zero-test branch.
     *
     * By default [nanGreater] matches Java semantics where `NaN` evaluates `false` for
     * `<`, `<=`, `>`, `>=`, `==` and `true` for `!=`; it is meaningless for integral types.
     */
    public fun jumpIfCompare(
        comparison: Comparison,
        type: TypeDescriptor,
        target: Label,
        nanGreater: Boolean = comparison.defaultNanGreater,
    ) {
        require(comparison.isRelational) {
            "jumpIfCompare requires a relational comparison (Eq..Le), got $comparison"
        }
        when (type.kind) {
            TypeKind.Boolean, TypeKind.Byte, TypeKind.Char, TypeKind.Short, TypeKind.Int -> {
                mv.visitJumpInsn(comparison.intBinaryOpcode, target)
            }

            TypeKind.Long -> {
                compareLong()
                jumpIf(comparison, target)
            }

            TypeKind.Float -> {
                compareFloat(nanGreater)
                jumpIf(comparison, target)
            }

            TypeKind.Double -> {
                compareDouble(nanGreater)
                jumpIf(comparison, target)
            }

            else -> {
                throw IllegalArgumentException(
                    "jumpIfCompare requires a primitive numeric or boolean type, got '${type.value}'",
                )
            }
        }
    }

    /**
     * Emits a low-level `TABLESWITCH` instruction supporting arbitrary labels and fallthrough.
     */
    public fun tableSwitch(
        min: Int,
        max: Int,
        defaultLabel: Label,
        vararg labels: Label,
    ) {
        require(min <= max) { "TABLESWITCH requires min <= max, got min=$min, max=$max" }
        val expectedSize = max.toLong() - min.toLong() + 1L
        require(labels.size.toLong() == expectedSize) {
            "TABLESWITCH for $min..$max requires $expectedSize labels, got ${labels.size}"
        }
        mv.visitTableSwitchInsn(min, max, defaultLabel, *labels)
    }

    /**
     * Emits a low-level `TABLESWITCH` instruction supporting arbitrary labels and fallthrough.
     */
    public fun tableSwitch(
        min: Int,
        max: Int,
        defaultLabel: Label,
        labels: List<Label>,
    ): Unit = tableSwitch(min, max, defaultLabel, *labels.toTypedArray())

    /**
     * Emits a low-level `LOOKUPSWITCH` instruction with strictly ascending [keys] and matching
     * [labels], supporting arbitrary jump targets and fallthrough.
     */
    public fun lookupSwitch(
        defaultLabel: Label,
        keys: IntArray,
        labels: Array<Label>,
    ) {
        require(keys.size == labels.size) {
            "LOOKUPSWITCH requires keys.size == labels.size (${keys.size} vs ${labels.size})"
        }
        for (index in 1 until keys.size) {
            require(keys[index - 1] < keys[index]) {
                "LOOKUPSWITCH keys must be strictly ascending, found ${keys[index - 1]} before ${keys[index]}"
            }
        }
        mv.visitLookupSwitchInsn(defaultLabel, keys, labels)
    }

    /**
     * Emits a low-level `LOOKUPSWITCH` instruction sorted by key from [entries].
     */
    public fun lookupSwitch(
        defaultLabel: Label,
        entries: Map<Int, Label>,
    ) {
        val sorted = entries.entries.sortedBy { it.key }
        val keys = IntArray(sorted.size) { index -> sorted[index].key }
        val labels = Array(sorted.size) { index -> sorted[index].value }
        mv.visitLookupSwitchInsn(defaultLabel, keys, labels)
    }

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
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = mv.emitTryCatchAnnotation(target, path, type, visible, block)

    /**
     * Writes a `LocalVariableTable` entry covering [start] to [end] (`visitLocalVariable`).
     *
     * `MethodBuilder` already emits entries for `local`/`withLocal` slots automatically; this
     * is the escape hatch for entries outside that model — parameter names for debuggability,
     * generic [signature]s, or ranges narrower than a local's scope.
     */
    public fun localVariable(
        name: String,
        type: TypeDescriptor,
        signature: String? = null,
        start: Label,
        end: Label,
        slot: Int,
    ): Unit = mv.visitLocalVariable(name, type.value, signature, start, end, slot)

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

@PublishedApi
@JvmSynthetic
internal fun CodeEmitter.markMergeLabelInternal(label: Label) {
    when (this) {
        is MethodBuilder -> markMergeLabel(label)
        is MethodVisitorCodeEmitter -> markMergeLabel(label)
        else -> markLabel(label)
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
 * Visits the label registered under [key] (resolved via [CodeEmitter.label]) at the current
 * bytecode position and returns it, so it can be targeted by `goto`/`jumpIf`.
 */
public fun CodeEmitter.markLabel(key: Any): Label {
    val resolved = label(key)
    markMergeLabelInternal(resolved)
    return resolved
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
        "Constructor descriptor must return 'V', got '${constructorDescriptor.value}'"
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
    require(constructor.name == "<init>") { "construct(MethodRef) requires '<init>', got '${constructor.name}'" }
    construct(constructor.owner, constructor.descriptor, pushArguments)
}

private fun requireFieldAccess(
    owner: InternalName,
    name: String,
    type: TypeDescriptor,
) {
    require(!owner.isArray) { "Field owner for '$name' cannot be an array type ('${owner.value}')" }
    require(!type.isVoid) { "Field '$name' cannot have void ('V') type" }
}

/**
 * Wraps [mv] in a [CodeEmitter] with lightweight reachability tracking.
 */
public fun CodeEmitter(mv: MethodVisitor): CodeEmitter = MethodVisitorCodeEmitter(mv)

/**
 * Opens a [CodeEmitter] DSL scope for emitting instruction fragments into an ongoing [MethodVisitor].
 *
 * For generating or replacing a complete method with parameter/local slot allocation and automatic
 * `visitMaxs`/`visitEnd`, prefer `ClassVisitor.emitMethod` or `MethodVisitor.emitCode`.
 */
@OptIn(ExperimentalContracts::class)
public inline fun MethodVisitor.emit(block: CodeEmitter.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    CodeEmitter(this).block()
}

private class MethodVisitorCodeEmitter(
    rawMv: MethodVisitor,
) : CodeEmitter {
    private val tracker = CodeReachabilityVisitor(rawMv, startLabel = null)
    private val namedLabels by lazy(LazyThreadSafetyMode.NONE) { HashMap<Any, Label>() }

    override val mv: MethodVisitor
        get() = tracker

    override val isReachable: Boolean
        get() = tracker.isReachable

    override val emittedInsnCount: Int
        get() = tracker.emittedInsnCount

    override fun label(key: Any): Label = namedLabels.getOrPut(key, ::Label)

    fun markMergeLabel(label: Label): Unit = tracker.visitMergeLabel(label)
}
