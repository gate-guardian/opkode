@file:Suppress("TooManyFunctions")

package dev.gateguardian.opkode.test

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.hierarchy.ClassHeader
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.core.hierarchy.UnresolvedClassException
import dev.gateguardian.opkode.core.hierarchy.cached
import dev.gateguardian.opkode.core.hierarchy.isAssignableFrom
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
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
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Thrown when ASM structural, frame, or data-flow bytecode verification fails.
 */
public class BytecodeVerificationException(
    message: String,
    cause: Throwable? = null,
) : AssertionError(message, cause)

/**
 * Non-reflective ASM bytecode verification utilities combining [CheckClassAdapter],
 * [HierarchyClassWriter] frame computation, and [ClassHierarchyResolver]-backed data-flow analysis.
 */
public object BytecodeVerifier {
    /**
     * Verifies [bytecode] by streaming it through [CheckClassAdapter] backed by a `COMPUTE_FRAMES`
     * [HierarchyClassWriter], followed by non-reflective data-flow verification.
     */
    public fun verifyBytecode(
        bytecode: ByteArray,
        resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
        lenientHierarchy: Boolean = false,
        checkDataFlow: Boolean = true,
    ): ByteArray = verifyInternal(bytecode, computeFrames = true, resolver, lenientHierarchy, checkDataFlow)

    /**
     * Verifies [bytecode] using classes visible to [loader].
     */
    public fun verifyBytecode(
        bytecode: ByteArray,
        loader: ClassLoader,
        checkDataFlow: Boolean = true,
    ): ByteArray =
        verifyBytecode(
            bytecode = bytecode,
            resolver = ClassHierarchyResolver.ofClassLoader(loader).cached(),
            lenientHierarchy = false,
            checkDataFlow = checkDataFlow,
        )

    /**
     * Verifies legacy pre-Java 6 [bytecode] (for example, classfiles containing `JSR`/`RET`)
     * using `COMPUTE_MAXS` instead of `COMPUTE_FRAMES`.
     */
    public fun verifyLegacyBytecode(
        bytecode: ByteArray,
        resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
        lenientHierarchy: Boolean = false,
        checkDataFlow: Boolean = true,
    ): ByteArray = verifyInternal(bytecode, computeFrames = false, resolver, lenientHierarchy, checkDataFlow)

    /**
     * Verifies legacy pre-Java 6 [bytecode] using classes visible to [loader].
     */
    public fun verifyLegacyBytecode(
        bytecode: ByteArray,
        loader: ClassLoader,
        checkDataFlow: Boolean = true,
    ): ByteArray =
        verifyLegacyBytecode(
            bytecode = bytecode,
            resolver = ClassHierarchyResolver.ofClassLoader(loader).cached(),
            lenientHierarchy = false,
            checkDataFlow = checkDataFlow,
        )

    /**
     * Serializes and verifies a [ClassNode] using [CheckClassAdapter], optional frame recomputation,
     * and non-reflective data-flow verification.
     */
    public fun verifyClassNode(
        classNode: ClassNode,
        computeFrames: Boolean = true,
        resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
        lenientHierarchy: Boolean = false,
        checkDataFlow: Boolean = true,
    ): ByteArray {
        val selfHeader =
            ClassHeader(
                name = InternalName(classNode.name),
                access = ClassAccess(classNode.access),
                superName = classNode.superName?.let(::InternalName),
                interfaces = classNode.interfaces.orEmpty().map(::InternalName),
            )
        val effectiveResolver = withSelfHeader(selfHeader, resolver)
        val writer = createWriter(computeFrames, effectiveResolver, lenientHierarchy)
        runStructuralCheck("ClassNode") {
            classNode.accept(CheckClassAdapter(writer, checkDataFlow))
        }
        val output = writer.toByteArray()
        if (checkDataFlow) {
            runDataFlowVerify(output, effectiveResolver, lenientHierarchy)
        }
        return output
    }

    /**
     * Serializes and verifies a [ClassNode] using classes visible to [loader].
     */
    public fun verifyClassNode(
        classNode: ClassNode,
        computeFrames: Boolean = true,
        loader: ClassLoader,
        checkDataFlow: Boolean = true,
    ): ByteArray =
        verifyClassNode(
            classNode = classNode,
            computeFrames = computeFrames,
            resolver = ClassHierarchyResolver.ofClassLoader(loader).cached(),
            lenientHierarchy = false,
            checkDataFlow = checkDataFlow,
        )

    private fun verifyInternal(
        bytecode: ByteArray,
        computeFrames: Boolean,
        resolver: ClassHierarchyResolver,
        lenientHierarchy: Boolean,
        checkDataFlow: Boolean,
    ): ByteArray {
        val selfHeader = ClassHeader.fromBytes(bytecode)
        val effectiveResolver = withSelfHeader(selfHeader, resolver)
        val writer = createWriter(computeFrames, effectiveResolver, lenientHierarchy)
        runStructuralCheck("Bytecode") {
            ClassReader(bytecode).accept(CheckClassAdapter(writer, checkDataFlow), 0)
        }
        val output = writer.toByteArray()
        if (checkDataFlow) {
            runDataFlowVerify(output, effectiveResolver, lenientHierarchy)
        }
        return output
    }

