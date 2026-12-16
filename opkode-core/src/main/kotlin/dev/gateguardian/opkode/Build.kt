@file:JvmName("Builders")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.ModuleAccess
import org.objectweb.asm.ClassVisitor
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

/**
 * Batch scope for [buildClasses]. Class headers come from [declare] — build calls only
 * supply `version`, `signature`, and the class body, so a declared header can never
 * diverge from the emitted one.
 */
@BytecodeDsl
public class ClassBatchBuilder
    internal constructor(
        private val baseHierarchy: ClassHierarchy,
    ) {
        private val declared = LinkedHashMap<InternalName, ClassInfo>()
        private val emitted = LinkedHashMap<InternalName, ByteArray>()
        private var declarationsClosed = false

        private val batchHierarchy: ClassHierarchy by lazy {
            declared.values.fold(baseHierarchy) { h, info -> h.withSelf(info) }
        }

        /**
         * Registers [info] for in-batch resolution and (optionally) later emission.
         * Must be called before the first `build*` call; declaring without building is
         * legal (the class still participates in hierarchy resolution).
         */
        public fun declare(info: ClassInfo) {
            check(!declarationsClosed) {
                "ClassBatchBuilder.declare must precede the first build call"
            }
            require(declared.putIfAbsent(info.name, info) == null) {
                "Class '${info.name}' is declared more than once in this batch"
            }
        }

        /** Emits the class declared as [name] (empty body allowed when [block] is omitted). */
        @OptIn(ExperimentalContracts::class)
        public fun buildClass(
            name: InternalName,
            version: ClassVersion = ClassVersion.Java8,
            signature: JvmSignature? = null,
            block: ClassBuilder.() -> Unit = {},
        ) {
            contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
            build(name, version) { info ->
                emitClass(name, info.access, version, info.superName, info.interfaces, signature, block)
            }
        }

        /** Emits the interface declared as [name]. */
        @OptIn(ExperimentalContracts::class)
        public fun buildInterface(
            name: InternalName,
            version: ClassVersion = ClassVersion.Java8,
            signature: JvmSignature? = null,
            block: ClassBuilder.() -> Unit = {},
        ) {
            contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
            build(name, version) { info ->
                emitInterface(name, info.access, version, info.interfaces, signature, block)
            }
        }

        /** Emits the `@interface` declared as [name]. */
        @OptIn(ExperimentalContracts::class)
        public fun buildAnnotation(
            name: InternalName,
            version: ClassVersion = ClassVersion.Java8,
            block: ClassBuilder.() -> Unit = {},
        ) {
            contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
            build(name, version) { info ->
                emitAnnotation(name, info.access, version, block)
            }
        }

        /** Emits the `enum` declared as [name]. */
        @OptIn(ExperimentalContracts::class)
        public fun buildEnum(
            name: InternalName,
            version: ClassVersion = ClassVersion.Java8,
            signature: JvmSignature? = null,
            block: EnumBuilder.() -> Unit = {},
        ) {
            contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
            build(name, version) { info ->
                emitEnum(name, info.access, version, info.interfaces, signature, block)
            }
        }

        /** Emits the `record` declared as [name]. */
        @OptIn(ExperimentalContracts::class)
        public fun buildRecord(
            name: InternalName,
            version: ClassVersion = ClassVersion.Java17,
            signature: JvmSignature? = null,
            block: RecordBuilder.() -> Unit = {},
        ) {
            contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
            build(name, version) { info ->
                emitRecord(name, info.access, version, info.interfaces, signature, block)
            }
        }

        private inline fun build(
            name: InternalName,
            version: ClassVersion,
            emit: ClassVisitor.(ClassInfo) -> Unit,
        ) {
            declarationsClosed = true
            val info =
                declared[name]
                    ?: throw IllegalArgumentException(
                        "Class '$name' is not declared in this batch; call declare(ClassInfo) first",
                    )
            require(name !in emitted) { "Class '$name' is already emitted in this batch" }
            emitted[name] =
                HierarchyClassWriter(batchHierarchy, self = info).write {
                    emit(info)
                }
        }

        internal fun outputs(): Map<InternalName, ByteArray> = emitted
    }
