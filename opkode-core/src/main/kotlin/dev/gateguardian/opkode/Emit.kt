@file:JvmName("Emitters")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHeader
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.ModuleAccess
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Generates JVM classfile bytes using [HierarchyClassWriter] configured by [options].
 */
@OptIn(ExperimentalContracts::class)
public fun emitClass(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    options: ClassWriteOptions = ClassWriteOptions.Default,
    block: ClassBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val selfHeader = ClassHeader(name = name, access = access, superName = superName, interfaces = interfaces)
    val effectiveResolver =
        ClassHierarchyResolver { target ->
            if (target == name) selfHeader else options.resolver.resolve(target)
        }
    val writer =
        HierarchyClassWriter(
            flags = options.flags,
            resolver = effectiveResolver,
            lenient = options.lenientHierarchy,
        )
    writer.buildClass(
        name = name,
        access = access,
        version = version,
        superName = superName,
        interfaces = interfaces,
        signature = signature,
        block = block,
    )
    return writer.toByteArray()
}

/**
 * Generates JVM interface classfile bytes (`ACC_INTERFACE` + `ACC_ABSTRACT`, without `ACC_SUPER`).
 */
@OptIn(ExperimentalContracts::class)
public fun emitInterface(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    options: ClassWriteOptions = ClassWriteOptions.Default,
    block: ClassBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess = (access + ClassAccess.Interface + ClassAccess.Abstract) - ClassAccess.Super
    return emitClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Object,
        interfaces = interfaces,
        signature = signature,
        options = options,
        block = block,
    )
}

/**
 * Generates JVM annotation interface (`@interface`) classfile bytes extending
 * `java.lang.annotation.Annotation`.
 */
@OptIn(ExperimentalContracts::class)
public fun emitAnnotation(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
    version: ClassVersion = ClassVersion.Java8,
    options: ClassWriteOptions = ClassWriteOptions.Default,
    block: ClassBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess =
        (access + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation) - ClassAccess.Super
    return emitClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Object,
        interfaces = listOf(InternalName.Annotation),
        options = options,
        block = block,
    )
}

/**
 * Generates JVM `enum` classfile bytes using [EnumBuilder] configured by [options].
 */
@OptIn(ExperimentalContracts::class)
public fun emitEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    options: ClassWriteOptions = ClassWriteOptions.Default,
    block: EnumBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess = access + ClassAccess.Super + ClassAccess.Enum
    return emitClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Enum,
        interfaces = interfaces,
        signature = signature,
        options = options,
    ) {
        val builder = EnumBuilder(this)
        builder.block()
        builder.finishEnum()
    }
}

/**
 * Generates Java 16+ `record` classfile bytes using [RecordBuilder] configured by [options].
 */
@OptIn(ExperimentalContracts::class)
public fun emitRecord(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
    version: ClassVersion = ClassVersion.Java17,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    options: ClassWriteOptions = ClassWriteOptions.Default,
    block: RecordBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    requireRecordClassVersion(version)
    val effectiveAccess = access + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record
    return emitClass(
        name = name,
        access = effectiveAccess,
        version = version,
        superName = InternalName.Record,
        interfaces = interfaces,
        signature = signature,
        options = options,
    ) {
        val builder = RecordBuilder(this)
        builder.block()
        builder.finishRecord()
    }
}

/**
 * Generates a Java 9+ `module-info.class` byte array using [ModuleBuilder].
 */
@OptIn(ExperimentalContracts::class)
public fun emitModule(
    name: String,
    access: ModuleAccess = ModuleAccess.None,
    version: String? = null,
    classVersion: ClassVersion = ClassVersion.Java9,
    options: ClassWriteOptions = ClassWriteOptions.Default,
    block: ModuleBuilder.() -> Unit,
): ByteArray {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val writer =
        HierarchyClassWriter(
            flags = options.flags,
            resolver = options.resolver,
            lenient = options.lenientHierarchy,
        )
    writer.buildModule(
        name = name,
        access = access,
        version = version,
        classVersion = classVersion,
        block = block,
    )
    return writer.toByteArray()
}

internal fun requireRecordClassVersion(version: ClassVersion) {
    require(version.major >= ClassVersion.Java16.major) {
        "JVM records require classfile major version >= Java 16 (${ClassVersion.Java16.major}), got ${version.major}."
    }
}
