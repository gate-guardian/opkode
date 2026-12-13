@file:JvmName("ClassNodeIo")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.ClassBuilder
import dev.gateguardian.opkode.ClassWriteOptions
import dev.gateguardian.opkode.EnumBuilder
import dev.gateguardian.opkode.FieldBuilder
import dev.gateguardian.opkode.MethodBuilder
import dev.gateguardian.opkode.ModuleBuilder
import dev.gateguardian.opkode.RecordBuilder
import dev.gateguardian.opkode.buildAnnotation
import dev.gateguardian.opkode.buildClass
import dev.gateguardian.opkode.buildEnum
import dev.gateguardian.opkode.buildField
import dev.gateguardian.opkode.buildInterface
import dev.gateguardian.opkode.buildMethod
import dev.gateguardian.opkode.buildModule
import dev.gateguardian.opkode.buildRecord
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ModuleAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.MethodNode
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Parses these classfile bytes into an ASM [ClassNode].
 */
public fun ByteArray.toClassNode(parsingOptions: Int = 0): ClassNode = ClassReader(this).toClassNode(parsingOptions)

/**
 * Accepts this [ClassReader] into a new ASM [ClassNode].
 */
public fun ClassReader.toClassNode(parsingOptions: Int = 0): ClassNode =
    ClassNode().also { node -> accept(node, parsingOptions) }

/**
 * Serializes this [ClassNode] into JVM classfile bytes using [HierarchyClassWriter] configured by
 * [options], automatically registering this node's header for self-referential frame computation.
 */
public fun ClassNode.toByteArray(options: ClassWriteOptions = ClassWriteOptions.Default): ByteArray {
    val selfHeader = toClassHeader()
    val effectiveResolver =
        ClassHierarchyResolver { target ->
            if (target == selfHeader.name) selfHeader else options.resolver.resolve(target)
        }
    val writer =
        HierarchyClassWriter(
            flags = options.flags,
            resolver = effectiveResolver,
            lenient = options.lenientHierarchy,
        )
    accept(writer)
    return writer.toByteArray()
}

/**
 * Bridges this collection of [ClassNode]s into a lazy [ClassHierarchyResolver].
 */
public fun Iterable<ClassNode>.toHierarchyResolver(): ClassHierarchyResolver {
    val map = associateBy { it.internalName }
    return ClassHierarchyResolver { name -> map[name]?.toClassHeader() }
}

/**
 * Bridges this map of [ClassNode]s into a lazy [ClassHierarchyResolver].
 */
public fun Map<InternalName, ClassNode>.toHierarchyResolver(): ClassHierarchyResolver {
    val snapshot = toMap()
    return ClassHierarchyResolver { name -> snapshot[name]?.toClassHeader() }
}

/**
 * Constructs a [ClassNode] using `ClassBuilder`.
 */
@OptIn(ExperimentalContracts::class)
public fun buildClassNode(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: ClassBuilder.() -> Unit,
): ClassNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassNode().apply {
        buildClass(name, access, version, superName, interfaces, signature, block)
    }
}

/**
 * Constructs an interface [ClassNode] using `ClassBuilder`.
 */
@OptIn(ExperimentalContracts::class)
public fun buildInterfaceNode(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: ClassBuilder.() -> Unit,
): ClassNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassNode().apply {
        buildInterface(name, access, version, interfaces, signature, block)
    }
}

/**
 * Constructs an `@interface` annotation [ClassNode] using `ClassBuilder`.
 */
@OptIn(ExperimentalContracts::class)
public fun buildAnnotationClassNode(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
    version: ClassVersion = ClassVersion.Java8,
    block: ClassBuilder.() -> Unit,
): ClassNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassNode().apply {
        buildAnnotation(name, access, version, block)
    }
}

/**
 * Constructs a Java 16+ record [ClassNode] using `RecordBuilder`.
 */
@OptIn(ExperimentalContracts::class)
public fun buildRecordNode(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
    version: ClassVersion = ClassVersion.Java17,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: RecordBuilder.() -> Unit,
): ClassNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassNode().apply {
        buildRecord(name, access, version, interfaces, signature, block)
    }
}

/**
 * Constructs a JVM enum [ClassNode] using `EnumBuilder`.
 */
@OptIn(ExperimentalContracts::class)
public fun buildEnumNode(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: EnumBuilder.() -> Unit,
): ClassNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassNode().apply {
        buildEnum(name, access, version, interfaces, signature, block)
    }
}

