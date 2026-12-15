@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.model

import org.objectweb.asm.Handle
import org.objectweb.asm.Opcodes

/**
 * Semantic factory helpers for ASM method handles (`CONSTANT_MethodHandle_info`).
 */
public object Handles {
    public fun invokeStatic(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ): Handle {
        requireMethodHandle(owner, name)
        return Handle(Opcodes.H_INVOKESTATIC, owner.value, name, descriptor.value, isInterface)
    }

    public fun invokeStatic(method: MethodRef): Handle =
        invokeStatic(method.owner, method.name, method.descriptor, method.isInterface)

    public inline fun <reified Owner : Any> invokeStatic(
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = Owner::class.java.isInterface,
    ): Handle = invokeStatic(InternalName.of<Owner>(), name, descriptor, isInterface)

    public fun invokeVirtual(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
    ): Handle {
        requireMethodHandle(owner, name, allowArrayOwner = true)
        return Handle(Opcodes.H_INVOKEVIRTUAL, owner.value, name, descriptor.value, false)
    }

    public fun invokeVirtual(method: MethodRef): Handle {
        require(!method.isInterface) { "invokeVirtual handle cannot target an interface method ($method)." }
        return invokeVirtual(method.owner, method.name, method.descriptor)
    }

    public inline fun <reified Owner : Any> invokeVirtual(
        name: String,
        descriptor: MethodDescriptor,
    ): Handle = invokeVirtual(InternalName.of<Owner>(), name, descriptor)

    public fun invokeInterface(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
    ): Handle {
        requireMethodHandle(owner, name)
        return Handle(Opcodes.H_INVOKEINTERFACE, owner.value, name, descriptor.value, true)
    }

    public fun invokeInterface(method: MethodRef): Handle {
        require(method.isInterface) { "invokeInterface handle must target an interface method ($method)." }
        return invokeInterface(method.owner, method.name, method.descriptor)
    }

    public inline fun <reified Owner : Any> invokeInterface(
        name: String,
        descriptor: MethodDescriptor,
    ): Handle = invokeInterface(InternalName.of<Owner>(), name, descriptor)

    public fun invokeSpecial(
        owner: InternalName,
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = false,
    ): Handle {
        requireMethodHandle(owner, name)
        return Handle(Opcodes.H_INVOKESPECIAL, owner.value, name, descriptor.value, isInterface)
    }

    public fun invokeSpecial(method: MethodRef): Handle =
        invokeSpecial(method.owner, method.name, method.descriptor, method.isInterface)

    public inline fun <reified Owner : Any> invokeSpecial(
        name: String,
        descriptor: MethodDescriptor,
        isInterface: Boolean = Owner::class.java.isInterface,
    ): Handle = invokeSpecial(InternalName.of<Owner>(), name, descriptor, isInterface)

    public fun newInvokeSpecial(
        owner: InternalName,
        constructorDescriptor: MethodDescriptor,
    ): Handle {
        require(!owner.isArray) { "Constructor handle owner cannot be an array type ('${owner.value}')." }
        require(constructorDescriptor.returnType.isVoid) {
            "Constructor handle descriptor must return 'V', got '${constructorDescriptor.value}'."
        }
        return Handle(Opcodes.H_NEWINVOKESPECIAL, owner.value, "<init>", constructorDescriptor.value, false)
    }

    public fun newInvokeSpecial(constructor: MethodRef): Handle =
        newInvokeSpecial(constructor.owner, constructor.descriptor)

    public inline fun <reified Owner : Any> newInvokeSpecial(
        constructorDescriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
    ): Handle = newInvokeSpecial(InternalName.of<Owner>(), constructorDescriptor)

    public fun getField(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ): Handle {
        requireFieldHandle(owner, name, type)
        return Handle(Opcodes.H_GETFIELD, owner.value, name, type.value, false)
    }

    public fun getField(field: FieldRef): Handle = getField(field.owner, field.name, field.type)

    public inline fun <reified Owner : Any, reified Type> getField(name: String): Handle =
        getField(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

    public fun putField(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ): Handle {
        requireFieldHandle(owner, name, type)
        return Handle(Opcodes.H_PUTFIELD, owner.value, name, type.value, false)
    }

    public fun putField(field: FieldRef): Handle = putField(field.owner, field.name, field.type)

    public inline fun <reified Owner : Any, reified Type> putField(name: String): Handle =
        putField(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

    public fun getStatic(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ): Handle {
        requireFieldHandle(owner, name, type)
        return Handle(Opcodes.H_GETSTATIC, owner.value, name, type.value, false)
    }

    public fun getStatic(field: FieldRef): Handle = getStatic(field.owner, field.name, field.type)

    public inline fun <reified Owner : Any, reified Type> getStatic(name: String): Handle =
        getStatic(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())

    public fun putStatic(
        owner: InternalName,
        name: String,
        type: TypeDescriptor,
    ): Handle {
        requireFieldHandle(owner, name, type)
        return Handle(Opcodes.H_PUTSTATIC, owner.value, name, type.value, false)
    }

    public fun putStatic(field: FieldRef): Handle = putStatic(field.owner, field.name, field.type)

    public inline fun <reified Owner : Any, reified Type> putStatic(name: String): Handle =
        putStatic(InternalName.of<Owner>(), name, TypeDescriptor.of<Type>())
}

private fun requireMethodHandle(
    owner: InternalName,
    name: String,
    allowArrayOwner: Boolean = false,
) {
    if (!allowArrayOwner) {
        owner.requireClassName("Method handle owner for '$name'")
    }
    require(name != "<init>" && name != "<clinit>") {
        "Method handle cannot reference '$name'; use newInvokeSpecial for constructors."
    }
}

private fun requireFieldHandle(
    owner: InternalName,
    name: String,
    type: TypeDescriptor,
) {
    require(!owner.isArray) { "Field handle owner for '$name' cannot be an array type ('${owner.value}')." }
    require(!type.isVoid) { "Field handle '$name' cannot have void ('V') type." }
}
