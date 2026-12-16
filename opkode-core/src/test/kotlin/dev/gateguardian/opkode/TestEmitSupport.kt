@file:Suppress("MatchingDeclarationName")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.ModuleAccess
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter

internal enum class TestFrameMode(
    val asmFlags: Int,
) {
    ComputeFrames(ClassWriter.COMPUTE_FRAMES),
    ComputeMaxs(ClassWriter.COMPUTE_MAXS),
    Manual(0),
}

// `ComputeFrames` delegates to the public `build*` entry points (HierarchyClassWriter-backed);
// the other modes exercise raw `ClassWriter` + `emit*` paths the public API intentionally
// does not expose.
private inline fun writeTestClass(
    frameMode: TestFrameMode,
    block: ClassVisitor.() -> Unit,
): ByteArray = ClassWriter(frameMode.asmFlags).apply(block).toByteArray()

internal fun emitClass(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    frameMode: TestFrameMode = TestFrameMode.ComputeFrames,
    hierarchy: ClassHierarchy? = null,
    block: ClassBuilder.() -> Unit,
): ByteArray =
    if (frameMode == TestFrameMode.ComputeFrames) {
        buildClass(name, access, version, superName, interfaces, signature, hierarchy ?: ClassHierarchy.Default, block)
    } else {
        writeTestClass(frameMode) {
            emitClass(name, access, version, superName, interfaces, signature, block)
        }
    }

internal fun emitInterface(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    frameMode: TestFrameMode = TestFrameMode.ComputeFrames,
    hierarchy: ClassHierarchy? = null,
    block: ClassBuilder.() -> Unit,
): ByteArray =
    if (frameMode == TestFrameMode.ComputeFrames) {
        buildInterface(name, access, version, interfaces, signature, hierarchy ?: ClassHierarchy.Default, block)
    } else {
        writeTestClass(frameMode) {
            emitInterface(name, access, version, interfaces, signature, block)
        }
    }

internal fun emitAnnotation(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
    version: ClassVersion = ClassVersion.Java8,
    frameMode: TestFrameMode = TestFrameMode.ComputeFrames,
    hierarchy: ClassHierarchy? = null,
    block: ClassBuilder.() -> Unit,
): ByteArray =
    if (frameMode == TestFrameMode.ComputeFrames) {
        buildAnnotation(name, access, version, hierarchy ?: ClassHierarchy.Default, block)
    } else {
        writeTestClass(frameMode) {
            emitAnnotation(name, access, version, block)
        }
    }

internal fun emitEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    frameMode: TestFrameMode = TestFrameMode.ComputeFrames,
    hierarchy: ClassHierarchy? = null,
    block: EnumBuilder.() -> Unit,
): ByteArray =
    if (frameMode == TestFrameMode.ComputeFrames) {
        buildEnum(name, access, version, interfaces, signature, hierarchy ?: ClassHierarchy.Default, block)
    } else {
        writeTestClass(frameMode) {
            emitEnum(name, access, version, interfaces, signature, block)
        }
    }

internal fun emitRecord(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
    version: ClassVersion = ClassVersion.Java17,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    frameMode: TestFrameMode = TestFrameMode.ComputeFrames,
    hierarchy: ClassHierarchy? = null,
    block: RecordBuilder.() -> Unit,
): ByteArray =
    if (frameMode == TestFrameMode.ComputeFrames) {
        buildRecord(name, access, version, interfaces, signature, hierarchy ?: ClassHierarchy.Default, block)
    } else {
        writeTestClass(frameMode) {
            emitRecord(name, access, version, interfaces, signature, block)
        }
    }

internal fun emitModule(
    name: String,
    access: ModuleAccess = ModuleAccess.None,
    version: String? = null,
    classVersion: ClassVersion = ClassVersion.Java9,
    block: ModuleBuilder.() -> Unit,
): ByteArray = buildModule(name, access, version, classVersion, block)
