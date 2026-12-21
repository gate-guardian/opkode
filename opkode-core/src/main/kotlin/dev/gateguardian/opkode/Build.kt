@file:JvmName("Builders")
@file:Suppress("LongParameterList")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.ModuleAccess
import org.objectweb.asm.ClassWriter
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Builds a classfile into a [ByteArray] with `COMPUTE_FRAMES` and [hierarchy]-aware
 * stack-map computation handled automatically. The class under construction registers
 * itself into the working hierarchy, so self-referential frame merges need no manual
 * `withSelf` wiring. For raw ASM pipelines use `ClassVisitor.emitClass` instead.
 */
@OptIn(ExperimentalContracts::class)
public fun buildClass(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: ClassBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return HierarchyClassWriter(hierarchy).write {
        emitClass(name, access, version, superName, interfaces, signature, block)
    }
}

/**
 * Builds a JVM interface classfile into a [ByteArray]; see [buildClass].
 */
@OptIn(ExperimentalContracts::class)
public fun buildInterface(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: ClassBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return HierarchyClassWriter(hierarchy).write {
        emitInterface(name, access, version, interfaces, signature, block)
    }
}

/**
 * Builds a JVM annotation type (`@interface`) classfile into a [ByteArray]; see [buildClass].
 */
@OptIn(ExperimentalContracts::class)
public fun buildAnnotation(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
    version: ClassVersion = ClassVersion.Java8,
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: ClassBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return HierarchyClassWriter(hierarchy).write {
        emitAnnotation(name, access, version, block)
    }
}

/**
 * Builds a JVM `enum` classfile into a [ByteArray]; see [buildClass].
 */
@OptIn(ExperimentalContracts::class)
public fun buildEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: EnumBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return HierarchyClassWriter(hierarchy).write {
        emitEnum(name, access, version, interfaces, signature, block)
    }
}

/**
 * Builds a Java 16+ `record` classfile into a [ByteArray]; see [buildClass].
 */
@OptIn(ExperimentalContracts::class)
public fun buildRecord(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
    version: ClassVersion = ClassVersion.Java17,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: RecordBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return HierarchyClassWriter(hierarchy).write {
        emitRecord(name, access, version, interfaces, signature, block)
    }
}

/**
 * Builds a Java 9+ `module-info` classfile into a [ByteArray]. `module-info` carries no
 * bytecode, so no frame computation or hierarchy resolution is needed.
 */
@OptIn(ExperimentalContracts::class)
public fun buildModule(
    name: String,
    access: ModuleAccess = ModuleAccess.None,
    version: String? = null,
    classVersion: ClassVersion = ClassVersion.Java9,
    block: ModuleBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return ClassWriter(0)
        .apply {
            emitModule(name, access, version, classVersion, block)
        }.toByteArray()
}

/**
 * Builds several classfiles in one batch with a shared, declaration-aware [ClassHierarchy]:
 * all [ClassBatchBuilder.declare] calls must precede the first build call, in-batch
 * declarations resolve before external [hierarchy] dependencies, and every emitted class
 * registers itself for cross-reference frame merges.
 *
 * Returns a [LinkedHashMap]-ordered map keyed by class name, in build order.
 * The batch scope is single-threaded; a shared resolver cache must be thread-safe.
 */
@OptIn(ExperimentalContracts::class)
public fun buildClasses(
    hierarchy: ClassHierarchy = ClassHierarchy.Default,
    block: ClassBatchBuilder.() -> Unit,
): Map<InternalName, ByteArray> {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val batch = ClassBatchBuilder(hierarchy)
    batch.block()
    return batch.outputs()
}
