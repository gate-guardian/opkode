package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Batch scope for [buildClasses]. Declare complete headers with [ClassInfo.ofInterface],
 * [ClassInfo.ofAnnotation], [ClassInfo.ofEnum] or [ClassInfo.ofRecord] for forward references.
 * A plain declaration can also be completed by a specialized build call.
 */
@BytecodeDsl
public class ClassBatchBuilder
    internal constructor(
        private val baseHierarchy: ClassHierarchy,
    ) {
        private val declared = LinkedHashMap<InternalName, ClassInfo>()
        private val emitted = LinkedHashMap<InternalName, ByteArray>()
        private var declarationsClosed = false

        // Only a frame merge that consulted a still-pending header can need a second pass.
        private val dependents = mutableMapOf<InternalName, MutableSet<InternalName>>()
        private val staleFrames = mutableSetOf<InternalName>()

        private fun hierarchyFor(caller: InternalName): ClassHierarchy {
            val resolver =
                ClassHierarchyResolver { name ->
                    val info = declared[name]
                    if (info != null && name !in emitted) {
                        dependents.getOrPut(name) { mutableSetOf() }.add(caller)
                    }
                    info
                }
            return resolver.toHierarchy() + baseHierarchy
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
            declarationsClosed = true
            val info =
                declared[name]
                    ?: throw IllegalArgumentException(
                        "Class '$name' is not declared in this batch; call declare(ClassInfo) first",
                    )
            require(name !in emitted) { "Class '$name' is already emitted in this batch" }
            if (kind != ClassAccess.None) info.requireCompatibleKind(kind)

            val writer = HierarchyClassWriter(hierarchyFor(name))
            val bytes = writer.write { emit(info) }
            val actual = writer.registeredSelf ?: info
            val readers = dependents.remove(name)
            if (readers != null && !info.hasSameHierarchy(actual)) {
                staleFrames.addAll(readers)
            }
            declared[name] = actual
            emitted[name] = bytes
        }

        internal fun outputs(): Map<InternalName, ByteArray> {
            if (staleFrames.isEmpty()) return emitted

            val hierarchy = ClassHierarchyResolver.of(declared).toHierarchy() + baseHierarchy
            for (name in staleFrames) {
                val bytes = emitted[name] ?: continue
                emitted[name] = recomputeFrames(bytes, hierarchy)
            }
            return emitted
        }
    }

private fun ClassInfo.hasSameHierarchy(other: ClassInfo): Boolean =
    superName == other.superName && interfaces == other.interfaces && isInterface == other.isInterface

private fun ClassInfo.requireCompatibleKind(kind: ClassAccess) {
    val declaredKind =
        when {
            isAnnotation -> ClassAccess.Annotation
            isInterface -> ClassAccess.Interface
            isEnum -> ClassAccess.Enum
            access.isRecord -> ClassAccess.Record
            else -> ClassAccess.None
        }
    require(declaredKind == ClassAccess.None || declaredKind == kind) {
        "Class '$name' cannot be built as $kind with declared flags $access"
    }
    val expectedSuper =
        when (kind) {
            ClassAccess.Record -> InternalName.Record
            ClassAccess.Enum -> InternalName.Enum
            else -> InternalName.Object
        }
    require(superName == InternalName.Object || superName == expectedSuper) {
        "Class '$name' requires superclass '$expectedSuper', got '$superName'"
    }
    if (kind == ClassAccess.Annotation) {
        require(interfaces.isEmpty() || interfaces == listOf(InternalName.Annotation)) {
            "Annotation '$name' cannot declare additional interfaces, got $interfaces"
        }
    }
}

// Keep constant-pool indices for custom attributes. Wrapping each method prevents ASM from
// copying its original bytecode and stale frames directly into the reader-backed writer.
private fun recomputeFrames(
    bytes: ByteArray,
    hierarchy: ClassHierarchy,
): ByteArray {
    val reader = ClassReader(bytes)
    val writer = HierarchyClassWriter(reader, hierarchy)
    val visitor =
        object : ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitMethod(
                access: Int,
                name: String,
                descriptor: String,
                signature: String?,
                exceptions: Array<out String>?,
            ): MethodVisitor {
                val method = super.visitMethod(access, name, descriptor, signature, exceptions)
                return object : MethodVisitor(Opcodes.ASM9, method) {}
            }
        }
    reader.accept(visitor, ClassReader.SKIP_FRAMES)
    return writer.toByteArray()
}
