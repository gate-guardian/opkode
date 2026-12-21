@file:JvmName("BytecodeVerifiers")
@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.util

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.ClassResolutionException
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.hierarchy.UnresolvedClassException
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Collections
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.RecordComponentVisitor
import org.objectweb.asm.Type
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.analysis.Analyzer
import org.objectweb.asm.tree.analysis.AnalyzerException
import org.objectweb.asm.tree.analysis.BasicValue
import org.objectweb.asm.tree.analysis.SimpleVerifier
import org.objectweb.asm.util.CheckClassAdapter
import org.objectweb.asm.util.Textifier
import org.objectweb.asm.util.TraceMethodVisitor

private const val CLASS_MINOR_OFFSET: Int = 4
private const val CLASS_MAJOR_OFFSET: Int = 6

/** Thrown when ASM structural, frame, or data-flow bytecode verification fails. */
public class BytecodeVerificationException(
    message: String,
    cause: Throwable? = null,
) : AssertionError(message, cause)

/**
 * Classfile-level attributes introduced in newer JVM releases that bytecode-backporting tools may deliberately retain
 * in downgraded classfiles.
 */
public enum class ClassAttribute {
    /** Java 11+ `NestHost` and `NestMembers` attributes. */
    NestMate,

    /** Java 16+ `Record` component attributes. */
    Record,

    /** Java 17+ `PermittedSubclasses` attribute (`sealed` hierarchies). */
    PermittedSubclasses,
}

/** Immutable configuration for [BytecodeVerifier]. */
@Suppress("LongParameterList")
public class VerificationOptions(
    public val computeFrames: Boolean = true,
    public val hierarchy: ClassHierarchy = ClassHierarchy.Default,
    public val checkDataFlow: Boolean = true,
    public val minVersion: ClassVersion? = null,
    public val maxVersion: ClassVersion? = null,
    allowedLegacyAttributes: Set<ClassAttribute> = emptySet(),
) {
    public val allowedLegacyAttributes: Set<ClassAttribute> = allowedLegacyAttributes.toSet()

    /** Returns a modified copy of these options with the specified properties replaced. */
    public fun copy(
        computeFrames: Boolean = this.computeFrames,
        hierarchy: ClassHierarchy = this.hierarchy,
        checkDataFlow: Boolean = this.checkDataFlow,
        minVersion: ClassVersion? = this.minVersion,
        maxVersion: ClassVersion? = this.maxVersion,
        allowedLegacyAttributes: Set<ClassAttribute> = this.allowedLegacyAttributes,
    ): VerificationOptions =
        VerificationOptions(
            computeFrames = computeFrames,
            hierarchy = hierarchy,
            checkDataFlow = checkDataFlow,
            minVersion = minVersion,
            maxVersion = maxVersion,
            allowedLegacyAttributes = allowedLegacyAttributes,
        )

    override fun equals(other: Any?): Boolean =
        this === other ||
            (other is VerificationOptions &&
                computeFrames == other.computeFrames &&
                hierarchy == other.hierarchy &&
                checkDataFlow == other.checkDataFlow &&
                minVersion == other.minVersion &&
                maxVersion == other.maxVersion &&
                allowedLegacyAttributes == other.allowedLegacyAttributes)

    override fun hashCode(): Int {
        var result = computeFrames.hashCode()
        result = 31 * result + hierarchy.hashCode()
        result = 31 * result + checkDataFlow.hashCode()
        result = 31 * result + (minVersion?.hashCode() ?: 0)
        result = 31 * result + (maxVersion?.hashCode() ?: 0)
        result = 31 * result + allowedLegacyAttributes.hashCode()
        return result
    }

    override fun toString(): String =
        "VerificationOptions(computeFrames=$computeFrames, hierarchy=$hierarchy, " +
            "checkDataFlow=$checkDataFlow, minVersion=$minVersion, maxVersion=$maxVersion, " +
            "allowedLegacyAttributes=$allowedLegacyAttributes)"

    public companion object {
        /**
         * Default [VerificationOptions] using `COMPUTE_FRAMES`, [ClassHierarchy.Default], strict hierarchy checks, and
         * full data-flow verification.
         */
        public val Default: VerificationOptions = VerificationOptions()

        /** Legacy pre-Java 6 [VerificationOptions] using `COMPUTE_MAXS` instead of `COMPUTE_FRAMES`. */
        public val Legacy: VerificationOptions = VerificationOptions(computeFrames = false)
    }
}

