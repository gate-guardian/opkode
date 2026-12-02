@file:JvmName("TreeNodes")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree.node

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.FieldRef
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.MethodRef
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.hierarchy.ClassHeader
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.InvokeDynamicInsnNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.RecordComponentNode
import org.objectweb.asm.tree.TypeInsnNode

public val ClassNode.internalName: InternalName
    get() = InternalName(name)

public val ClassNode.superInternalName: InternalName?
    get() = superName?.let(::InternalName)

public val ClassNode.interfaceNames: List<InternalName>
    get() = interfaces.orEmpty().map(::InternalName)

public var ClassNode.classAccess: ClassAccess
    get() = ClassAccess(access)
    set(value) {
        access = value.raw
    }

public var ClassNode.classVersion: ClassVersion
    get() = ClassVersion(version)
    set(value) {
        version = value.raw
    }

/**
 * Converts this [ClassNode] into a lightweight [ClassHeader] for non-reflective hierarchy queries.
 */
public fun ClassNode.toClassHeader(): ClassHeader =
    ClassHeader(
        name = internalName,
        access = classAccess,
        superName = superInternalName,
        interfaces = interfaceNames,
    )

/**
 * Finds the first method matching [name] and optional [descriptor].
 */
public fun ClassNode.findMethod(
    name: String,
    descriptor: MethodDescriptor? = null,
): MethodNode? =
    methods.orEmpty().firstOrNull { method ->
        method.name == name && (descriptor == null || method.desc == descriptor.value)
    }

/**
 * Returns all methods in this [ClassNode] named [name].
 */
public fun ClassNode.findMethods(name: String): List<MethodNode> = methods.orEmpty().filter { it.name == name }

/**
 * Returns all constructors (`<init>`) declared in this [ClassNode].
 */
public fun ClassNode.findConstructors(): List<MethodNode> = findMethods("<init>")

/**
 * Returns the static initializer (`<clinit>`) of this [ClassNode], or `null` if none exists.
 */
public fun ClassNode.findClinit(): MethodNode? = findMethod("<clinit>", MethodDescriptor.VoidNoArgs)

/**
 * Finds the first field named [name].
 */
public fun ClassNode.findField(name: String): FieldNode? = fields.orEmpty().firstOrNull { field -> field.name == name }

/**
 * Finds the first field matching [name] and optional [type].
 */
public fun ClassNode.findField(
    name: String,
    type: TypeDescriptor? = null,
): FieldNode? =
    fields.orEmpty().firstOrNull { field ->
        field.name == name && (type == null || field.desc == type.value)
    }

/**
 * Finds the first field named [name] with reified type [T].
 */
@JvmName("findFieldTyped")
public inline fun <reified T> ClassNode.findField(name: String): FieldNode? = findField(name, TypeDescriptor.of<T>())

public var FieldNode.fieldAccess: FieldAccess
    get() = FieldAccess(access)
    set(value) {
        access = value.raw
    }

public val FieldNode.typeDescriptor: TypeDescriptor
    get() = TypeDescriptor(desc)

/**
 * Whether this [FieldNode] declares a JVM compile-time `ConstantValue` (`static final`, non-null
 * constant [FieldNode.value], and primitive or `String` type).
 */
public val FieldNode.isCompileTimeConstant: Boolean
    get() {
        val access = fieldAccess
        val type = typeDescriptor
        return access.isStatic && access.isFinal && value != null && (type.isPrimitive || type == TypeDescriptor.String)
    }

public var MethodNode.methodAccess: MethodAccess
    get() = MethodAccess(access)
    set(value) {
        access = value.raw
    }

public val MethodNode.methodDescriptor: MethodDescriptor
    get() = MethodDescriptor(desc)

public val MethodNode.isConstructor: Boolean
    get() = name == "<init>"

public val MethodNode.isClinit: Boolean
    get() = name == "<clinit>"

public val RecordComponentNode.typeDescriptor: TypeDescriptor
    get() = TypeDescriptor(descriptor)

public val FieldInsnNode.ownerName: InternalName
    get() = InternalName(owner)

public val FieldInsnNode.typeDescriptor: TypeDescriptor
    get() = TypeDescriptor(desc)

public val FieldInsnNode.fieldRef: FieldRef
    get() = FieldRef(ownerName, name, typeDescriptor)

public val MethodInsnNode.ownerName: InternalName
    get() = InternalName(owner)

public val MethodInsnNode.methodDescriptor: MethodDescriptor
    get() = MethodDescriptor(desc)

public val MethodInsnNode.methodRef: MethodRef
    get() = MethodRef(ownerName, name, methodDescriptor, itf)

public val TypeInsnNode.internalName: InternalName
    get() = InternalName(desc)

public val InvokeDynamicInsnNode.methodDescriptor: MethodDescriptor
    get() = MethodDescriptor(desc)
