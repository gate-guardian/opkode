@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.core.emit

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import org.objectweb.asm.ConstantDynamic
import org.objectweb.asm.Handle
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

private const val ICONST_THREE: Int = 3
private const val ICONST_FOUR: Int = 4
private const val ICONST_FIVE: Int = 5
private const val BYTE_MIN: Int = -128
private const val BYTE_MAX: Int = 127
private const val SHORT_MIN: Int = -32768
private const val SHORT_MAX: Int = 32767
private const val FLOAT_TWO: Float = 2.0f

internal fun emitPushInt(
    mv: MethodVisitor,
    value: Int,
) {
    when (value) {
        in -1..ICONST_FIVE -> mv.visitInsn(constOpcodeForInt(value))
        in BYTE_MIN..BYTE_MAX -> mv.visitIntInsn(Opcodes.BIPUSH, value)
        in SHORT_MIN..SHORT_MAX -> mv.visitIntInsn(Opcodes.SIPUSH, value)
        else -> mv.visitLdcInsn(value)
    }
}

private fun constOpcodeForInt(value: Int): Int =
    when (value) {
        -1 -> Opcodes.ICONST_M1
        0 -> Opcodes.ICONST_0
        1 -> Opcodes.ICONST_1
        2 -> Opcodes.ICONST_2
        ICONST_THREE -> Opcodes.ICONST_3
        ICONST_FOUR -> Opcodes.ICONST_4
        else -> Opcodes.ICONST_5
    }

internal fun emitPushFloat(
    mv: MethodVisitor,
    value: Float,
) {
    when {
        // Check raw bits so -0.0f preserves its sign bit via LDC rather than collapsing to +0.0f.
        java.lang.Float.floatToRawIntBits(value) == 0 -> mv.visitInsn(Opcodes.FCONST_0)

        value == 1.0f -> mv.visitInsn(Opcodes.FCONST_1)

        value == FLOAT_TWO -> mv.visitInsn(Opcodes.FCONST_2)

        else -> mv.visitLdcInsn(value)
    }
}

internal fun emitPushDouble(
    mv: MethodVisitor,
    value: Double,
) {
    when {
        // Check raw bits so -0.0 preserves its sign bit via LDC rather than collapsing to +0.0.
        java.lang.Double.doubleToRawLongBits(value) == 0L -> mv.visitInsn(Opcodes.DCONST_0)

        value == 1.0 -> mv.visitInsn(Opcodes.DCONST_1)

        else -> mv.visitLdcInsn(value)
    }
}

internal fun boxedClassInternalName(primitiveOrVoid: Char): String =
    when (primitiveOrVoid) {
        'V' -> "java/lang/Void"
        'Z' -> "java/lang/Boolean"
        'C' -> "java/lang/Character"
        'B' -> "java/lang/Byte"
        'S' -> "java/lang/Short"
        'I' -> "java/lang/Integer"
        'F' -> "java/lang/Float"
        'J' -> "java/lang/Long"
        'D' -> "java/lang/Double"
        else -> throw IllegalArgumentException("Not a primitive or void descriptor char: '$primitiveOrVoid'")
    }

internal fun loadOpcodeFor(type: TypeDescriptor): Int =
    when (type.value[0]) {
        'Z', 'C', 'B', 'S', 'I' -> Opcodes.ILOAD
        'J' -> Opcodes.LLOAD
        'F' -> Opcodes.FLOAD
        'D' -> Opcodes.DLOAD
        'L', '[' -> Opcodes.ALOAD
        else -> throw IllegalArgumentException("Cannot load value of type '${type.value}'")
    }

internal fun storeOpcodeFor(type: TypeDescriptor): Int =
    when (type.value[0]) {
        'Z', 'C', 'B', 'S', 'I' -> Opcodes.ISTORE
        'J' -> Opcodes.LSTORE
        'F' -> Opcodes.FSTORE
        'D' -> Opcodes.DSTORE
        'L', '[' -> Opcodes.ASTORE
        else -> throw IllegalArgumentException("Cannot store value of type '${type.value}'")
    }

internal fun returnOpcodeFor(type: TypeDescriptor): Int =
    when (type.value[0]) {
        'V' -> Opcodes.RETURN
        'Z', 'C', 'B', 'S', 'I' -> Opcodes.IRETURN
        'J' -> Opcodes.LRETURN
        'F' -> Opcodes.FRETURN
        'D' -> Opcodes.DRETURN
        else -> Opcodes.ARETURN
    }