/**
 * Non-reflective ASM bytecode verification utilities combining [CheckClassAdapter], [HierarchyClassWriter] frame
 * computation, version bounds, and [ClassHierarchy]-backed data-flow analysis.
 */
public object BytecodeVerifier {
    /**
     * Verifies [bytecode] using [options] (`COMPUTE_FRAMES` / `COMPUTE_MAXS`, version bounds, legacy attribute
     * allowances, and data-flow verification).
     */
    public fun verify(
        bytecode: ByteArray,
        options: VerificationOptions = VerificationOptions.Default,
    ): ByteArray = verifyInternal(bytecode, options)

    /** Serializes and verifies a [ClassNode] using [options]. */
    public fun verify(
        classNode: ClassNode,
        options: VerificationOptions = VerificationOptions.Default,
    ): ByteArray {
        val selfInfo =
            ClassInfo(
                name = InternalName(classNode.name),
                access = ClassAccess(classNode.access),
                superName = classNode.superName?.let(::InternalName),
                interfaces = classNode.interfaces.orEmpty().map(::InternalName),
            )
        val effectiveHierarchy = options.hierarchy.withSelf(selfInfo)
        val writer = createWriter(options.computeFrames, effectiveHierarchy)
        runStructuralCheck("ClassNode") {
            classNode.accept(
                VerificationClassAdapter(
                    downstream = writer,
                    checkDataFlow = options.checkDataFlow,
                    options = options,
                    enforceVersionBounds = true,
                )
            )
        }
        val output = writer.toByteArray()
        if (options.checkDataFlow) {
            runDataFlowVerify(output, options, effectiveHierarchy)
        }
        return output
    }

    /**
     * Runs multi-error verification on [bytecode] without aborting on the first failure, returning all
     * [VerificationDiagnostic]s across header, structural, and method data-flow phases.
     */
    public fun diagnose(
        bytecode: ByteArray,
        options: VerificationOptions = VerificationOptions.Default,
    ): List<VerificationDiagnostic> {
        val diagnostics = ArrayList<VerificationDiagnostic>()
        val header = parseBytecodeHeader(bytecode, diagnostics) ?: return Collections.unmodifiableList(diagnostics)
        val (reader, selfInfo, classVersion) = header
        collectVersionDiagnostics(classVersion, selfInfo.name, options, diagnostics)

        val effectiveHierarchy = options.hierarchy.withSelf(selfInfo)
        val writer = createWriter(options.computeFrames, effectiveHierarchy)
        val structuralOk =
            runDiagnosticStructure("Bytecode", selfInfo.name, diagnostics) {
                reader.accept(
                    VerificationClassAdapter(
                        downstream = writer,
                        checkDataFlow = false,
                        options = options,
                        enforceVersionBounds = false,
                    ),
                    0,
                )
            }
        if (options.checkDataFlow) {
            val targetBytes = if (structuralOk) writer.toByteArray() else bytecode
            diagnoseBytecodeDataFlow(targetBytes, selfInfo.name, options, effectiveHierarchy, diagnostics)
        }
        return Collections.unmodifiableList(diagnostics)
    }

