package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import org.objectweb.asm.ClassVisitor

/**
 * Batch scope for [buildClasses]. Declare complete headers with [ClassInfo.ofInterface], [ClassInfo.ofAnnotation],
 * [ClassInfo.ofEnum] or [ClassInfo.ofRecord] for forward references. Each build requires the declared class kind,
 * superclass and interfaces to match its output. For example, pair `declare(ClassInfo.ofRecord(point))` with
 * `buildRecord(point) { ... }`.
 */
@BytecodeDsl
public class ClassBatchBuilder internal constructor(private val baseHierarchy: ClassHierarchy) {
    private val declared = LinkedHashMap<InternalName, ClassInfo>()
    private val emitted = LinkedHashMap<InternalName, ByteArray>()
    private val batchHierarchy =
        lazy(LazyThreadSafetyMode.NONE) {
            ClassHierarchyResolver.of(declared).toHierarchy() + baseHierarchy
        }

    /**
     * Registers [info] for in-batch resolution and (optionally) later emission. Must be called before the first
     * `build*` call; declaring without building is legal (the class still participates in hierarchy resolution).
     */
    public fun declare(info: ClassInfo) {
        check(!batchHierarchy.isInitialized()) {
            "Class '${info.name}' must be declared before the first build call"
        }
        require(declared.putIfAbsent(info.name, info) == null) {
            "Class '${info.name}' cannot be declared twice in this batch"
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
        build(name) { info ->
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
        build(name, ClassAccess.Interface) { info ->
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
        build(name, ClassAccess.Annotation) { info ->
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
        build(name, ClassAccess.Enum) { info ->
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
        build(name, ClassAccess.Record) { info ->
            emitRecord(name, info.access, version, info.interfaces, signature, block)
        }
    }

    @OptIn(ExperimentalContracts::class)
    private inline fun build(
        name: InternalName,
        kind: ClassAccess = ClassAccess.None,
        emit: ClassVisitor.(ClassInfo) -> Unit,
    ) {
        contract { callsInPlace(emit, InvocationKind.EXACTLY_ONCE) }
        val hierarchy = batchHierarchy.value
        val info = requireNotNull(declared[name]) { "Class '$name' must be declared before building" }
        require(name !in emitted) { "Class '$name' cannot be emitted twice in this batch" }
        info.requireCompatibleKind(kind)
        emitted[name] = HierarchyClassWriter(hierarchy).write { emit(info) }
    }

    internal fun outputs(): Map<InternalName, ByteArray> = emitted
}

private fun ClassInfo.requireCompatibleKind(kind: ClassAccess) {
    val declaredKind =
        when {
            isAnnotation -> ClassAccess.Annotation
            isInterface -> ClassAccess.Interface
            isEnum -> ClassAccess.Enum
            access.isRecord || superName == InternalName.Record -> ClassAccess.Record
            else -> ClassAccess.None
        }
    require(declaredKind == kind) {
        "Class '$name' must match the requested kind $kind, got $declaredKind"
    }
    val expectedSuper =
        when (kind) {
            ClassAccess.Record -> InternalName.Record
            ClassAccess.Enum -> InternalName.Enum
            ClassAccess.Interface,
            ClassAccess.Annotation -> InternalName.Object
            else -> return
        }
    require(superName == expectedSuper) {
        "Class '$name' requires superclass '$expectedSuper', got '$superName'"
    }
    if (kind == ClassAccess.Annotation) {
        require(isInterface && interfaces == listOf(InternalName.Annotation)) {
            "Annotation '$name' must be an interface extending only java/lang/annotation/Annotation"
        }
    }
}
