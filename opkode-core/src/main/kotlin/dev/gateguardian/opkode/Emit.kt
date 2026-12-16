@file:JvmName("Emitters")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ModuleAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.requireClassName
import org.objectweb.asm.Attribute
import org.objectweb.asm.ByteVector
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Emits a class structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitClass(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    name.requireClassName("Class name")
    superName?.requireClassName("Superclass name")
    require(signature == null || version >= ClassVersion.Java5) {
        "Generic signatures require classfile major version >= ${ClassVersion.Java5.major}, got ${version.major}"
    }
    val interfaceArray = interfaces.toInternalNameArray("Interface name")
    visit(
        version.raw,
        access.raw,
        name.value,
        signature?.value,
        superName?.value,
        interfaceArray,
    )
    ClassBuilder(this, name, version, access, superName).block()
    visitEnd()
}

/**
 * Emits a JVM interface structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitInterface(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val effectiveAccess = (access + ClassAccess.Interface + ClassAccess.Abstract) - ClassAccess.Super
    emitClass(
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
 * Emits a JVM annotation type (`@interface`) structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitAnnotation(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
    version: ClassVersion = ClassVersion.Java8,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(version >= ClassVersion.Java5) {
        "Annotation interfaces require classfile major version >= ${ClassVersion.Java5.major}, got ${version.major}"
    }
    val effectiveAccess =
        (access + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation) - ClassAccess.Super
    emitClass(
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
public fun ClassVisitor.emitEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    block: EnumBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(version >= ClassVersion.Java5) {
        "Enum classes require classfile major version >= ${ClassVersion.Java5.major}, got ${version.major}"
    }
    val effectiveAccess = access + ClassAccess.Super + ClassAccess.Enum
    emitClass(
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
public fun ClassVisitor.emitRecord(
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
    emitClass(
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
public fun ClassVisitor.emitModule(
    name: String,
    access: ModuleAccess = ModuleAccess.None,
    version: String? = null,
    classVersion: ClassVersion = ClassVersion.Java9,
    block: ModuleBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    require(name.isNotEmpty()) { "Module name must not be empty" }
    require(classVersion.major >= ClassVersion.Java9.major) {
        "JPMS modules require classfile major version >= Java 9 (${ClassVersion.Java9.major}), " +
            "got ${classVersion.major}"
    }
    visit(classVersion.raw, ClassAccess.Module.raw, "module-info", null, null, null)
    val builder = ModuleBuilder(this, name, access, version)
    builder.block()
    builder.finishModule()
    visitEnd()
}

/**
 * Populates an existing concrete [MethodVisitor] (such as an ASM `MethodNode` or a visitor returned
 * by `ClassVisitor.visitMethod`) using [MethodBuilder] and closes it automatically.
 *
 * When appending a brand-new method to a [org.objectweb.asm.ClassVisitor], prefer
 * `ClassVisitor.emitMethod`. When inserting instruction fragments into an ongoing [MethodVisitor],
 * prefer `MethodVisitor.emit`.
 */
@OptIn(ExperimentalContracts::class)
public fun MethodVisitor.emitCode(
    owner: InternalName,
    name: String,
    descriptor: MethodDescriptor,
    access: MethodAccess = MethodAccess.Public,
    body: MethodBuilder.() -> Unit,
) {
    contract { callsInPlace(body, InvocationKind.EXACTLY_ONCE) }
    owner.requireClassName("Method owner")
    val builder = MethodBuilder(this, owner, access, name, descriptor)
    builder.body()
    builder.endCode()
}

/**
 * Populates a [FieldVisitor] using [FieldBuilder] and closes it with `visitEnd()`.
 */
@OptIn(ExperimentalContracts::class)
public fun FieldVisitor.emitField(block: FieldBuilder.() -> Unit) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    FieldBuilder(this).block()
    visitEnd()
}

