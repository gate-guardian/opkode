package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.InternalName
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

private const val MODULE_INFO_NAME: String = "module-info"

/**
 * [ClassWriter] subclass computing stack-map frames via a non-reflective [ClassHierarchy]
 * instead of loading classes with `Class.forName`.
 *
 * ASM marks [ClassWriter.visit] `final`, so direct calls to `writer.visit(...)` cannot update
 * the active hierarchy automatically. Use [write], [asSelfRegisteringVisitor], the [self]
 * constructor parameter, [registerSelf], or the [ClassReader] constructor so self-referential
 * frame merges resolve without manual `withSelf(...)` wiring.
 */
public open class HierarchyClassWriter : ClassWriter {
    private val baseHierarchy: ClassHierarchy
    private var activeHierarchy: ClassHierarchy

    @get:JvmSynthetic
    internal var registeredSelf: ClassInfo? = null
        private set

    /**
     * Creates a writer computing frames against [hierarchy], optionally pre-seeding [self]
     * into the working hierarchy.
     */
    public constructor(
        hierarchy: ClassHierarchy = ClassHierarchy.Default,
        self: ClassInfo? = null,
    ) : super(COMPUTE_FRAMES) {
        this.baseHierarchy = hierarchy
        this.activeHierarchy = if (self != null) hierarchy.withSelf(self) else hierarchy
    }

    /**
     * Creates a writer reusing [classReader]'s constant pool and computing frames against
     * [hierarchy], pre-seeding [classReader]'s class header for self-referential frame merges.
     */
    public constructor(
        classReader: ClassReader,
        hierarchy: ClassHierarchy = ClassHierarchy.Default,
    ) : super(classReader, COMPUTE_FRAMES) {
        this.baseHierarchy = hierarchy
        val readerClassName = classReader.className
        this.activeHierarchy =
            if (readerClassName != null && readerClassName != MODULE_INFO_NAME) {
                hierarchy.withSelf(ClassInfo.ofReader(classReader))
            } else {
                hierarchy
            }
    }

    /**
     * Registers [info] into this writer's working hierarchy for subsequent frame merges.
     */
    public fun registerSelf(info: ClassInfo) {
        registeredSelf = info
        activeHierarchy = baseHierarchy.withSelf(info)
    }

    /**
     * Returns a delegating [ClassVisitor] whose `visit(...)` automatically invokes [registerSelf]
     * before forwarding to this [ClassWriter].
     */
    public fun asSelfRegisteringVisitor(): ClassVisitor =
        object : ClassVisitor(Opcodes.ASM9, this) {
            override fun visit(
                version: Int,
                access: Int,
                name: String,
                signature: String?,
                superName: String?,
                interfaces: Array<out String>?,
            ) {
                if ((access and Opcodes.ACC_MODULE) == 0 && name != MODULE_INFO_NAME) {
                    registerSelf(
                        ClassInfo(
                            name = InternalName(name),
                            access = ClassAccess(access),
                            superName = superName?.let(::InternalName),
                            interfaces = interfaces?.map(::InternalName).orEmpty(),
                        ),
                    )
                }
                super.visit(version, access, name, signature, superName, interfaces)
            }
        }

    /**
     * Emits a class through [asSelfRegisteringVisitor] and returns the resulting classfile bytes.
     */
    @OptIn(ExperimentalContracts::class)
    public inline fun write(block: ClassVisitor.() -> Unit): ByteArray {
        contract {
            callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        }
        asSelfRegisteringVisitor().block()
        return toByteArray()
    }

    /** Delegates frame-merge superclass lookup to the configured [ClassHierarchy] (non-reflective). */
    override fun getCommonSuperClass(
        type1: String,
        type2: String,
    ): String = activeHierarchy.commonSuperClass(InternalName(type1), InternalName(type2)).value
}
