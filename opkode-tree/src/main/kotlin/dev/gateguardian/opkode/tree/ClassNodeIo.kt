@file:JvmName("ClassNodeIo")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.ClassBuilder
import dev.gateguardian.opkode.FieldBuilder
import dev.gateguardian.opkode.MethodBuilder
import dev.gateguardian.opkode.classpath.ClassFileSource
import dev.gateguardian.opkode.classpath.ClassPath
import dev.gateguardian.opkode.emitClass
import dev.gateguardian.opkode.emitField
import dev.gateguardian.opkode.emitMethod
import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.MethodNode

/** Edits a Java 6+ class, reusing its constant pool and recomputing frames against [hierarchy]. */
@OptIn(ExperimentalContracts::class)
public fun ByteArray.transform(
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: ClassNode.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val reader = ClassReader(this)
    val node = reader.toClassNode()
    require(node.classVersion >= ClassVersion.Java6) { "transform requires Java 6 or later, got ${node.classVersion}" }
    node.block()
    return HierarchyClassWriter(reader, hierarchy).write { node.accept(this) }
}

/** Edits exactly one method. Supply [descriptor] to disambiguate overloaded methods. */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.modifyMethod(
    name: String,
    descriptor: MethodDescriptor? = null,
    block: MethodNode.() -> Unit,
): MethodNode {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val matches = methods.orEmpty().filter { it.name == name && (descriptor == null || it.desc == descriptor.value) }
    if (matches.isEmpty()) throw NoSuchElementException("${this.name} must declare $name${descriptor?.value.orEmpty()}")
    require(matches.size == 1) { "Method ${this.name}.$name requires an unambiguous descriptor" }
    return matches.single().apply(block)
}

/** Parses these classfile bytes into an ASM [ClassNode]. */
public fun ByteArray.toClassNode(parsingOptions: Int = 0): ClassNode = ClassReader(this).toClassNode(parsingOptions)

/** Accepts this [ClassReader] into a new ASM [ClassNode]. */
public fun ClassReader.toClassNode(parsingOptions: Int = 0): ClassNode =
    ClassNode().also { node -> accept(node, parsingOptions) }

/** Extracts lightweight [ClassInfo] metadata from this [ClassNode] without copying members. */
public fun ClassNode.toClassInfo(): ClassInfo =
    ClassInfo(
        name = internalName,
        access = classAccess,
        superName = superInternalName,
        interfaces = interfaceNames,
    )

/**
 * Reads and parses the classfile for [name] from this [ClassFileSource] into an ASM [ClassNode], returning `null` if
 * absent.
 */
public fun ClassFileSource.readClassNode(
    name: InternalName,
    parsingOptions: Int = 0,
): ClassNode? = readBytes(name)?.toClassNode(parsingOptions)

/** Iterates all class entries exposed by this [ClassPath], parsing each into a [ClassNode]. */
public fun ClassPath.forEachClassNode(
    parsingOptions: Int = 0,
    action: (ClassNode) -> Unit,
) {
    for (entry in entries()) {
        readClassNode(entry, parsingOptions)?.let(action)
    }
}

/** Bridges this collection of [ClassNode]s into a lazy [ClassHierarchyResolver]. */
public fun Iterable<ClassNode>.toClassHierarchyResolver(): ClassHierarchyResolver {
    val map = associateBy { it.internalName }
    return if (map.isEmpty()) {
        ClassHierarchyResolver.Empty
    } else {
        ClassHierarchyResolver { name -> map[name]?.toClassInfo() }
    }
}

/** Bridges this map of [ClassNode]s into a lazy [ClassHierarchyResolver]. */
public fun Map<InternalName, ClassNode>.toClassHierarchyResolver(): ClassHierarchyResolver {
    if (isEmpty()) {
        return ClassHierarchyResolver.Empty
    }
    val snapshot = toMap()
    return ClassHierarchyResolver { name -> snapshot[name]?.toClassInfo() }
}

/** Bridges this collection of [ClassNode]s into a lazy [ClassHierarchy]. */
public fun Iterable<ClassNode>.toClassHierarchy(): ClassHierarchy = toClassHierarchyResolver().toHierarchy()

/** Bridges this map of [ClassNode]s into a lazy [ClassHierarchy]. */
public fun Map<InternalName, ClassNode>.toClassHierarchy(): ClassHierarchy = toClassHierarchyResolver().toHierarchy()

/** Serializes this [ClassNode] into JVM classfile bytes using the supplied [writer]. */
public fun ClassNode.toByteArray(writer: ClassWriter): ByteArray {
    accept(writer)
    return writer.toByteArray()
}

/**
 * Serializes this [ClassNode] into JVM classfile bytes using [HierarchyClassWriter] backed by [hierarchy] (computing
 * stack-map frames non-reflectively).
 */
public fun ClassNode.toByteArray(hierarchy: ClassHierarchy = ClassHierarchy.Default): ByteArray =
    toByteArray(HierarchyClassWriter(hierarchy, self = toClassInfo()))

/** Constructs a [ClassNode] using `ClassBuilder`. */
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
        emitClass(name, access, version, superName, interfaces, signature, block)
    }
}

/** Creates, populates via [FieldBuilder], attaches, and returns a new [FieldNode] on this [ClassNode]. */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.addField(
    name: String,
    type: TypeDescriptor,
    access: FieldAccess = FieldAccess.Private,
    value: Any? = null,
    signature: JvmSignature? = null,
    block: FieldBuilder.() -> Unit = {},
): FieldNode {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    if (fields == null) {
        fields = ArrayList()
    }
    emitField(name, type, access, value, signature, block)
    return fields.last()
}

/**
 * Creates, populates via [FieldBuilder], attaches, and returns a new [FieldNode] of reified type [T] on this
 * [ClassNode].
 */
public inline fun <reified T> ClassNode.addField(
    name: String,
    access: FieldAccess = FieldAccess.Private,
    value: Any? = null,
    signature: JvmSignature? = null,
    noinline block: FieldBuilder.() -> Unit = {},
): FieldNode = addField(name, TypeDescriptor.of<T>(), access, value, signature, block)

/** Creates, populates via [MethodBuilder], attaches, and returns a new concrete [MethodNode] on this [ClassNode]. */
@OptIn(ExperimentalContracts::class)
public fun ClassNode.addMethod(
    name: String,
    descriptor: MethodDescriptor,
    access: MethodAccess = MethodAccess.Public,
    exceptions: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    body: MethodBuilder.() -> Unit,
): MethodNode {
    contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
    if (methods == null) {
        methods = ArrayList()
    }
    emitMethod(internalName, name, descriptor, access, exceptions, signature, body)
    return methods.last()
}
