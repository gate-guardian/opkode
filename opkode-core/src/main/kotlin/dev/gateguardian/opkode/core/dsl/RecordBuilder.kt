@file:JvmName("RecordBuilders")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.InnerClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.annotation.AnnotationBuilder
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dynamic.BootstrapMethods
import dev.gateguardian.opkode.core.dynamic.Handles
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Immutable descriptor of a Java 16+ record component declared inside [RecordBuilder].
 */
public class RecordComponent(
    public val name: String,
    public val type: TypeDescriptor,
    public val signature: String? = null,
) {
    init {
        requireValidRecordComponentName(name)
        require(!type.isVoid) { "Record component '$name' cannot have void ('V') type." }
    }

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is RecordComponent &&
                    name == other.name &&
                    type == other.type &&
                    signature == other.signature
            )

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + type.hashCode()
        result = 31 * result + (signature?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String = "RecordComponent(name='$name', type=${type.value}, signature=$signature)"
}

/**
 * DSL scope for generating Java 16+ `record` classes, automatically synthesizing the canonical
 * constructor, component accessors, and `ObjectMethods.bootstrap`-backed `equals`, `hashCode`,
 * and `toString` implementations when not explicitly overridden.
 */
@BytecodeDsl
public class RecordBuilder internal constructor(
    public val classBuilder: ClassBuilder,
) : TypeAnnotatableBuilder {
    private val components = ArrayList<RecordComponent>()
    private val declaredMethods = HashSet<MethodSignature>()

    public val className: InternalName
        get() = classBuilder.className

    public fun sourceInfo(
        source: String?,
        debug: String? = null,
    ): Unit = classBuilder.sourceInfo(source, debug)

    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = classBuilder.annotation(type, visible, block)

    override fun typeAnnotation(
        typeRef: TypeReference,
        typePath: TypePath?,
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = classBuilder.typeAnnotation(typeRef, typePath, type, visible, block)

    public fun outerClass(
        owner: InternalName,
        name: String? = null,
        descriptor: MethodDescriptor? = null,
    ): Unit = classBuilder.outerClass(owner, name, descriptor)

    public fun nestHost(host: InternalName): Unit = classBuilder.nestHost(host)

    public inline fun <reified T : Any> nestHost(): Unit = nestHost(InternalName.of<T>())

    public fun nestMember(member: InternalName): Unit = classBuilder.nestMember(member)

    public inline fun <reified T : Any> nestMember(): Unit = nestMember(InternalName.of<T>())

    public fun innerClass(
        name: InternalName,
        outerName: InternalName? = null,
        innerName: String? = null,
        access: InnerClassAccess = InnerClassAccess.Public,
    ): Unit = classBuilder.innerClass(name, outerName, innerName, access)

    /**
     * Declares a record component together with its backing `private final` field.
     */
    @OptIn(ExperimentalContracts::class)
    public fun component(
        name: String,
        type: TypeDescriptor,
        signature: String? = null,
        block: RecordComponentBuilder.() -> Unit = {},
    ): RecordComponent {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        val component = RecordComponent(name, type, signature)
        registerComponent(component)
        classBuilder.recordComponent(name, type, signature, block)
        classBuilder.field(name, type, FieldAccess.Private + FieldAccess.Final, signature = signature)
        return component
    }

    /**
     * Declares a record component of reified type [T] together with its backing `private final` field.
     */
    public inline fun <reified T> component(
        name: String,
        signature: String? = null,
        noinline block: RecordComponentBuilder.() -> Unit = {},
    ): RecordComponent = component(name, TypeDescriptor.of<T>(), signature, block)

    public fun field(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess = FieldAccess.Private + FieldAccess.Static + FieldAccess.Final,
        value: Any? = null,
        signature: String? = null,
    ): Unit = classBuilder.field(name, type, access, value, signature)

    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private + FieldAccess.Static + FieldAccess.Final,
        value: Any? = null,
        signature: String? = null,
    ): Unit = field(name, TypeDescriptor.of<T>(), access, value, signature)

    @OptIn(ExperimentalContracts::class)
    public fun field(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess = FieldAccess.Private + FieldAccess.Static + FieldAccess.Final,
        value: Any? = null,
        signature: String? = null,
        block: FieldBuilder.() -> Unit,
    ) {
        contract { callsInPlace(block, InvocationKind.AT_MOST_ONCE) }
        classBuilder.field(name, type, access, value, signature, block)
    }

    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private + FieldAccess.Static + FieldAccess.Final,
        value: Any? = null,
        signature: String? = null,
        noinline block: FieldBuilder.() -> Unit,
    ): Unit = field(name, TypeDescriptor.of<T>(), access, value, signature, block)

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
        recordDeclaredMethod(name, descriptor)
        classBuilder.method(name, descriptor, access, exceptions, signature, body)
    }

    @OptIn(ExperimentalContracts::class)
    public fun constructor(
        descriptor: MethodDescriptor,
        access: MethodAccess = MethodAccess.Public,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
        body: MethodBuilder.() -> Unit,
    ) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        recordDeclaredMethod("<init>", descriptor)
        classBuilder.constructor(descriptor, access, exceptions, signature, body)
    }

    @OptIn(ExperimentalContracts::class)
    public fun clinit(body: MethodBuilder.() -> Unit) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        recordDeclaredMethod("<clinit>", MethodDescriptor.VoidNoArgs)
        classBuilder.clinit(body)
    }

    private fun registerComponent(component: RecordComponent) {
        require(components.none { it.name == component.name }) {
            "Duplicate record component '${component.name}' in '${className.value}'."
        }
        components.add(component)
    }

    private fun recordDeclaredMethod(
        name: String,
        descriptor: MethodDescriptor,
    ) {
        declaredMethods.add(MethodSignature(name, descriptor))
    }

    internal fun finishRecord() {
        synthesizeCanonicalConstructor()
        synthesizeComponentAccessors()
        synthesizeObjectMethods()
    }

    private fun synthesizeCanonicalConstructor() {
        val recordComponents = components
        val ctorDescriptor = MethodDescriptor.of(TypeDescriptor.Void, recordComponents.map { it.type })
        if (MethodSignature("<init>", ctorDescriptor) in declaredMethods) {
            return
        }
        val ownerName = className
        classBuilder.constructor(ctorDescriptor) {
            for (component in recordComponents) {
                parameterInfo(component.name)
            }
            loadThis()
            invokeSpecial(InternalName.Record, "<init>", MethodDescriptor.VoidNoArgs)
            for (index in recordComponents.indices) {
                val component = recordComponents[index]
                loadThis()
                loadParameter(index)
                putField(ownerName, component.name, component.type)
            }
            returnVoid()
        }
    }

    private fun synthesizeComponentAccessors() {
        val ownerName = className
        for (component in components) {
            val accessorDescriptor = MethodDescriptor.of(component.type)
            if (MethodSignature(component.name, accessorDescriptor) !in declaredMethods) {
                classBuilder.method(component.name, accessorDescriptor) {
                    loadThis()
                    getField(ownerName, component.name, component.type)
                    returnValue(component.type)
                }
            }
        }
    }

    private fun synthesizeObjectMethods() {
        val componentNames = components.joinToString(";") { it.name }
        val getterHandles = components.map { Handles.getField(className, it.name, it.type) }
        val bootstrapArgs =
            buildList {
                add(className.toAsmType())
                add(componentNames)
                addAll(getterHandles)
            }
        val selfType = className.toTypeDescriptor()
        synthesizeEquals(selfType, bootstrapArgs)
        synthesizeHashCode(selfType, bootstrapArgs)
        synthesizeToString(selfType, bootstrapArgs)
    }

    private fun synthesizeEquals(
        selfType: TypeDescriptor,
        bootstrapArgs: List<Any>,
    ) {
        val descriptor = MethodDescriptor.of(TypeDescriptor.Boolean, TypeDescriptor.Object)
        if (MethodSignature("equals", descriptor) in declaredMethods) {
            return
        }
        val indyDescriptor = MethodDescriptor.of(TypeDescriptor.Boolean, selfType, TypeDescriptor.Object)
        classBuilder.method("equals", descriptor) {
            loadThis()
            loadParameter(0)
            invokeDynamic("equals", indyDescriptor, BootstrapMethods.ObjectMethods, bootstrapArgs)
            returnValue(TypeDescriptor.Boolean)
        }
    }

    private fun synthesizeHashCode(
        selfType: TypeDescriptor,
        bootstrapArgs: List<Any>,
    ) {
        val descriptor = MethodDescriptor.of(TypeDescriptor.Int)
        if (MethodSignature("hashCode", descriptor) in declaredMethods) {
            return
        }
        val indyDescriptor = MethodDescriptor.of(TypeDescriptor.Int, selfType)
        classBuilder.method("hashCode", descriptor) {
            loadThis()
            invokeDynamic("hashCode", indyDescriptor, BootstrapMethods.ObjectMethods, bootstrapArgs)
            returnValue(TypeDescriptor.Int)
        }
    }

    private fun synthesizeToString(
        selfType: TypeDescriptor,
        bootstrapArgs: List<Any>,
    ) {
        val descriptor = MethodDescriptor.of(TypeDescriptor.String)
        if (MethodSignature("toString", descriptor) in declaredMethods) {
            return
        }
        val indyDescriptor = MethodDescriptor.of(TypeDescriptor.String, selfType)
        classBuilder.method("toString", descriptor) {
            loadThis()
            invokeDynamic("toString", indyDescriptor, BootstrapMethods.ObjectMethods, bootstrapArgs)
            returnValue(TypeDescriptor.String)
        }
    }

    private data class MethodSignature(
        val name: String,
        val descriptor: MethodDescriptor,
    )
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
    signature: String? = null,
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
 * Emits a Java 16+ `record` class directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildRecord(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
    version: ClassVersion = ClassVersion.Java17,
    interfaces: List<InternalName> = emptyList(),
    signature: String? = null,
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

private const val FORBIDDEN_RECORD_COMPONENT_CHARS: String = ".;[/<>"

private fun requireRecordClassVersion(version: ClassVersion) {
    require(version.major >= ClassVersion.Java16.major) {
        "JVM records require classfile major version >= Java 16 (${ClassVersion.Java16.major}), got ${version.major}."
    }
}

internal fun requireValidRecordComponentName(name: String) {
    require(name.isNotEmpty()) { "Record component name must not be empty." }
    require(name.none { it in FORBIDDEN_RECORD_COMPONENT_CHARS }) {
        "Record component name '$name' contains illegal JVM identifier character " +
            "(one of '$FORBIDDEN_RECORD_COMPONENT_CHARS')."
    }
}