internal fun emitNewArray(
    mv: MethodVisitor,
    elementType: TypeDescriptor,
) {
    val first = elementType.value[0]
    when (first) {
        'Z' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_BOOLEAN)
        'C' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_CHAR)
        'B' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_BYTE)
        'S' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_SHORT)
        'I' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_INT)
        'F' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_FLOAT)
        'J' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_LONG)
        'D' -> mv.visitIntInsn(Opcodes.NEWARRAY, Opcodes.T_DOUBLE)
        'L', '[' -> mv.visitTypeInsn(Opcodes.ANEWARRAY, elementType.toInternalName().value)
        else -> throw IllegalArgumentException("Cannot create array of element type '${elementType.value}'")
    }
}

internal fun arrayLoadOpcodeFor(elementType: TypeDescriptor): Int =
    when (elementType.value[0]) {
        'Z', 'B' -> Opcodes.BALOAD
        'C' -> Opcodes.CALOAD
        'S' -> Opcodes.SALOAD
        'I' -> Opcodes.IALOAD
        'J' -> Opcodes.LALOAD
        'F' -> Opcodes.FALOAD
        'D' -> Opcodes.DALOAD
        'L', '[' -> Opcodes.AALOAD
        else -> throw IllegalArgumentException("Cannot load from array of element type '${elementType.value}'")
    }

internal fun arrayStoreOpcodeFor(elementType: TypeDescriptor): Int =
    when (elementType.value[0]) {
        'Z', 'B' -> Opcodes.BASTORE
        'C' -> Opcodes.CASTORE
        'S' -> Opcodes.SASTORE
        'I' -> Opcodes.IASTORE
        'J' -> Opcodes.LASTORE
        'F' -> Opcodes.FASTORE
        'D' -> Opcodes.DASTORE
        'L', '[' -> Opcodes.AASTORE
        else -> throw IllegalArgumentException("Cannot store into array of element type '${elementType.value}'")
    }

internal fun numericOpcode(
    type: TypeDescriptor,
    intOp: Int,
    longOp: Int,
    floatOp: Int,
    doubleOp: Int,
): Int =
    when (type.value[0]) {
        'I', 'B', 'C', 'S' -> intOp
        'J' -> longOp
        'F' -> floatOp
        'D' -> doubleOp
        else -> throw IllegalArgumentException("Unsupported numeric type '${type.value}'")
    }

internal fun integralOpcode(
    type: TypeDescriptor,
    intOp: Int,
    longOp: Int,
): Int =
    when (type.value[0]) {
        'I', 'B', 'C', 'S' -> intOp
        'J' -> longOp
        else -> throw IllegalArgumentException("Unsupported integral type '${type.value}'")
    }

internal fun emitConvertPrimitive(
    mv: MethodVisitor,
    from: TypeDescriptor,
    to: TypeDescriptor,
) {
    require(from.isPrimitive && from != TypeDescriptor.Boolean) {
        "Source type for numeric conversion must be numeric primitive, got '${from.value}'"
    }
    require(to.isPrimitive && to != TypeDescriptor.Boolean) {
        "Target type for numeric conversion must be numeric primitive, got '${to.value}'"
    }
    if (from == to) {
        return
    }
    val fromCat = stackCategory(from.value[0])
    val toCat = stackCategory(to.value[0])
    if (fromCat != toCat) {
        mv.visitInsn(categoryCastOpcode(fromCat, toCat))
    }
    when (to.value[0]) {
        'B' -> mv.visitInsn(Opcodes.I2B)
        'C' -> mv.visitInsn(Opcodes.I2C)
        'S' -> if (from != TypeDescriptor.Byte) mv.visitInsn(Opcodes.I2S)
    }
}

private fun stackCategory(ch: Char): Char =
    when (ch) {
        'B', 'C', 'S', 'I' -> 'I'
        else -> ch
    }

private fun categoryCastOpcode(
    fromCat: Char,
    toCat: Char,
): Int =
    when (fromCat) {
        'I' -> intCastOpcode(toCat)
        'J' -> longCastOpcode(toCat)
        'F' -> floatCastOpcode(toCat)
        else -> doubleCastOpcode(toCat)
    }

private fun intCastOpcode(toCat: Char): Int =
    when (toCat) {
        'J' -> Opcodes.I2L
        'F' -> Opcodes.I2F
        else -> Opcodes.I2D
    }

private fun longCastOpcode(toCat: Char): Int =
    when (toCat) {
        'I' -> Opcodes.L2I
        'F' -> Opcodes.L2F
        else -> Opcodes.L2D
    }

private fun floatCastOpcode(toCat: Char): Int =
    when (toCat) {
        'I' -> Opcodes.F2I
        'J' -> Opcodes.F2L
        else -> Opcodes.F2D
    }

