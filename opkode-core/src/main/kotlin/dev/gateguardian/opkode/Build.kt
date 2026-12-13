@file:JvmName("Builders")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ModuleAccess
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Emits a class structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildClass(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    visit(
        version.raw,
        access.raw,
        name.value,
        signature?.value,
        superName?.value,
        interfaces.toInternalNameArray(),
    )
    ClassBuilder(this, name, access, superName).block()
    visitEnd()
}

/**
 * Emits a JVM interface structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildInterface(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess = (access + ClassAccess.Interface + ClassAccess.Abstract) - ClassAccess.Super
    buildClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Object,
        interfaces = interfaces,
        signature = signature,
        block = block,
    )
}

/**
 * Emits a JVM annotation interface (`@interface`) structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildAnnotation(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
    version: ClassVersion = ClassVersion.Java8,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess =
        (access + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation) - ClassAccess.Super
    buildClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Object,
        interfaces = listOf(InternalName.Annotation),
        block = block,
    )
}

/**
 * Emits a JVM `enum` class directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: EnumBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess = access + ClassAccess.Super + ClassAccess.Enum
    buildClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Enum,
        interfaces = interfaces,
        signature = signature,
    ) {
        val builder = EnumBuilder(this)
        builder.block()
        builder.finishEnum()
    }
}

/**
 * Emits a Java 16+ `record` class directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildRecord(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
    version: ClassVersion = ClassVersion.Java17,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: RecordBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    requireRecordClassVersion(version)
    val effectiveAccess = access + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record
    buildClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Record,
        interfaces = interfaces,
        signature = signature,
    ) {
        val builder = RecordBuilder(this)
        builder.block()
        builder.finishRecord()
    }
}

/**
 * Emits a Java 9+ `module-info` class directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildModule(
    name: String,
    access: ModuleAccess = ModuleAccess.None,
    version: String? = null,
    classVersion: ClassVersion = ClassVersion.Java9,
    block: ModuleBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(name.isNotEmpty()) { "Module name must not be empty." }
    require(classVersion.major >= ClassVersion.Java9.major) {
        "JPMS modules require classfile major version >= Java 9 (${ClassVersion.Java9.major}), " +
            "got ${classVersion.major}."
    }
    visit(classVersion.raw, ClassAccess.Module.raw, "module-info", null, null, null)
    val builder = ModuleBuilder(this, name, access, version)
    builder.block()
    builder.finishModule()
    visitEnd()
}

/**
 * Populates a concrete method on this [MethodVisitor] (such as an ASM `MethodNode` or visitor
 * obtained from `ClassVisitor.visitMethod`) using [MethodBuilder] and closes it automatically.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.buildMethod(
    owner: InternalName,
    access: MethodAccess,
    name: String,
    descriptor: MethodDescriptor,
    body: MethodBuilder.() -> Unit,
) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    val builder = MethodBuilder(this, owner, access, name, descriptor)
    builder.body()
    builder.endCode()
}

/**
 * Populates a [FieldVisitor] using [FieldBuilder] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun FieldVisitor.buildField(block: FieldBuilder.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    FieldBuilder(this).block()
    visitEnd()
}