    /**
     * Runs multi-error verification on [classNode] without aborting on the first failure, returning all
     * [VerificationDiagnostic]s across header, structural, and method data-flow phases.
     */
    public fun diagnose(
        classNode: ClassNode,
        options: VerificationOptions = VerificationOptions.Default,
    ): List<VerificationDiagnostic> {
        val diagnostics = ArrayList<VerificationDiagnostic>()
        val selfInfo = parseClassNodeHeader(classNode, diagnostics) ?: return Collections.unmodifiableList(diagnostics)
        collectClassNodeVersionDiagnostics(classNode.version, selfInfo.name, options, diagnostics)

        val effectiveHierarchy = options.hierarchy.withSelf(selfInfo)
        val writer = createWriter(options.computeFrames, effectiveHierarchy)
        val structuralOk =
            runDiagnosticStructure("ClassNode", selfInfo.name, diagnostics) {
                classNode.accept(
                    VerificationClassAdapter(
                        downstream = writer,
                        checkDataFlow = false,
                        options = options,
                        enforceVersionBounds = false,
                    )
                )
            }
        if (options.checkDataFlow) {
            if (structuralOk) {
                diagnoseBytecodeDataFlow(writer.toByteArray(), selfInfo.name, options, effectiveHierarchy, diagnostics)
            } else {
                collectClassNodeDataFlowDiagnostics(classNode, effectiveHierarchy, diagnostics)
            }
        }
        return Collections.unmodifiableList(diagnostics)
    }

    private fun verifyInternal(
        bytecode: ByteArray,
        options: VerificationOptions,
    ): ByteArray {
        val selfInfo = ClassInfo.ofBytes(bytecode)
        val effectiveHierarchy = options.hierarchy.withSelf(selfInfo)
        val writer = createWriter(options.computeFrames, effectiveHierarchy)
        runStructuralCheck("Bytecode") {
            ClassReader(bytecode)
                .accept(
                    VerificationClassAdapter(
                        downstream = writer,
                        checkDataFlow = options.checkDataFlow,
                        options = options,
                        enforceVersionBounds = true,
                    ),
                    0,
                )
        }
        val output = writer.toByteArray()
        if (options.checkDataFlow) {
            runDataFlowVerify(output, options, effectiveHierarchy)
        }
        return output
    }