private fun doubleCastOpcode(toCat: Char): Int =
    when (toCat) {
        'I' -> Opcodes.D2I
        'J' -> Opcodes.D2L
        else -> Opcodes.D2F
    }

internal fun emitBox(
    mv: MethodVisitor,
    type: TypeDescriptor,
) {
    require(!type.isVoid) { "Cannot box void ('V')." }
    if (!type.isPrimitive) {
        return
    }
    val owner = boxedClassInternalName(type.value[0])
    mv.visitMethodInsn(Opcodes.INVOKESTATIC, owner, "valueOf", "(${type.value})L$owner;", false)
}

internal fun emitUnbox(
    mv: MethodVisitor,
    targetPrimitive: TypeDescriptor,
) {
    require(targetPrimitive.isPrimitive) {
        "Target type for unboxing must be primitive, got '${targetPrimitive.value}'"
    }
    when (targetPrimitive.value[0]) {
        'Z' -> {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Boolean")
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Boolean", "booleanValue", "()Z", false)
        }

        'C' -> {
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Character")
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Character", "charValue", "()C", false)
        }

        else -> {
            val methodName = numberValueMethodName(targetPrimitive.value[0])
            mv.visitTypeInsn(Opcodes.CHECKCAST, "java/lang/Number")
            mv.visitMethodInsn(
                Opcodes.INVOKEVIRTUAL,
                "java/lang/Number",
                methodName,
                "()${targetPrimitive.value}",
                false,
            )
        }
    }
}

private fun numberValueMethodName(primChar: Char): String =
    when (primChar) {
        'B' -> "byteValue"
        'S' -> "shortValue"
        'I' -> "intValue"
        'J' -> "longValue"
        'F' -> "floatValue"
        else -> "doubleValue"
    }

internal fun emitPushLong(
    mv: MethodVisitor,
    value: Long,
) {
    when (value) {
        0L -> mv.visitInsn(Opcodes.LCONST_0)
        1L -> mv.visitInsn(Opcodes.LCONST_1)
        else -> mv.visitLdcInsn(value)
    }
}

internal fun emitPushType(
    mv: MethodVisitor,
    type: TypeDescriptor,
) {
    if (type.isReference) {
        mv.visitLdcInsn(type.toAsmType())
    } else {
        mv.visitFieldInsn(Opcodes.GETSTATIC, boxedClassInternalName(type.value[0]), "TYPE", TypeDescriptor.Class.value)
    }
}

internal fun emitPushConstant(
    mv: MethodVisitor,
    value: Any?,
) {
    if (!tryEmitScalarConstant(mv, value)) {
        emitReferenceConstant(mv, value)
    }
}

private fun tryEmitScalarConstant(
    mv: MethodVisitor,
    value: Any?,
): Boolean {
    var handled = true
    when (value) {
        null -> mv.visitInsn(Opcodes.ACONST_NULL)
        is Boolean -> mv.visitInsn(if (value) Opcodes.ICONST_1 else Opcodes.ICONST_0)
        is Byte -> emitPushInt(mv, value.toInt())
        is Char -> emitPushInt(mv, value.code)
        is Short -> emitPushInt(mv, value.toInt())
        is Int -> emitPushInt(mv, value)
        is Long -> emitPushLong(mv, value)
        is Float -> emitPushFloat(mv, value)
        is Double -> emitPushDouble(mv, value)
        else -> handled = false
    }
    return handled
}

private fun emitReferenceConstant(
    mv: MethodVisitor,
    value: Any?,
) {
    when (value) {
        is String -> mv.visitLdcInsn(value)
        is TypeDescriptor -> emitPushType(mv, value)
        is InternalName -> mv.visitLdcInsn(value.toAsmType())
        is MethodDescriptor -> mv.visitLdcInsn(value.toAsmType())
        is Type -> if (value.sort == Type.METHOD) mv.visitLdcInsn(value) else emitPushType(mv, TypeDescriptor.of(value))
        is Handle, is ConstantDynamic -> mv.visitLdcInsn(value)
        else -> throw IllegalArgumentException("Unsupported constant pool value: ${value?.let { it::class.java.name }}")
    }
}

internal fun emitPushDefault(
    mv: MethodVisitor,
    type: TypeDescriptor,
) {
    when (type.value[0]) {
        'V' -> Unit
        'Z', 'C', 'B', 'S', 'I' -> mv.visitInsn(Opcodes.ICONST_0)
        'J' -> mv.visitInsn(Opcodes.LCONST_0)
        'F' -> mv.visitInsn(Opcodes.FCONST_0)
        'D' -> mv.visitInsn(Opcodes.DCONST_0)
        else -> mv.visitInsn(Opcodes.ACONST_NULL)
    }
}
