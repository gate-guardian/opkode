@file:JvmName("ClassBuilders")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.InnerClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.annotation.AnnotationBuilder
import dev.gateguardian.opkode.core.annotation.emitAnnotation
import dev.gateguardian.opkode.core.annotation.emitTypeAnnotation
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import dev.gateguardian.opkode.core.hierarchy.ClassHeader
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.HierarchyClassWriter
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Structured class-definition DSL scope emitting declarations to an ASM [ClassVisitor].
 */
@BytecodeDsl
public class ClassBuilder internal constructor(
    public val cv: ClassVisitor,
    public val className: InternalName,
    public val classAccess: ClassAccess,
    public val superName: InternalName?,
) : TypeAnnotatableBuilder {
    /**
     * Records source file and optional debug stratum metadata (`visitSource`).
     */
    public fun sourceInfo(
        source: String?,
        debug: String? = null,
    ): Unit = cv.visitSource(source, debug)

    /**
     * Emits a class-level annotation (`visitAnnotation`).
     */
    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = cv.emitAnnotation(type, visible, block)

    /**
     * Emits a class-level type annotation (`visitTypeAnnotation`).
     */
    override fun typeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath?,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = cv.emitTypeAnnotation(typeRef, typePath, type, visible, block)

    /**
     * Records the enclosing class/method of a local or anonymous class (`visitOuterClass`).
     */
    public fun outerClass(
        owner: InternalName,
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ) {
        require((name == null) == (descriptor == null)) {
            "outerClass enclosing method name and descriptor must either both be null or both be non-null."
        }
        cv.visitOuterClass(owner.value, name, descriptor?.value)
    }

    /**
     * Declares a Java 11+ `NestHost` attribute on this class.
     */
    public fun nestHost(host: InternalName): Unit = cv.visitNestHost(host.value)

    /**
     * Declares a Java 11+ `NestHost` attribute using reified type [T].
     */
    public inline fun <reified T : Any> nestHost(): Unit = nestHost(InternalName.of<T>())

    /**
     * Declares a Java 11+ `NestMembers` entry on this class.
     */
    public fun nestMember(member: InternalName): Unit = cv.visitNestMember(member.value)

    /**
     * Declares a Java 11+ `NestMembers` entry using reified type [T].
     */
    public inline fun <reified T : Any> nestMember(): Unit = nestMember(InternalName.of<T>())

    /**
     * Declares a Java 17+ `PermittedSubclasses` entry for a `sealed` class or interface.
     */
    public fun permittedSubclass(subclass: InternalName): Unit = cv.visitPermittedSubclass(subclass.value)

    /**
     * Declares a Java 17+ `PermittedSubclasses` entry using reified type [T].
     */
    public inline fun <reified T : Any> permittedSubclass(): Unit = permittedSubclass(InternalName.of<T>())

    /**
     * Declares a Java 16+ `Record` component metadata entry with optional annotations.
     */
    @OptIn(ExperimentalContracts::class)
    public fun recordComponent(
        name: String,
        type: TypeDescriptor,
        signature: String? = null,
        block: RecordComponentBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        requireValidRecordComponentName(name)
        require(!type.isVoid) { "Record component '$name' cannot have void ('V') type." }
        val rcv = cv.visitRecordComponent(name, type.value, signature) ?: return
        RecordComponentBuilder(rcv).block()
        rcv.visitEnd()
    }

    /**
     * Declares a Java 16+ `Record` component metadata entry of reified type [T].
     */
    public inline fun <reified T> recordComponent(
        name: String,
        signature: String? = null,
        noinline block: RecordComponentBuilder.() -> Unit = {},
    ): Unit = recordComponent(name, TypeDescriptor.of<T>(), signature, block)

    /**
     * Records an `InnerClasses` attribute entry (`visitInnerClass`).
     */
    public fun innerClass(
        name: InternalName,
        outerName: InternalName? = null,
        innerName: String? = null,
        access: InnerClassAccess = InnerClassAccess.Public,
    ): Unit = cv.visitInnerClass(name.value, outerName?.value, innerName, access.raw)

    /**
     * Declares a field with optional compile-time `ConstantValue` initializer [value].
     */
    public fun field(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: String? = null,
    ): Unit = field(name, type, access, value, signature) {}

    /**
     * Declares a field of reified type [T] with optional compile-time `ConstantValue` initializer [value].
     */
    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: String? = null,
    ): Unit = field(name, TypeDescriptor.of<T>(), access, value, signature)

    /**
     * Declares a field with optional compile-time `ConstantValue` initializer [value] and annotations.
     */
    @OptIn(ExperimentalContracts::class)
    public fun field(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: String? = null,
        block: FieldBuilder.() -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(!type.isVoid) { "Field '$name' cannot have void ('V') type." }
        val normalizedValue = normalizeFieldValue(name, type, access, value)
        val fv = cv.visitField(access.raw, name, type.value, signature, normalizedValue) ?: return
        FieldBuilder(fv).block()
        fv.visitEnd()
    }

    /**
     * Declares a field of reified type [T] with optional compile-time `ConstantValue` initializer
     * [value] and annotations.
     */
    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: String? = null,
        noinline block: FieldBuilder.() -> Unit,
    ): Unit = field(name, TypeDescriptor.of<T>(), access, value, signature, block)

    /**
     * Declares and implements a concrete method using [MethodBuilder].
     */
    @OptIn(ExperimentalContracts::class)
    public fun method(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
        body: MethodBuilder.() -> Unit,
    ) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        val builder = beginMethod(name, descriptor, access, exceptions, signature) ?: return
        builder.body()
        builder.endCode()
    }

    /**
     * Declares an abstract method without a `Code` attribute.
     */
    public fun abstractMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public + MethodAccess.Abstract,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
    ): Unit = abstractMethod(name, descriptor, access, exceptions, signature) {}

    /**
     * Declares an abstract method without a `Code` attribute, configuring annotations or defaults.
     */
    @OptIn(ExperimentalContracts::class)
    public fun abstractMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public + MethodAccess.Abstract,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
        block: MethodHeaderBuilder.() -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(access.isAbstract) {
            "abstractMethod requires MethodAccess.Abstract (method '$name${descriptor.value}')."
        }
        val exceptionArray = exceptions.toInternalNameArray()
        val mv = cv.visitMethod(access.raw, name, descriptor.value, signature, exceptionArray) ?: return
        MethodHeaderBuilder(mv, descriptor).block()
        mv.visitEnd()
    }

    /**
     * Declares a `native` method without a `Code` attribute.
     */
    public fun nativeMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public + MethodAccess.Native,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
    ): Unit = nativeMethod(name, descriptor, access, exceptions, signature) {}

    /**
     * Declares a `native` method without a `Code` attribute, configuring annotations or parameters.
     */
    @OptIn(ExperimentalContracts::class)
    public fun nativeMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public + MethodAccess.Native,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
        block: MethodHeaderBuilder.() -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(access.isNative) {
            "nativeMethod requires MethodAccess.Native (method '$name${descriptor.value}')."
        }
        val exceptionArray = exceptions.toInternalNameArray()
        val mv = cv.visitMethod(access.raw, name, descriptor.value, signature, exceptionArray) ?: return
        MethodHeaderBuilder(mv, descriptor).block()
        mv.visitEnd()
    }

    /**
     * Declares and implements a constructor (`<init>`).
     */
    @OptIn(ExperimentalContracts::class)
    public fun constructor(
        descriptor: MethodDescriptor = MethodDescriptor.VoidNoArgs,
        access: MethodAccess = MethodAccess.Public,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
        body: MethodBuilder.() -> Unit,
    ) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        method("<init>", descriptor, access, exceptions, signature, body)
    }

    /**
     * Generates a no-argument constructor delegating directly to `super.<init>()V`.
     */
    public fun defaultConstructor(access: MethodAccess = MethodAccess.Public) {
        val parent = checkNotNull(superName) { "Cannot generate default constructor without a superclass." }
        constructor(MethodDescriptor.VoidNoArgs, access) {
            loadThis()
            invokeSpecial(parent, "<init>", MethodDescriptor.VoidNoArgs)
            returnVoid()
        }
    }

    /**
     * Declares and implements the static class initializer (`<clinit>`).
     */
    @OptIn(ExperimentalContracts::class)
    public fun clinit(body: MethodBuilder.() -> Unit) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        method("<clinit>", MethodDescriptor.VoidNoArgs, MethodAccess.Static, body = body)
    }

    private fun beginMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess,
        exceptions: List<InternalName>,
        signature: String?,
    ): MethodBuilder? {
        if (name == "<init>") {
            require(descriptor.returnType.isVoid) {
                "Constructor descriptor must return 'V', got '${descriptor.value}'."
            }
            require(!access.isStatic) {
                "Constructor '<init>${descriptor.value}' cannot be static."
            }
        }
        require(!access.isAbstract && !access.isNative) {
            "Use abstractMethod/nativeMethod for bodyless methods ('$name${descriptor.value}')."
        }
        val exceptionArray = exceptions.toInternalNameArray()
        val mv = cv.visitMethod(access.raw, name, descriptor.value, signature, exceptionArray) ?: return null
        return MethodBuilder(mv, className, access, name, descriptor)
    }

    private fun normalizeFieldValue(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess,
        value: Any?,
    ): Any? = normalizeFieldConstantValue(name, type, access, value)
}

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
    signature: String? = null,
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
    signature: String? = null,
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
 * Emits a class structure directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildClass(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    version: ClassVersion = ClassVersion.Java8,
    superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
    signature: String? = null,
    block: ClassBuilder.() -> Unit,
) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    visit(
        version.raw,
        access.raw,
        name.value,
        signature,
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
    signature: String? = null,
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
 * Normalizes and validates a `ConstantValue` field initializer against [type] and [access].
 */
private fun normalizeFieldConstantValue(
    name: String,
    type: TypeDescriptor,
    access: FieldAccess,
    value: Any?,
): Any? =
    value?.let {
        require(access.isStatic) {
            "Only static fields may carry a ConstantValue initializer (field '$name')."
        }
        normalizeFieldConstant(name, type, it)
    }

internal fun List<InternalName>.toInternalNameArray(): Array<String>? =
    if (isEmpty()) null else Array(size) { index -> this[index].value }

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
