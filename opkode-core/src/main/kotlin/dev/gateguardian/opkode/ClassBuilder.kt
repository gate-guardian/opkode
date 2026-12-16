@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InnerClassAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.requireClassName
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.TypePath
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Shared class-level declaration scope for [ClassBuilder], [EnumBuilder], and [RecordBuilder],
 * providing annotations, type annotations, source metadata, enclosing class, nest, and inner-class
 * declarations on an ASM [ClassVisitor].
 */
@BytecodeDsl
public sealed class ClassDeclarationBuilder protected constructor(
    public val cv: ClassVisitor,
    public val className: InternalName,
    public val version: ClassVersion,
) : AnnotatableBuilder {
    init {
        className.requireClassName("Class name")
    }

    /**
     * [TypeDescriptor] of the class currently being declared (`L<className>;`).
     */
    public val classType: TypeDescriptor
        get() = className.toTypeDescriptor()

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
        type: InternalName,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = cv.annotate(type, visible, block)

    /**
     * Emits a class-level type annotation (`visitTypeAnnotation`).
     */
    public fun typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        type: InternalName,
        visible: Boolean = true,
        block: AnnotationBuilder.() -> Unit = {},
    ): Unit = cv.emitTypeAnnotation(target, path, type, visible, block)

    /**
     * Emits a reified class-level type annotation of annotation class [A].
     */
    public inline fun <reified A : Annotation> typeAnnotation(
        target: AnnotationTarget,
        path: TypePath? = null,
        visible: Boolean = true,
        noinline block: AnnotationBuilder.() -> Unit = {},
    ): Unit = typeAnnotation(target, path, InternalName.of<A>(), visible, block)

    /**
     * Emits a custom class-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
     */
    public fun attribute(
        name: String,
        data: ByteArray,
    ): Unit = cv.visitAttribute(rawAttribute(name, data))

    /**
     * Records the enclosing class/method of a local or anonymous class (`visitOuterClass`).
     */
    public fun outerClass(
        owner: InternalName,
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ) {
        owner.requireClassName("Outer class owner")
        require((name == null) == (descriptor == null)) {
            "outerClass enclosing method name and descriptor must either both be null or both be non-null"
        }
        cv.visitOuterClass(owner.value, name, descriptor?.value)
    }

    /**
     * Declares a Java 11+ `NestHost` attribute on this class.
     */
    public fun nestHost(host: InternalName): Unit =
        cv.visitNestHost(
            host.requireClassName("Nest host").also { requireVersion(ClassVersion.Java11, "NestHost") }.value,
        )

    /**
     * Declares a Java 11+ `NestHost` attribute using reified type [T].
     */
    public inline fun <reified T : Any> nestHost(): Unit = nestHost(InternalName.of<T>())

    /**
     * Declares a Java 11+ `NestMembers` entry on this class.
     */
    public fun nestMember(member: InternalName): Unit =
        cv.visitNestMember(
            member.requireClassName("Nest member").also { requireVersion(ClassVersion.Java11, "NestMembers") }.value,
        )

    /**
     * Declares a Java 11+ `NestMembers` entry using reified type [T].
     */
    public inline fun <reified T : Any> nestMember(): Unit = nestMember(InternalName.of<T>())

    /**
     * Records an `InnerClasses` attribute entry (`visitInnerClass`).
     */
    public fun innerClass(
        name: InternalName,
        outerName: InternalName? = null,
        innerName: String? = null,
        access: InnerClassAccess = InnerClassAccess.Public,
    ): Unit =
        cv.visitInnerClass(
            name.requireClassName("Inner class name").value,
            outerName?.requireClassName("Inner class outer name")?.value,
            innerName,
            access.raw,
        )

    internal fun requireVersion(
        minimum: ClassVersion,
        feature: String,
    ) {
        require(version >= minimum) {
            "$feature requires classfile major version >= ${minimum.major}, got ${version.major}"
        }
    }
}

/**
 * Structured class-definition DSL scope emitting declarations to an ASM [ClassVisitor].
 */