    private fun withSelfHeader(
        selfHeader: ClassHeader,
        delegate: ClassHierarchyResolver,
    ): ClassHierarchyResolver =
        ClassHierarchyResolver { target ->
            if (target == selfHeader.name) selfHeader else delegate.resolve(target)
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
        } catch (ex: UnresolvedClassException) {
            throw BytecodeVerificationException(ex.message ?: "$subject hierarchy resolution failed.", ex)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runDataFlowVerify(
        bytecode: ByteArray,
        resolver: ClassHierarchyResolver,
        lenientHierarchy: Boolean,
    ) {
        val cn = ClassNode()
        runStructuralCheck("Bytecode") {
            ClassReader(bytecode).accept(CheckClassAdapter(cn, false), ClassReader.SKIP_DEBUG)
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
                    resolver = resolver,
                    lenient = lenientHierarchy,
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
        resolver: ClassHierarchyResolver,
        lenientHierarchy: Boolean,
    ): ClassWriter {
        val flags = if (computeFrames) ClassWriter.COMPUTE_FRAMES else ClassWriter.COMPUTE_MAXS
        return HierarchyClassWriter(flags = flags, resolver = resolver, lenient = lenientHierarchy)
    }
}

private class HierarchySimpleVerifier(
    private val currentClass: Type,
    private val currentSuperClass: Type?,
    private val currentClassInterfaces: List<Type>,
    private val isInterfaceFlag: Boolean,
    private val resolver: ClassHierarchyResolver,
    private val lenient: Boolean,
) : SimpleVerifier(Opcodes.ASM9, currentClass, currentSuperClass, currentClassInterfaces, isInterfaceFlag) {
    override fun isInterface(type: Type): Boolean =
        when {
            type == currentClass -> isInterfaceFlag
            type.sort != Type.OBJECT -> false
            else -> resolver.resolve(InternalName(type.internalName))?.isInterface ?: false
        }

    override fun getSuperClass(type: Type): Type? =
        when {
            type == currentClass -> currentSuperClass
            type.sort == Type.ARRAY -> OBJECT_TYPE
            type.internalName == InternalName.Object.value -> null
            else -> resolveSuperType(InternalName(type.internalName))
        }

    private fun resolveSuperType(name: InternalName): Type? {
        val header = resolver.resolve(name)
        return if (header == null) {
            if (lenient) OBJECT_TYPE else throw UnresolvedClassException(name)
        } else {
            header.superName?.let { Type.getObjectType(it.value) }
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
                resolver.isAssignableFrom(
                    target = InternalName.of(type1),
                    candidate = InternalName.of(type2),
                    lenient = lenient,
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
            "HierarchySimpleVerifier does not load classes reflectively (requested '${type.className}').",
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

/**
 * Verifies these JVM classfile bytes using [BytecodeVerifier.verifyBytecode].
 */
public fun ByteArray.verifyBytecode(
    resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
    lenientHierarchy: Boolean = false,
    checkDataFlow: Boolean = true,
): ByteArray = BytecodeVerifier.verifyBytecode(this, resolver, lenientHierarchy, checkDataFlow)

/**
 * Verifies these JVM classfile bytes using classes visible to [loader].
 */
public fun ByteArray.verifyBytecode(
    loader: ClassLoader,
    checkDataFlow: Boolean = true,
): ByteArray = BytecodeVerifier.verifyBytecode(this, loader, checkDataFlow)

/**
 * Verifies these legacy pre-Java 6 classfile bytes using [BytecodeVerifier.verifyLegacyBytecode].
 */
public fun ByteArray.verifyLegacyBytecode(
    resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
    lenientHierarchy: Boolean = false,
    checkDataFlow: Boolean = true,
): ByteArray = BytecodeVerifier.verifyLegacyBytecode(this, resolver, lenientHierarchy, checkDataFlow)

/**
 * Verifies these legacy pre-Java 6 classfile bytes using classes visible to [loader].
 */
public fun ByteArray.verifyLegacyBytecode(
    loader: ClassLoader,
    checkDataFlow: Boolean = true,
): ByteArray = BytecodeVerifier.verifyLegacyBytecode(this, loader, checkDataFlow)

/**
 * Serializes and verifies this [ClassNode] using [BytecodeVerifier.verifyClassNode].
 */
public fun ClassNode.verifyBytecode(
    computeFrames: Boolean = true,
    resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
    lenientHierarchy: Boolean = false,
    checkDataFlow: Boolean = true,
): ByteArray = BytecodeVerifier.verifyClassNode(this, computeFrames, resolver, lenientHierarchy, checkDataFlow)

/**
 * Serializes and verifies this [ClassNode] using classes visible to [loader].
 */
public fun ClassNode.verifyBytecode(
    computeFrames: Boolean = true,
    loader: ClassLoader,
    checkDataFlow: Boolean = true,
): ByteArray = BytecodeVerifier.verifyClassNode(this, computeFrames, loader, checkDataFlow)
