@file:JvmName("CodeEmitterExtensions")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.Label
import org.objectweb.asm.TypePath

/**
 * Pops one operand of reified type [T] from the stack (`POP`, `POP2`, or no-op for `void`).
 */
public inline fun <reified T> CodeEmitter.pop(): Unit = pop(TypeDescriptor.of<T>())

/**
 * Duplicates the top operand of reified type [T] on the stack (`DUP`, `DUP2`, or no-op for `void`).
 */
public inline fun <reified T> CodeEmitter.dup(): Unit = dup(TypeDescriptor.of<T>())

/**
 * Pushes a class constant or primitive `TYPE` field for reified type [T].
 */
public inline fun <reified T> CodeEmitter.pushType(): Unit = push(TypeDescriptor.of<T>())

/**
 * Pushes the JVM default zero/null value for reified type [T].
 */
public inline fun <reified T> CodeEmitter.pushDefault(): Unit = pushDefault(TypeDescriptor.of<T>())

/**
 * Loads local variable [slot] typed as reified [T].
 */
public inline fun <reified T> CodeEmitter.load(slot: Int): Unit = load(slot, TypeDescriptor.of<T>())

/**
 * Stores the top operand into local variable [slot] typed as reified [T].
 */
public inline fun <reified T> CodeEmitter.store(slot: Int): Unit = store(slot, TypeDescriptor.of<T>())

/**
 * Returns the top operand as reified type [T].
 */
public inline fun <reified T> CodeEmitter.returnValue(): Unit = returnValue(TypeDescriptor.of<T>())

/**
 * Pushes the default value for reified type [T] and returns it.
 */
public inline fun <reified T> CodeEmitter.returnDefault(): Unit = returnDefault(TypeDescriptor.of<T>())

/**
 * Emits `NEW` for reified reference type [T].
 */
public inline fun <reified T : Any> CodeEmitter.newObject(): Unit = newObject(InternalName.of<T>())

/**
 * Emits `ANEWARRAY` or `NEWARRAY` for reified element type [T].
 */
public inline fun <reified T> CodeEmitter.newArray(): Unit = newArray(TypeDescriptor.of<T>())

/**
 * Emits `MULTIANEWARRAY` allocating [dimensions] dimensions of reified array type [T].
 */
public inline fun <reified T> CodeEmitter.newMultiArray(dimensions: Int): Unit =
    newMultiArray(TypeDescriptor.of<T>(), dimensions)

/**
 * Loads an element from an array whose element type is reified [T].
 */
public inline fun <reified T> CodeEmitter.arrayLoad(): Unit = arrayLoad(TypeDescriptor.of<T>())

/**
 * Stores an element into an array whose element type is reified [T].
 */