@BytecodeDsl
public class ClassBuilder internal constructor(
    cv: ClassVisitor,
    className: InternalName,
    version: ClassVersion,
    public val classAccess: ClassAccess,
    public val superName: InternalName?,
) : ClassDeclarationBuilder(cv, className, version) {
    init {
        superName?.requireClassName("Superclass name")
    }

    /**
     * Declares a Java 15+ `PermittedSubclasses` entry for a `sealed` class or interface.
     */
    public fun permittedSubclass(subclass: InternalName) {
        requireVersion(ClassVersion.Java15, "PermittedSubclasses")
        cv.visitPermittedSubclass(subclass.requireClassName("Permitted subclass").value)
    }

    /**
     * Declares a Java 15+ `PermittedSubclasses` entry using reified type [T].
     */
    public inline fun <reified T : Any> permittedSubclass(): Unit = permittedSubclass(InternalName.of<T>())

    /**
     * Declares a raw Java 16+ `Record` component metadata entry with optional annotations.
     * For full component declaration with backing field synthesis use `RecordBuilder.component`.
     */
    @OptIn(ExperimentalContracts::class)
    public fun recordComponent(
        name: String,
        type: TypeDescriptor,
        signature: JvmSignature? = null,
        block: RecordComponentBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        requireVersion(ClassVersion.Java16, "Record components")
        requireValidRecordComponentName(name)
        require(!type.isVoid) { "Record component '$name' cannot have void ('V') type" }
        val rcv = cv.visitRecordComponent(name, type.value, signature?.value) ?: return
        RecordComponentBuilder(rcv).block()
        rcv.visitEnd()
    }

    /**
     * Declares a Java 16+ `Record` component metadata entry of reified type [T].
     */
    public inline fun <reified T> recordComponent(
        name: String,
        signature: JvmSignature? = null,
        noinline block: RecordComponentBuilder.() -> Unit = {},
    ): Unit = recordComponent(name, TypeDescriptor.of<T>(), signature, block)

    /**
     * Declares a field with optional compile-time `ConstantValue` initializer [value] and annotations.
     */
    @OptIn(ExperimentalContracts::class)
    public fun field(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: JvmSignature? = null,
        block: FieldBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        // JVMS 4.5: interface fields are implicitly `public static final`; normalize rather
        // than fail so `field { }` reads identically in both class and interface scopes.
        val effectiveAccess =
            if (classAccess.isInterface) {
                access - FieldAccess.Private - FieldAccess.Protected +
                    FieldAccess.Public + FieldAccess.Static + FieldAccess.Final
            } else {
                access
            }
        cv.emitField(name, type, effectiveAccess, value, signature, block)
    }

    /**
     * Declares a field of reified type [T] with optional compile-time `ConstantValue` initializer
     * [value] and annotations.
     */
    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: JvmSignature? = null,
        noinline block: FieldBuilder.() -> Unit = {},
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
        signature: JvmSignature? = null,
        body: MethodBuilder.() -> Unit,
    ) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        cv.emitMethod(className, name, descriptor, access, exceptions, signature, body)
    }

    /**
     * Declares an abstract method without a `Code` attribute, configuring annotations or defaults.
     */
    @OptIn(ExperimentalContracts::class)
    public fun abstractMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public + MethodAccess.Abstract,
        exceptions: List<InternalName> = emptyList(),
        signature: JvmSignature? = null,
        block: MethodHeaderBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(access.isAbstract) {
            "abstractMethod requires MethodAccess.Abstract (method '$name${descriptor.value}')"
        }
        val exceptionArray = exceptions.toInternalNameArray("Method exception")
        val mv = cv.visitMethod(access.raw, name, descriptor.value, signature?.value, exceptionArray) ?: return
        MethodHeaderBuilder(mv, descriptor).block()
        mv.visitEnd()
    }

    /**
     * Declares a `native` method without a `Code` attribute, configuring annotations or parameters.
     */
    @OptIn(ExperimentalContracts::class)
    public fun nativeMethod(
        name: String,
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public + MethodAccess.Native,
        exceptions: List<InternalName> = emptyList(),
        signature: JvmSignature? = null,
        block: MethodHeaderBuilder.() -> Unit = {},
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        require(access.isNative) {
            "nativeMethod requires MethodAccess.Native (method '$name${descriptor.value}')"
        }
        val exceptionArray = exceptions.toInternalNameArray("Method exception")
        val mv = cv.visitMethod(access.raw, name, descriptor.value, signature?.value, exceptionArray) ?: return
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
        signature: JvmSignature? = null,
        body: MethodBuilder.() -> Unit,
    ) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        method("<init>", descriptor, access, exceptions, signature, body)
    }

    /**
     * Generates a no-argument constructor delegating directly to `super.<init>()V`.
     */
    public fun defaultConstructor(access: MethodAccess = MethodAccess.Public) {
        val parent = checkNotNull(superName) { "Cannot generate default constructor without a superclass" }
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
}
