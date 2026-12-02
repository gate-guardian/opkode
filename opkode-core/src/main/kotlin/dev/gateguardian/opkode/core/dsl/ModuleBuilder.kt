@file:JvmName("ModuleBuilders")
@file:Suppress("TooManyFunctions", "LongParameterList")

package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.ModuleAccess
import dev.gateguardian.opkode.core.access.ModuleExportAccess
import dev.gateguardian.opkode.core.access.ModuleOpenAccess
import dev.gateguardian.opkode.core.access.ModuleRequireAccess
import dev.gateguardian.opkode.core.annotation.AnnotationBuilder
import dev.gateguardian.opkode.core.annotation.emitAnnotation
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.BytecodeDsl
import dev.gateguardian.opkode.core.hierarchy.HierarchyClassWriter
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ModuleVisitor
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * DSL scope for generating Java 9+ JPMS `module-info.class` descriptors.
 */
@BytecodeDsl
public class ModuleBuilder internal constructor(
    public val cv: ClassVisitor,
    public val moduleName: String,
    public val moduleAccess: ModuleAccess,
    public val moduleVersion: String?,
) : AnnotatableBuilder {
    private val actions = ArrayList<(ModuleVisitor) -> Unit>()

    public fun sourceInfo(
        source: String?,
        debug: String? = null,
    ): Unit = cv.visitSource(source, debug)

    override fun annotation(
        type: TypeDescriptor,
        visible: Boolean,
        block: AnnotationBuilder.() -> Unit,
    ): Unit = cv.emitAnnotation(type, visible, block)

    /**
     * Records the `ModuleMainClass` attribute (`visitMainClass`).
     */
    public fun mainClass(mainClass: InternalName) {
        require(!mainClass.isArray) { "Module main class cannot be an array type ('${mainClass.value}')." }
        actions.add { mv -> mv.visitMainClass(mainClass.value) }
    }

    /**
     * Records the `ModuleMainClass` attribute using reified type [T].
     */
    public inline fun <reified T : Any> mainClass(): Unit = mainClass(InternalName.of<T>())

    /**
     * Declares an exported/concealed package in `ModulePackages` (`visitPackage`). Accepts either
     * slash-separated (`"com/example/pkg"`) or dot-separated (`"com.example.pkg"`) package names.
     */
    public fun packageName(packageName: String) {
        val internal = normalizePackageName(packageName)
        actions.add { mv -> mv.visitPackage(internal) }
    }

    /**
     * Declares a `requires` directive (`visitRequire`).
     */
    public fun requires(
        module: String,
        access: ModuleRequireAccess = ModuleRequireAccess.None,
        version: String? = null,
    ) {
        require(module.isNotEmpty()) { "Required module name must not be empty." }
        actions.add { mv -> mv.visitRequire(module, access.raw, version) }
    }

    /**
     * Declares an `exports` directive (`visitExport`), optionally qualified to [toModules].
     * Accepts either slash-separated or dot-separated [packageName].
     */
    public fun exports(
        packageName: String,
        access: ModuleExportAccess = ModuleExportAccess.None,
        vararg toModules: String,
    ) {
        val internal = normalizePackageName(packageName)
        val targets = toModules.copyOf()
        actions.add { mv -> mv.visitExport(internal, access.raw, *targets) }
    }

    /**
     * Declares an `opens` directive (`visitOpen`), optionally qualified to [toModules].
     * Accepts either slash-separated or dot-separated [packageName].
     */
    public fun opens(
        packageName: String,
        access: ModuleOpenAccess = ModuleOpenAccess.None,
        vararg toModules: String,
    ) {
        val internal = normalizePackageName(packageName)
        val targets = toModules.copyOf()
        actions.add { mv -> mv.visitOpen(internal, access.raw, *targets) }
    }

    /**
     * Declares a `uses` service dependency (`visitUse`).
     */
    public fun uses(service: InternalName) {
        require(!service.isArray) { "Module service interface cannot be an array type ('${service.value}')." }
        actions.add { mv -> mv.visitUse(service.value) }
    }

    /**
     * Declares a `uses` service dependency using reified service type [T].
     */
    public inline fun <reified T : Any> uses(): Unit = uses(InternalName.of<T>())

    /**
     * Declares a `provides <service> with <implementations...>` directive (`visitProvide`).
     */
    public fun provides(
        service: InternalName,
        implementations: List<InternalName>,
    ) {
        require(!service.isArray) { "Module service interface cannot be an array type ('${service.value}')." }
        require(implementations.isNotEmpty()) { "provides('${service.value}') requires at least one implementation." }
        val implNames = Array(implementations.size) { index -> implementations[index].value }
        actions.add { mv -> mv.visitProvide(service.value, *implNames) }
    }

    /**
     * Declares a `provides <service> with <implementation>` directive (`visitProvide`).
     */
    public fun provides(
        service: InternalName,
        implementation: InternalName,
    ): Unit = provides(service, listOf(implementation))

    /**
     * Declares a `provides <Service> with <Impl>` directive using reified types.
     */
    public inline fun <reified Service : Any, reified Impl : Service> provides(): Unit =
        provides(InternalName.of<Service>(), InternalName.of<Impl>())

    internal fun finishModule() {
        val mv = cv.visitModule(moduleName, moduleAccess.raw, moduleVersion) ?: return
        for (action in actions) {
            action(mv)
        }
        mv.visitEnd()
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

private fun normalizePackageName(packageName: String): String {
    require(packageName.isNotEmpty()) { "Module package name must not be empty." }
    val internal = packageName.replace('.', '/')
    require(!internal.startsWith('/') && !internal.endsWith('/') && !internal.contains("//")) {
        "Invalid module package name: '$packageName'"
    }
    return internal
}