    @Suppress("TooGenericExceptionCaught", "ThrowsCount")
    private inline fun runStructuralCheck(
        subject: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (ex: IllegalArgumentException) {
            throw BytecodeVerificationException(ex.message ?: "$subject structural check failed.", ex)
        } catch (ex: IllegalStateException) {
            throw BytecodeVerificationException(ex.message ?: "$subject structural check failed.", ex)
        } catch (ex: IndexOutOfBoundsException) {
            throw BytecodeVerificationException(ex.message ?: "$subject frame computation failed.", ex)
        } catch (ex: ClassResolutionException) {
            throw BytecodeVerificationException(ex.message ?: "$subject hierarchy resolution failed.", ex)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runDataFlowVerify(
        bytecode: ByteArray,
        options: VerificationOptions,
        hierarchy: ClassHierarchy,
    ) {
        val cn = ClassNode()
        runStructuralCheck("Bytecode") {
            ClassReader(bytecode)
                .accept(
                    VerificationClassAdapter(
                        downstream = cn,
                        checkDataFlow = false,
                        options = options,
                        enforceVersionBounds = false,
                    ),
                    ClassReader.SKIP_DEBUG,
                )
        }
        val classType = Type.getObjectType(cn.name)
        val superType = cn.superName?.let(Type::getObjectType)
        val interfaces = cn.interfaces.orEmpty().map(Type::getObjectType)
        val isInterface = (cn.access and Opcodes.ACC_INTERFACE) != 0

        for (method in cn.methods.orEmpty()) {
            val verifier =
                HierarchySimpleVerifier(
                    currentClass = classType,
                    currentSuperClass = superType,
                    currentClassInterfaces = interfaces,
                    isInterfaceFlag = isInterface,
                    hierarchy = hierarchy,
                )
            val analyzer = Analyzer(verifier)
            try {
                runStructuralCheck("Bytecode data-flow") {
                    analyzer.analyze(cn.name, method)
                }
            } catch (ex: AnalyzerException) {
                throw BytecodeVerificationException(formatAnalyzerError(cn.name, method, ex), ex)
            }
        }
    }

    private fun formatAnalyzerError(
        owner: String,
        method: MethodNode,
        ex: AnalyzerException,
    ): String {
        val sw = StringWriter()
        PrintWriter(sw).use { pw ->
            pw.println("Error in $owner.${method.name}${method.desc}: ${ex.message}")
            val textifier = Textifier()
            val tmv = TraceMethodVisitor(textifier)
            method.accept(tmv)
            textifier.print(pw)
        }
        return sw.toString().trim()
    }

    private fun createWriter(
        computeFrames: Boolean,
        hierarchy: ClassHierarchy,
    ): ClassWriter =
        if (computeFrames) {
            HierarchyClassWriter(hierarchy = hierarchy)
        } else {
            ClassWriter(ClassWriter.COMPUTE_MAXS)
        }

    @Suppress("TooGenericExceptionCaught")
    private fun parseBytecodeHeader(
        bytecode: ByteArray,
        diagnostics: MutableList<VerificationDiagnostic>,
    ): Triple<ClassReader, ClassInfo, ClassVersion>? =
        try {
            val reader = ClassReader(bytecode)
            val selfInfo = ClassInfo.ofReader(reader)
            val version =
                ClassVersion.of(
                    major = reader.readUnsignedShort(CLASS_MAJOR_OFFSET),
                    minor = reader.readUnsignedShort(CLASS_MINOR_OFFSET),
                )
            Triple(reader, selfInfo, version)
        } catch (ex: RuntimeException) {
            diagnostics.add(
                VerificationDiagnostic(
                    phase = VerificationPhase.Header,
                    message = ex.message ?: "Malformed classfile header.",
                    cause = ex,
                )
            )
            null
        }

    @Suppress("TooGenericExceptionCaught")
    private fun parseClassNodeHeader(
        classNode: ClassNode,
        diagnostics: MutableList<VerificationDiagnostic>,
    ): ClassInfo? =
        try {
            ClassInfo(
                name = InternalName(classNode.name),
                access = ClassAccess(classNode.access),
                superName = classNode.superName?.let(::InternalName),
                interfaces = classNode.interfaces.orEmpty().map(::InternalName),
            )
        } catch (ex: RuntimeException) {
            diagnostics.add(
                VerificationDiagnostic(
                    phase = VerificationPhase.Header,
                    message = ex.message ?: "Invalid ClassNode header.",
                    cause = ex,
                )
            )
            null
        }

    private fun collectClassNodeVersionDiagnostics(
        rawVersion: Int,
        owner: InternalName,
        options: VerificationOptions,
        diagnostics: MutableList<VerificationDiagnostic>,
    ) {
        try {
            collectVersionDiagnostics(ClassVersion(rawVersion), owner, options, diagnostics)
        } catch (ex: IllegalArgumentException) {
            diagnostics.add(
                VerificationDiagnostic(
                    phase = VerificationPhase.Header,
                    message = ex.message ?: "Invalid ClassNode version $rawVersion.",
                    owner = owner,
                    cause = ex,
                )
            )
        }
    }

    private fun collectVersionDiagnostics(
        actualVersion: ClassVersion,
        owner: InternalName,
        options: VerificationOptions,
        diagnostics: MutableList<VerificationDiagnostic>,
    ) {
        options.minVersion?.let { min ->
            if (actualVersion < min) {
                diagnostics.add(
                    VerificationDiagnostic(
                        phase = VerificationPhase.Header,
                        message = "Class '${owner.value}' version $actualVersion is below minimum required $min.",
                        owner = owner,
                    )
                )
            }
        }
        options.maxVersion?.let { max ->
            if (actualVersion > max) {
                diagnostics.add(
                    VerificationDiagnostic(
                        phase = VerificationPhase.Header,
                        message = "Class '${owner.value}' version $actualVersion exceeds maximum allowed $max.",
                        owner = owner,
                    )
                )
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private inline fun runDiagnosticStructure(
        subject: String,
        owner: InternalName,
        diagnostics: MutableList<VerificationDiagnostic>,
        block: () -> Unit,
    ): Boolean =
        try {
            block()
            true
        } catch (ex: IllegalArgumentException) {
            diagnostics.add(
                VerificationDiagnostic(
                    VerificationPhase.Structure,
                    ex.message ?: "$subject structural check failed.",
                    owner = owner,
                    cause = ex,
                )
            )
            false
        } catch (ex: IllegalStateException) {
            diagnostics.add(
                VerificationDiagnostic(
                    VerificationPhase.Structure,
                    ex.message ?: "$subject structural check failed.",
                    owner = owner,
                    cause = ex,
                )
            )
            false
        } catch (ex: IndexOutOfBoundsException) {
            diagnostics.add(
                VerificationDiagnostic(
                    VerificationPhase.Structure,
                    ex.message ?: "$subject frame computation failed.",
                    owner = owner,
                    cause = ex,
                )
            )
            false
        } catch (ex: ClassResolutionException) {
            diagnostics.add(
                VerificationDiagnostic(
                    VerificationPhase.Structure,
                    ex.message ?: "$subject hierarchy resolution failed.",
                    owner = owner,
                    cause = ex,
                )
            )
            false
        }

    private fun diagnoseBytecodeDataFlow(
        bytecode: ByteArray,
        owner: InternalName,
        options: VerificationOptions,
        hierarchy: ClassHierarchy,
        diagnostics: MutableList<VerificationDiagnostic>,
    ) {
        val cn = ClassNode()
        val parsed =
            runDiagnosticStructure("Bytecode", owner, diagnostics) {
                ClassReader(bytecode)
                    .accept(
                        VerificationClassAdapter(
                            downstream = cn,
                            checkDataFlow = false,
                            options = options,
                            enforceVersionBounds = false,
                        ),
                        ClassReader.SKIP_DEBUG,
                    )
            }
        if (parsed) {
            collectClassNodeDataFlowDiagnostics(cn, hierarchy, diagnostics)
        }
    }

    private fun collectClassNodeDataFlowDiagnostics(
        cn: ClassNode,
        hierarchy: ClassHierarchy,
        diagnostics: MutableList<VerificationDiagnostic>,
    ) {
        val owner = InternalName(cn.name)
        val classType = Type.getObjectType(cn.name)
        val superType = cn.superName?.let(Type::getObjectType)
        val interfaces = cn.interfaces.orEmpty().map(Type::getObjectType)
        val isInterface = (cn.access and Opcodes.ACC_INTERFACE) != 0

        for (method in cn.methods.orEmpty()) {
            val verifier =
                HierarchySimpleVerifier(
                    currentClass = classType,
                    currentSuperClass = superType,
                    currentClassInterfaces = interfaces,
                    isInterfaceFlag = isInterface,
                    hierarchy = hierarchy,
                )
            analyzeMethodForDiagnostics(owner, method, verifier, diagnostics)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun analyzeMethodForDiagnostics(
        owner: InternalName,
        method: MethodNode,
        verifier: HierarchySimpleVerifier,
        diagnostics: MutableList<VerificationDiagnostic>,
    ) {
        val descriptor = MethodDescriptor(method.desc)
        try {
            Analyzer(verifier).analyze(owner.value, method)
        } catch (ex: AnalyzerException) {
            val insnIndex = ex.node?.let { node -> method.instructions.indexOf(node).takeIf { it >= 0 } }
            diagnostics.add(
                VerificationDiagnostic(
                    phase = VerificationPhase.DataFlow,
                    message = formatAnalyzerError(owner.value, method, ex),
                    owner = owner,
                    methodName = method.name,
                    methodDescriptor = descriptor,
                    instructionIndex = insnIndex,
                    cause = ex,
                )
            )
        } catch (ex: ClassResolutionException) {
            diagnostics.add(
                VerificationDiagnostic(
                    phase = VerificationPhase.DataFlow,
                    message = ex.message ?: "Bytecode data-flow hierarchy resolution failed.",
                    owner = owner,
                    methodName = method.name,
                    methodDescriptor = descriptor,
                    cause = ex,
                )
            )
        } catch (ex: IllegalArgumentException) {
            diagnostics.add(dataFlowDiagnostic(owner, method, descriptor, ex))
        } catch (ex: IllegalStateException) {
            diagnostics.add(dataFlowDiagnostic(owner, method, descriptor, ex))
        } catch (ex: IndexOutOfBoundsException) {
            diagnostics.add(dataFlowDiagnostic(owner, method, descriptor, ex))
        }
    }

    private fun dataFlowDiagnostic(
        owner: InternalName,
        method: MethodNode,
        descriptor: MethodDescriptor,
        ex: RuntimeException,
    ): VerificationDiagnostic =
        VerificationDiagnostic(
            phase = VerificationPhase.DataFlow,
            message = ex.message ?: "Bytecode data-flow failed.",
            owner = owner,
            methodName = method.name,
            methodDescriptor = descriptor,
            cause = ex,
        )
}

private class VerificationClassAdapter(
    private val downstream: ClassVisitor,
    checkDataFlow: Boolean,
    private val options: VerificationOptions,
    private val enforceVersionBounds: Boolean,
) : CheckClassAdapter(Opcodes.ASM9, downstream, checkDataFlow) {
    private var nestHostVisited: Boolean = false

    override fun visit(
        version: Int,
        access: Int,
        name: String,
        signature: String?,
        superName: String?,
        interfaces: Array<out String>?,
    ) {
        if (enforceVersionBounds) {
            val actualVersion = ClassVersion(version)
            options.minVersion?.let { min ->
                if (actualVersion < min) {
                    throw BytecodeVerificationException(
                        "Class '$name' version $actualVersion is below minimum required $min."
                    )
                }
            }
            options.maxVersion?.let { max ->
                if (actualVersion > max) {
                    throw BytecodeVerificationException(
                        "Class '$name' version $actualVersion exceeds maximum allowed $max."
                    )
                }
            }
        }
        super.visit(version, access, name, signature, superName, interfaces)
    }

    override fun visitNestHost(nestHost: String) {
        if (ClassAttribute.NestMate in options.allowedLegacyAttributes) {
            check(!nestHostVisited) { "visitNestHost can be called only once" }
            nestHostVisited = true
            InternalName(nestHost)
            downstream.visitNestHost(nestHost)
        } else {
            super.visitNestHost(nestHost)
        }
    }

    override fun visitNestMember(nestMember: String) {
        if (ClassAttribute.NestMate in options.allowedLegacyAttributes) {
            InternalName(nestMember)
            downstream.visitNestMember(nestMember)
        } else {
            super.visitNestMember(nestMember)
        }
    }

    override fun visitPermittedSubclass(permittedSubclass: String) {
        if (ClassAttribute.PermittedSubclasses in options.allowedLegacyAttributes) {
            InternalName(permittedSubclass)
            downstream.visitPermittedSubclass(permittedSubclass)
        } else {
            super.visitPermittedSubclass(permittedSubclass)
        }
    }

    override fun visitRecordComponent(
        name: String,
        descriptor: String,
        signature: String?,
    ): RecordComponentVisitor? =
        if (ClassAttribute.Record in options.allowedLegacyAttributes) {
            require(name.isNotEmpty()) { "Record component name must not be empty" }
            TypeDescriptor(descriptor)
            downstream.visitRecordComponent(name, descriptor, signature)
        } else {
            super.visitRecordComponent(name, descriptor, signature)
        }
}

private class HierarchySimpleVerifier(
    private val currentClass: Type,
    private val currentSuperClass: Type?,
    private val currentClassInterfaces: List<Type>,
    private val isInterfaceFlag: Boolean,
    private val hierarchy: ClassHierarchy,
) : SimpleVerifier(Opcodes.ASM9, currentClass, currentSuperClass, currentClassInterfaces, isInterfaceFlag) {
    override fun isInterface(type: Type): Boolean =
        when {
            type == currentClass -> isInterfaceFlag
            type.sort != Type.OBJECT -> false
            else -> hierarchy.resolve(InternalName(type.internalName))?.isInterface ?: false
        }

    override fun getSuperClass(type: Type): Type? =
        when {
            type == currentClass -> currentSuperClass
            type.sort == Type.ARRAY -> OBJECT_TYPE
            type.internalName == InternalName.Object.value -> null
            else -> resolveSuperType(InternalName(type.internalName))
        }

    private fun resolveSuperType(name: InternalName): Type? {
        val info = hierarchy.resolve(name)
        return if (info == null) {
            if (hierarchy.isLenient) OBJECT_TYPE else throw UnresolvedClassException(name)
        } else {
            info.superName?.let { Type.getObjectType(it.value) }
        }
    }

    override fun isAssignableFrom(
        type1: Type,
        type2: Type,
    ): Boolean =
        when {
            type1 == type2 -> {
                true
            }

            type2 == NULL_TYPE -> {
                isRefSort(type1)
            }

            type1 == NULL_TYPE || !isRefSort(type1) || !isRefSort(type2) -> {
                false
            }

            else -> {
                hierarchy.isSubtypeOf(
                    subType = InternalName.of(type2),
                    superType = InternalName.of(type1),
                )
            }
        }

    override fun isSubTypeOf(
        value: BasicValue,
        expected: BasicValue,
    ): Boolean {
        val rawValueType = value.type
        val rawExpectedType = expected.type
        return when {
            rawValueType == null || rawExpectedType == null -> rawValueType == null && rawExpectedType == null
            rawValueType == rawExpectedType -> true
            !isRefSort(rawExpectedType) -> false
            rawValueType == NULL_TYPE -> true
            else -> isRefSubTypeOf(rawValueType, rawExpectedType)
        }
    }

    private fun isRefSubTypeOf(
        rawValueType: Type,
        rawExpectedType: Type,
    ): Boolean {
        val (valueDims, valueType) = unwrapArrayType(rawValueType, unwrapPrimitiveToObject = true)
        val (expectedDims, expectedType) = unwrapArrayType(rawExpectedType, unwrapPrimitiveToObject = false)
        val normalizedValueType =
            when {
                expectedType == null -> null
                valueDims < expectedDims -> null
                valueDims > expectedDims -> OBJECT_TYPE
                else -> valueType
            }
        return expectedType != null &&
            normalizedValueType != null &&
            (isAssignableFrom(expectedType, normalizedValueType) || isInterface(expectedType))
    }

    override fun getClass(type: Type): Class<*> =
        throw UnsupportedOperationException(
            "HierarchySimpleVerifier does not load classes reflectively (requested '${type.className}')."
        )

    private fun unwrapArrayType(
        type: Type,
        unwrapPrimitiveToObject: Boolean,
    ): Pair<Int, Type?> {
        if (type.sort != Type.ARRAY) {
            return 0 to type
        }
        val dims = type.dimensions
        val elem = type.elementType
        return if (elem.sort == Type.OBJECT) {
            dims to elem
        } else if (unwrapPrimitiveToObject) {
            (dims - 1) to OBJECT_TYPE
        } else {
            dims to null
        }
    }

    private fun isRefSort(type: Type): Boolean = type.sort == Type.OBJECT || type.sort == Type.ARRAY

    private companion object {
        val OBJECT_TYPE: Type = Type.getObjectType(InternalName.Object.value)
    }
}

/** Verifies these JVM classfile bytes using [BytecodeVerifier.verify] with [options]. */
public fun ByteArray.verify(options: VerificationOptions = VerificationOptions.Default): ByteArray =
    BytecodeVerifier.verify(this, options)

/** Serializes and verifies this [ClassNode] using [BytecodeVerifier.verify] with [options]. */
public fun ClassNode.verify(options: VerificationOptions = VerificationOptions.Default): ByteArray =
    BytecodeVerifier.verify(this, options)

/** Runs multi-error verification on these JVM classfile bytes using [BytecodeVerifier.diagnose]. */
public fun ByteArray.diagnose(
    options: VerificationOptions = VerificationOptions.Default
): List<VerificationDiagnostic> = BytecodeVerifier.diagnose(this, options)

/** Runs multi-error verification on this [ClassNode] using [BytecodeVerifier.diagnose]. */
public fun ClassNode.diagnose(
    options: VerificationOptions = VerificationOptions.Default
): List<VerificationDiagnostic> = BytecodeVerifier.diagnose(this, options)