/**
 * Declares and implements a complete concrete method on this [ClassVisitor] using [MethodBuilder],
 * ideal for appending synthetic methods during streaming class transformations (e.g. inside
 * `visitEnd()`).
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitMethod(
    owner: InternalName,
    name: String,
    descriptor: MethodDescriptor,
    access: MethodAccess = MethodAccess.Public,
    exceptions: List<InternalName> = emptyList(),
    signature: JvmSignature? = null,
    body: MethodBuilder.() -> Unit,
) {
    contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
    owner.requireClassName("Method owner")
    requireConcreteMethod(name, descriptor, access)
    val exceptionArray = exceptions.toInternalNameArray("Method exception")
    val mv = visitMethod(access.raw, name, descriptor.value, signature?.value, exceptionArray) ?: return
    mv.emitCode(owner, name, descriptor, access, body)
}

/**
 * Declares a field with optional compile-time `ConstantValue` initializer [value] and annotations
 * directly on this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.emitField(
    name: String,
    type: TypeDescriptor,
    access: FieldAccess = FieldAccess.Private,
    value: Any? = null,
    signature: JvmSignature? = null,
    block: FieldBuilder.() -> Unit = {},
) {
    contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
    require(!type.isVoid) { "Field '$name' cannot have void ('V') type" }
    val normalizedValue = normalizeFieldConstantValue(name, type, access, value)
    val fv = visitField(access.raw, name, type.value, signature?.value, normalizedValue) ?: return
    fv.emitField(block)
}

/**
 * Declares a field of reified type [T] with optional compile-time `ConstantValue` initializer
 * [value] and annotations directly on this [ClassVisitor].
 */
public inline fun <reified T> ClassVisitor.emitField(
    name: String,
    access: FieldAccess = FieldAccess.Private,
    value: Any? = null,
    signature: JvmSignature? = null,
    noinline block: FieldBuilder.() -> Unit = {},
): Unit = emitField(name, TypeDescriptor.of<T>(), access, value, signature, block)

internal fun rawAttribute(
    name: String,
    data: ByteArray,
): Attribute {
    require(name.isNotEmpty()) { "Attribute name must not be empty" }
    return RawAttribute(name, data)
}

internal fun List<InternalName>.toInternalNameArray(context: String = "Class name"): Array<String>? =
    if (isEmpty()) null else Array(size) { index -> this[index].requireClassName(context).value }

private class RawAttribute(
    type: String,
    private val data: ByteArray,
) : Attribute(type) {
    override fun write(
        classWriter: ClassWriter,
        code: ByteArray?,
        codeLength: Int,
        maxStack: Int,
        maxLocals: Int,
    ): ByteVector = ByteVector(data.size).also { it.putByteArray(data, 0, data.size) }
}

private fun normalizeFieldConstantValue(
    name: String,
    type: TypeDescriptor,
    access: FieldAccess,
    value: Any?,
): Any? =
    value?.let {
        require(access.isStatic) {
            "Only static fields may carry a ConstantValue initializer (field '$name')"
        }
        normalizeFieldConstant(name, type, it)
    }

private fun requireConcreteMethod(
    name: String,
    descriptor: MethodDescriptor,
    access: MethodAccess,
) {
    if (name == "<init>") {
        require(descriptor.returnType.isVoid) {
            "Constructor descriptor must return 'V', got '${descriptor.value}'"
        }
        require(!access.isStatic) {
            "Constructor '<init>${descriptor.value}' cannot be static"
        }
    }
    require(!access.isAbstract && !access.isNative) {
        "Cannot emit a method body for abstract or native method '$name${descriptor.value}'"
    }
}

private fun normalizeFieldConstant(
    name: String,
    type: TypeDescriptor,
    value: Any,
): Any =
    when (type) {
        TypeDescriptor.Boolean -> (value as? Boolean)?.let { if (it) 1 else 0 }

        TypeDescriptor.Byte -> (value as? Byte)?.toInt()

        TypeDescriptor.Short -> (value as? Short)?.toInt()

        TypeDescriptor.Char -> (value as? Char)?.code

        TypeDescriptor.Int -> value as? Int

        TypeDescriptor.Long -> value as? Long

        TypeDescriptor.Float -> value as? Float

        TypeDescriptor.Double -> value as? Double

        TypeDescriptor.String -> value as? String

        else -> throw IllegalArgumentException(
            "Field '$name' of type '${type.value}' cannot have a ConstantValue attribute (JVMS §4.7.2).",
        )
    } ?: throw IllegalArgumentException(
        "ConstantValue of type '${value::class.java.name}' is incompatible with field '$name' of type '${type.value}'.",
    )

private fun requireRecordClassVersion(version: ClassVersion) {
    require(version.major >= ClassVersion.Java16.major) {
        "JVM records require classfile major version >= Java 16 (${ClassVersion.Java16.major}), got ${version.major}"
    }
}
