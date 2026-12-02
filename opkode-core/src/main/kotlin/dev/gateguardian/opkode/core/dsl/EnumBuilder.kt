@file:JvmName("EnumBuilders")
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
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import dev.gateguardian.opkode.core.emit.CodeEmitter
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * DSL scope for generating JVM `enum` classes, automatically synthesizing enum constant fields,
 * `$VALUES`, default `(String, Int)V` constructor (when none declared), `<clinit>`, `values()`,
 * and `valueOf(String)`.
 */
@BytecodeDsl
public class EnumBuilder internal constructor(
    public val classBuilder: ClassBuilder,
) : TypeAnnotatableBuilder {
    private class ConstantSpec(
        val name: String,
        val constructorDescriptor: MethodDescriptor,
        val pushExtraArgs: (CodeEmitter.() -> Unit)?,
    )

    private data class MethodSignature(
        val name: String,
        val descriptor: MethodDescriptor,
    )

    private val constants = ArrayList<ConstantSpec>()
    private val constantNames = HashSet<String>()
    private val declaredConstructors = HashSet<MethodDescriptor>()
    private val declaredMethods = HashSet<MethodSignature>()
    private val userClinitBlocks = ArrayList<MethodBuilder.() -> Unit>()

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
     * Declares an enum constant constructed with the standard `(String, Int)V` constructor.
     */
    public fun constant(
        name: String,
        annotations: FieldBuilder.() -> Unit = {},
    ): Unit = registerConstant(name, DefaultEnumCtorDescriptor, annotations, pushExtraArgs = null)

    /**
     * Declares an enum constant constructed via [constructorDescriptor] (whose first two parameters
     * must be `(String, Int)` and whose return type must be `V`), pushing any extra constructor
     * arguments inside [pushExtraArgs].
     */
    public fun constant(
        name: String,
        constructorDescriptor: MethodDescriptor,
        annotations: FieldBuilder.() -> Unit = {},
        pushExtraArgs: CodeEmitter.() -> Unit,
    ) {
        val params = constructorDescriptor.parameterTypes
        require(constructorDescriptor.returnType.isVoid) {
            "Enum constructor descriptor must return 'V', got '${constructorDescriptor.value}'."
        }
        require(params.size >= 2 && params[0] == TypeDescriptor.String && params[1] == TypeDescriptor.Int) {
            "Enum constructor descriptor must start with '(Ljava/lang/String;I', got '${constructorDescriptor.value}'."
        }
        registerConstant(name, constructorDescriptor, annotations, pushExtraArgs)
    }

    public fun field(
        name: String,
        type: TypeDescriptor,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: String? = null,
    ): Unit = classBuilder.field(name, type, access, value, signature)

    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private,
        value: Any? = null,
        signature: String? = null,
    ): Unit = field(name, TypeDescriptor.of<T>(), access, value, signature)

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
        classBuilder.field(name, type, access, value, signature, block)
    }

    public inline fun <reified T> field(
        name: String,
        access: FieldAccess = FieldAccess.Private,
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
        declaredMethods.add(MethodSignature(name, descriptor))
        classBuilder.method(name, descriptor, access, exceptions, signature, body)
    }

    @OptIn(ExperimentalContracts::class)
    public fun constructor(
        descriptor: MethodDescriptor = DefaultEnumCtorDescriptor,
        access: MethodAccess = MethodAccess.Private,
        exceptions: List<InternalName> = emptyList(),
        signature: String? = null,
        body: MethodBuilder.() -> Unit,
    ) {
        contract { callsInPlace(body, InvocationKind.AT_MOST_ONCE) }
        require(!access.isPublic && !access.isProtected) {
            "Enum constructor '<init>${descriptor.value}' cannot be public or protected."
        }
        declaredConstructors.add(descriptor)
        classBuilder.constructor(descriptor, access, exceptions, signature, body)
    }

    /**
     * Appends static initializer logic executed inside `<clinit>` immediately after enum constants
     * and `$VALUES` are initialized.
     */
    public fun clinit(body: MethodBuilder.() -> Unit) {
        userClinitBlocks.add(body)
    }

    private fun registerConstant(
        name: String,
        constructorDescriptor: MethodDescriptor,
        annotations: FieldBuilder.() -> Unit,
        pushExtraArgs: (CodeEmitter.() -> Unit)?,
    ) {
        require(name.isNotEmpty()) { "Enum constant name must not be empty." }
        require(constantNames.add(name)) { "Duplicate enum constant '$name' in '${className.value}'." }
        val enumFieldAccess = FieldAccess.Public + FieldAccess.Static + FieldAccess.Final + FieldAccess.Enum
        classBuilder.field(name, className.toTypeDescriptor(), enumFieldAccess, block = annotations)
        constants.add(ConstantSpec(name, constructorDescriptor, pushExtraArgs))
    }

    internal fun finishEnum() {
        synthesizeDefaultConstructorIfNeeded()
        synthesizeValuesFieldAndClinit()
        synthesizeValuesMethod()
        synthesizeValueOfMethod()
    }

    private fun synthesizeDefaultConstructorIfNeeded() {
        if (declaredConstructors.isNotEmpty()) {
            return
        }
        classBuilder.constructor(DefaultEnumCtorDescriptor, MethodAccess.Private) {
            parameterInfo("\$enum\$name")
            parameterInfo("\$enum\$ordinal")
            loadThis()
            loadParameter(0)
            loadParameter(1)
            invokeSpecial(InternalName.Enum, "<init>", DefaultEnumCtorDescriptor)
            returnVoid()
        }
    }

    private fun synthesizeValuesFieldAndClinit() {
        val ownerName = className
        val enumConstants = constants
        val extraClinits = userClinitBlocks
        val selfType = ownerName.toTypeDescriptor()
        val arrayType = selfType.arrayOf()
        val valuesFieldAccess = FieldAccess.Private + FieldAccess.Static + FieldAccess.Final + FieldAccess.Synthetic
        classBuilder.field("\$VALUES", arrayType, valuesFieldAccess)

        classBuilder.clinit {
            for (ordinal in enumConstants.indices) {
                val spec = enumConstants[ordinal]
                newObject(ownerName)
                dup()
                push(spec.name)
                push(ordinal)
                spec.pushExtraArgs?.invoke(this)
                invokeSpecial(ownerName, "<init>", spec.constructorDescriptor)
                putStatic(ownerName, spec.name, selfType)
            }

            push(enumConstants.size)
            newArray(selfType)
            for (ordinal in enumConstants.indices) {
                val spec = enumConstants[ordinal]
                dup()
                push(ordinal)
                getStatic(ownerName, spec.name, selfType)
                arrayStore(selfType)
            }
            putStatic(ownerName, "\$VALUES", arrayType)

            for (userBlock in extraClinits) {
                userBlock()
            }
            if (isReachable) {
                returnVoid()
            }
        }
    }

    private fun synthesizeValuesMethod() {
        val ownerName = className
        val selfType = ownerName.toTypeDescriptor()
        val arrayType = selfType.arrayOf()
        val descriptor = MethodDescriptor.of(arrayType)
        if (MethodSignature("values", descriptor) in declaredMethods) {
            return
        }
        classBuilder.method("values", descriptor, MethodAccess.Public + MethodAccess.Static) {
            getStatic(ownerName, "\$VALUES", arrayType)
            invokeVirtual(arrayType.toInternalName(), "clone", MethodDescriptor.of(TypeDescriptor.Object))
            checkCast(arrayType)
            returnValue(arrayType)
        }
    }

    private fun synthesizeValueOfMethod() {
        val ownerName = className
        val selfType = ownerName.toTypeDescriptor()
        val descriptor = MethodDescriptor.of(selfType, TypeDescriptor.String)
        if (MethodSignature("valueOf", descriptor) in declaredMethods) {
            return
        }
        classBuilder.method("valueOf", descriptor, MethodAccess.Public + MethodAccess.Static) {
            parameterInfo("name")
            push(ownerName)
            loadParameter(0)
            invokeStatic(
                InternalName.Enum,
                "valueOf",
                MethodDescriptor.of(InternalName.Enum.toTypeDescriptor(), TypeDescriptor.Class, TypeDescriptor.String),
            )
            checkCast(ownerName)
            returnValue(selfType)
        }
    }
}

internal val DefaultEnumCtorDescriptor: MethodDescriptor =
    MethodDescriptor.void(TypeDescriptor.String, TypeDescriptor.Int)

/**
 * Generates JVM `enum` classfile bytes using [EnumBuilder] configured by [options].
 */
@OptIn(ExperimentalContracts::class)
public fun emitEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: String? = null,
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
 * Emits a JVM `enum` class directly into this [ClassVisitor].
 */
@OptIn(ExperimentalContracts::class)
public fun ClassVisitor.buildEnum(
    name: InternalName,
    access: ClassAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
    version: ClassVersion = ClassVersion.Java8,
    interfaces: List<InternalName> = emptyList(),
    signature: String? = null,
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