public inline fun <reified T> CodeEmitter.arrayStore(): Unit = arrayStore(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.add(): Unit = add(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.sub(): Unit = sub(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.mul(): Unit = mul(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.div(): Unit = div(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.rem(): Unit = rem(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.neg(): Unit = neg(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.shl(): Unit = shl(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.shr(): Unit = shr(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.ushr(): Unit = ushr(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.bitAnd(): Unit = bitAnd(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.bitOr(): Unit = bitOr(TypeDescriptor.of<T>())

public inline fun <reified T> CodeEmitter.bitXor(): Unit = bitXor(TypeDescriptor.of<T>())

/**
 * Compares two numeric operands of reified type [T] and jumps to [target] when the relational
 * [comparison] holds. See [CodeEmitter.jumpIfCompare].
 */
public inline fun <reified T> CodeEmitter.jumpIfCompare(
    comparison: Comparison,
    target: Label,
    nanGreater: Boolean = comparison.defaultNanGreater,
): Unit = jumpIfCompare(comparison, TypeDescriptor.of<T>(), target, nanGreater)

/**
 * Emits a primitive widening/narrowing conversion from [From] to [To].
 */
public inline fun <reified From, reified To> CodeEmitter.convertPrimitive(): Unit =
    convertPrimitive(TypeDescriptor.of<From>(), TypeDescriptor.of<To>())

/**
 * Boxes primitive reified type [T] via `Wrapper.valueOf(...)`.
 */
public inline fun <reified T> CodeEmitter.box(): Unit = box(TypeDescriptor.of<T>())

/**
 * Unboxes a boxed wrapper into primitive reified type [T] via exact wrapper `CHECKCAST`.
 */
public inline fun <reified T> CodeEmitter.unbox(): Unit = unbox(TypeDescriptor.of<T>())

/**
 * Unboxes a `java.lang.Number` into numeric primitive reified type [T].
 */
public inline fun <reified T> CodeEmitter.unboxNumber(): Unit = unboxNumber(TypeDescriptor.of<T>())

/**
 * Emits `CHECKCAST` to reified reference type [T].
 */
public inline fun <reified T : Any> CodeEmitter.checkCast(): Unit = checkCast(InternalName.of<T>())

/**
 * Emits `INSTANCEOF` against reified reference type [T].
 */
public inline fun <reified T : Any> CodeEmitter.instanceOf(): Unit = instanceOf(InternalName.of<T>())

public inline fun <reified Owner : Any, reified Type> CodeEmitter.getField(name: String): Unit =
    getField(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

public inline fun <reified Owner : Any, reified Type> CodeEmitter.putField(name: String): Unit =
    putField(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

public inline fun <reified Owner : Any, reified Type> CodeEmitter.getStatic(name: String): Unit =
    getStatic(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

public inline fun <reified Owner : Any, reified Type> CodeEmitter.putStatic(name: String): Unit =
    putStatic(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

public inline fun <reified Owner : Any> CodeEmitter.invokeVirtual(
    name: String,
    descriptor: MethodDescriptor,
    isInterface: Boolean = Owner::class.java.isInterface,
): Unit = invokeVirtual(InternalName.of<Owner>(), name, descriptor, isInterface)

public inline fun <reified Owner : Any> CodeEmitter.invokeSpecial(
    name: String,
    descriptor: MethodDescriptor,
    isInterface: Boolean = Owner::class.java.isInterface,
): Unit = invokeSpecial(InternalName.of<Owner>(), name, descriptor, isInterface)

public inline fun <reified Owner : Any> CodeEmitter.invokeStatic(
    name: String,
    descriptor: MethodDescriptor,
    isInterface: Boolean = Owner::class.java.isInterface,
): Unit = invokeStatic(InternalName.of<Owner>(), name, descriptor, isInterface)

public inline fun <reified Owner : Any> CodeEmitter.invokeInterface(
    name: String,
    descriptor: MethodDescriptor,
): Unit = invokeInterface(InternalName.of<Owner>(), name, descriptor)

/**
 * Emits an instruction-level type annotation of reified annotation [A] on the most recently emitted
 * instruction.
 */
public inline fun <reified A : Annotation> CodeEmitter.insnAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = insnAnnotation(target, path, InternalName.of<A>(), visible, block)

/**
 * Emits a type annotation of reified annotation [A] on a catch block's exception parameter.
 */
public inline fun <reified A : Annotation> CodeEmitter.tryCatchAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = tryCatchAnnotation(target, path, InternalName.of<A>(), visible, block)

/**
 * Emits a type annotation of reified annotation [A] on local variables occupying [index] slots over
 * the parallel [start]/[end] label ranges.
 */
public inline fun <reified A : Annotation> CodeEmitter.localVariableAnnotation(
    target: AnnotationTarget,
    path: TypePath? = null,
    start: Array<out Label>,
    end: Array<out Label>,
    index: IntArray,
    visible: Boolean = true,
    noinline block: AnnotationBuilder.() -> Unit = {},
): Unit = localVariableAnnotation(target, path, start, end, index, InternalName.of<A>(), visible, block)
