@file:JvmName("TypeRemapping")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.model

import org.objectweb.asm.ConstantDynamic
import org.objectweb.asm.Handle
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

/**
 * Remaps class internal names inside this [InternalName] (handling both class names and object
 * array element types, while leaving primitive arrays unchanged).
 */
public fun InternalName.remap(remapClass: (InternalName) -> InternalName): InternalName {
    val result: InternalName
    if (!isArray) {
        result = remapClass(this)
    } else {
        var dims = 0
        while (dims < value.length && value[dims] == '[') {
            dims++
        }
        result =
            if (value[dims] != 'L') {
                this
            } else {
                val element = InternalName(value.substring(dims + 1, value.length - 1))
                val remapped = remapClass(element)
                if (remapped == element) this else remapped.arrayOf(dims)
            }
    }
    return result
}

/**
 * Remaps class internal names inside this [TypeDescriptor] (handling object and array types while
 * leaving primitives and `void` unchanged).
 */
public fun TypeDescriptor.remap(remapClass: (InternalName) -> InternalName): TypeDescriptor =
    when {
        !isReference -> {
            this
        }

        isObject -> {
            val name = toInternalName()
            val remapped = remapClass(name)
            if (remapped == name) this else remapped.toTypeDescriptor()
        }

        else -> {
            val dims = arrayDimensions
            if (value[dims] != 'L') {
                this
            } else {
                val element = InternalName(value.substring(dims + 1, value.length - 1))
                val remapped = remapClass(element)
                if (remapped == element) this else remapped.toTypeDescriptor().arrayOf(dims)
            }
        }
    }

/**
 * Remaps all parameter and return types inside this [MethodDescriptor] using [remapClass].
 */
public fun MethodDescriptor.remap(remapClass: (InternalName) -> InternalName): MethodDescriptor {
    val currentParams = parameterTypes
    var changed = false
    val remappedParams =
        ArrayList<TypeDescriptor>(currentParams.size).apply {
            for (param in currentParams) {
                val remapped = param.remap(remapClass)
                if (remapped != param) {
                    changed = true
                }
                add(remapped)
            }
        }
    val currentReturn = returnType
    val remappedReturn = currentReturn.remap(remapClass)
    if (remappedReturn != currentReturn) {
        changed = true
    }
    return if (!changed) this else MethodDescriptor.of(remappedReturn, remappedParams)
}

/**
 * Remaps the [FieldRef.owner] and [FieldRef.type] of this [FieldRef] using [remapClass].
 */
public fun FieldRef.remap(remapClass: (InternalName) -> InternalName): FieldRef {
    val remappedOwner = owner.remap(remapClass)
    val remappedType = type.remap(remapClass)
    return if (remappedOwner == owner && remappedType == type) {
        this
    } else {
        FieldRef(remappedOwner, name, remappedType)
    }
}

/**
 * Remaps the [MethodRef.owner] and [MethodRef.descriptor] of this [MethodRef] using [remapClass].
 */
public fun MethodRef.remap(remapClass: (InternalName) -> InternalName): MethodRef {
    val remappedOwner = owner.remap(remapClass)
    val remappedDesc = descriptor.remap(remapClass)
    return if (remappedOwner == owner && remappedDesc == descriptor) {
        this
    } else {
        MethodRef(remappedOwner, name, remappedDesc, isInterface)
    }
}

/**
 * Remaps object, array, and method ASM [Type] constants using [remapClass].
 */
public fun Type.remap(remapClass: (InternalName) -> InternalName): Type =
    when (sort) {
        Type.OBJECT -> {
            val current = InternalName(internalName)
            val remapped = remapClass(current)
            if (remapped == current) this else remapped.toAsmType()
        }

        Type.ARRAY -> {
            val current = TypeDescriptor(descriptor)
            val remapped = current.remap(remapClass)
            if (remapped == current) this else remapped.toAsmType()
        }

        Type.METHOD -> {
            val current = MethodDescriptor(descriptor)
            val remapped = current.remap(remapClass)
            if (remapped == current) this else remapped.toAsmType()
        }

        else -> {
            this
        }
    }

/**
 * Remaps the owner and field/method descriptor of this ASM [Handle] using [remapClass].
 */
public fun Handle.remap(remapClass: (InternalName) -> InternalName): Handle {
    val currentOwner = InternalName(owner)
    val remappedOwner = currentOwner.remap(remapClass)
    val isFieldTag =
        tag == Opcodes.H_GETFIELD ||
            tag == Opcodes.H_GETSTATIC ||
            tag == Opcodes.H_PUTFIELD ||
            tag == Opcodes.H_PUTSTATIC
    val remappedDesc =
        if (isFieldTag) {
            TypeDescriptor(desc).remap(remapClass).value
        } else {
            MethodDescriptor(desc).remap(remapClass).value
        }
    return if (remappedOwner == currentOwner && remappedDesc == desc) {
        this
    } else {
        Handle(tag, remappedOwner.value, name, remappedDesc, isInterface)
    }
}

/**
 * Recursively remaps the descriptor, bootstrap method [Handle], and bootstrap arguments of this
 * ASM [ConstantDynamic] using [remapClass].
 */
public fun ConstantDynamic.remap(remapClass: (InternalName) -> InternalName): ConstantDynamic {
    val currentType = TypeDescriptor(descriptor)
    val remappedType = currentType.remap(remapClass)
    val remappedBsm = bootstrapMethod.remap(remapClass)
    val count = bootstrapMethodArgumentCount
    var argsChanged = false
    val remappedArgs =
        Array<Any>(count) { index ->
            val original = getBootstrapMethodArgument(index)
            val remapped = remapConstant(original, remapClass)
            if (remapped !== original) {
                argsChanged = true
            }
            remapped
        }
    return if (remappedType == currentType && remappedBsm === bootstrapMethod && !argsChanged) {
        this
    } else {
        ConstantDynamic(name, remappedType.value, remappedBsm, *remappedArgs)
    }
}

/**
 * Recursively remaps class references inside constant pool / bootstrap values (`Type`, `Handle`,
 * `ConstantDynamic`, `InternalName`, `TypeDescriptor`, `MethodDescriptor`), returning scalar and
 * string constants unchanged.
 */
public fun remapConstant(
    value: Any,
    remapClass: (InternalName) -> InternalName,
): Any =
    when (value) {
        is Type -> value.remap(remapClass)
        is Handle -> value.remap(remapClass)
        is ConstantDynamic -> value.remap(remapClass)
        is InternalName -> value.remap(remapClass)
        is TypeDescriptor -> value.remap(remapClass)
        is MethodDescriptor -> value.remap(remapClass)
        else -> value
    }
