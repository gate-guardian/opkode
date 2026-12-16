@file:JvmName("TreeNodes")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.Handles
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.InvokeDynamicInsnNode
import org.objectweb.asm.tree.LabelNode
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

/**
 * The [LabelNode] wrapping this [Label], created and cached in [Label.info] on first access —
 * the bridge from visitor-land `label(key)`/`markLabel` labels to tree-land anchors for
 * `insertBefore`, `JumpInsnNode`, `FrameNode`, or `LineNumberNode` construction. Labels that
 * already flowed through a `MethodNode`/`InsnList` resolve to their existing node.
 */
public val Label.labelNode: LabelNode
    get() = info as? LabelNode ?: LabelNode(this).also { info = it }

/**
 * A [FieldRef] targeting this field as a member of [owner].
 */
public fun FieldNode.fieldRef(owner: ClassNode): FieldRef = fieldRef(owner.internalName)

/**
 * A [FieldRef] targeting this field as a member of [owner].
 */
public fun FieldNode.fieldRef(owner: InternalName): FieldRef = FieldRef(owner, name, typeDescriptor)

/**
 * A [MethodRef] targeting this method as a member of [owner].
 */
public fun MethodNode.methodRef(owner: ClassNode): MethodRef =
    methodRef(owner.internalName, owner.classAccess.isInterface)

/**
 * A [MethodRef] targeting this method as a member of [owner].
 */
public fun MethodNode.methodRef(
    owner: InternalName,
    isInterface: Boolean = false,
): MethodRef = MethodRef(owner, name, methodDescriptor, isInterface)

/**
 * Lifts this field instruction into its matching `H_*` [Handle] (`getField`/`getStatic`/
 * `putField`/`putStatic`), e.g. to feed `invokeDynamic` bootstrap arguments.
 */
public fun FieldInsnNode.toHandle(): Handle =
    when (opcode) {
        Opcodes.GETFIELD -> Handles.getField(fieldRef)
        Opcodes.GETSTATIC -> Handles.getStatic(fieldRef)
        Opcodes.PUTFIELD -> Handles.putField(fieldRef)
        Opcodes.PUTSTATIC -> Handles.putStatic(fieldRef)
        else -> throw IllegalArgumentException("Cannot lift field opcode $opcode into a method handle")
    }

/**
 * Lifts this invocation into its matching `H_INVOKE*` [Handle] — `<init>` calls become
 * `H_NEWINVOKESPECIAL` — e.g. to feed `invokeDynamic` bootstrap arguments.
 */
public fun MethodInsnNode.toHandle(): Handle =
    when (opcode) {
        Opcodes.INVOKEVIRTUAL -> {
            Handles.invokeVirtual(methodRef)
        }

        Opcodes.INVOKESTATIC -> {
            Handles.invokeStatic(methodRef)
        }

        Opcodes.INVOKEINTERFACE -> {
            Handles.invokeInterface(methodRef)
        }

        Opcodes.INVOKESPECIAL -> {
            if (name == "<init>") {
                Handles.newInvokeSpecial(methodRef)
            } else {
                Handles.invokeSpecial(methodRef)
            }
        }

        else -> {
            throw IllegalArgumentException("Cannot lift method opcode $opcode into a method handle")
        }
    }