/**
 * Constructs a Java 9+ JPMS `module-info` [ClassNode] using `ModuleBuilder`.
 */
@OptIn(ExperimentalContracts::class)
public fun buildModuleNode(
    name: String,
    access: ModuleAccess = ModuleAccess.None,
    version: String? = null,
    classVersion: ClassVersion = ClassVersion.Java9,
    block: ModuleBuilder.() -> Unit,
): ClassNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassNode().apply {
        buildModule(name, access, version, classVersion, block)
    }
}

/**
 * Creates, populates via [FieldBuilder], attaches, and returns a new [FieldNode] on this [ClassNode].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.addField(
    name: String,
    type: TypeDescriptor,
    access: FieldAccess = FieldAccess.Private,
    value: Any? = null,
    signature: JvmSignature? = null,
    block: FieldBuilder.() -> Unit = {},
): FieldNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(!type.isVoid) { "Field '$name' cannot have void ('V') type." }
    val normalizedValue = normalizeTreeFieldConstantValue(name, type, access, value)
    val node = FieldNode(access.raw, name, type.value, signature?.value, normalizedValue)
    node.buildField(block)
    if (fields == null) {
        fields = ArrayList()
    }
    fields.add(node)
    return node
}

/**
 * Creates, populates via [FieldBuilder], attaches, and returns a new [FieldNode] of reified type
 * [T] on this [ClassNode].
 */
public inline fun <reified T> ClassNode.addField(
    name: String,
    access: FieldAccess = FieldAccess.Private,
    value: Any? = null,
    signature: JvmSignature? = null,
    noinline block: FieldBuilder.() -> Unit = {},
): FieldNode = addField(name, TypeDescriptor.of<T>(), access, value, signature, block)

/**
 * Creates, populates via [MethodBuilder], attaches, and returns a new concrete [MethodNode] on
 * this [ClassNode].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.addMethod(
    name: String,
    descriptor: MethodDescriptor,
    access: MethodAccess = MethodAccess.Public,
    exceptions: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    body: MethodBuilder.() -> Unit,
): MethodNode {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    if (name == "<init>") {
        require(descriptor.returnType.isVoid) {
            "Constructor descriptor must return 'V', got '${descriptor.value}'."
        }
        require(!access.isStatic) {
            "Constructor '<init>${descriptor.value}' cannot be static."
        }
    }
    require(!access.isAbstract && !access.isNative) {
        "addMethod creates concrete methods; cannot set Abstract or Native on '$name${descriptor.value}'."
    }
    val exceptionArray =
        if (exceptions.isEmpty()) null else Array(exceptions.size) { index -> exceptions[index].value }
    val node = MethodNode(access.raw, name, descriptor.value, signature?.value, exceptionArray)
    node.buildMethod(internalName, access, name, descriptor, body)
    if (methods == null) {
        methods = ArrayList()
    }
    methods.add(node)
    return node
}

private fun normalizeTreeFieldConstantValue(
    name: String,
    type: TypeDescriptor,
    access: FieldAccess,
    value: Any?,
): Any? =
    value?.let {
        require(access.isStatic) {
            "Only static fields may carry a ConstantValue initializer (field '$name')."
        }
        normalizeTreeFieldConstant(name, type, it)
    }

private fun normalizeTreeFieldConstant(
    name: String,
    type: TypeDescriptor,
    value: Any,
): Any =
    when (type) {
        TypeDescriptor.Boolean -> (value as? Boolean)?.let { b -> if (b) 1 else 0 }

        TypeDescriptor.Byte -> (value as? Byte)?.toInt()

        TypeDescriptor.Short -> (value as? Short)?.toInt()

        TypeDescriptor.Char -> (value as? Char)?.code

        TypeDescriptor.Int -> value as? Int

        TypeDescriptor.Long -> value as? Long

        TypeDescriptor.Float -> value as? Float

        TypeDescriptor.Double -> value as? Double

        TypeDescriptor.String -> value as? String

        else -> throw IllegalArgumentException(
            "Field '$name' of type '${type.value}' cannot have a ConstantValue attribute (JVMS §4.7.2).",
        )
    } ?: throw IllegalArgumentException(
        "ConstantValue of type '${value::class.java.name}' is incompatible " +
            "with field '$name' of type '${type.value}'.",
    )
