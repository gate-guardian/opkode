package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.requireClassName
import org.objectweb.asm.ClassReader
import java.lang.reflect.Modifier

/**
 * Lightweight immutable metadata extracted from a JVM classfile header without full member parsing
 * or reflective class loading.
 */
public class ClassInfo(
    /** Internal name of this class (JVMS §4.2.1 form, e.g. `java/lang/String`). */
    public val name: InternalName,
    /** Class `access_flags` (JVMS §4.1), including ASM pseudo-flags such as [ClassAccess.Record]. */
    public val access: ClassAccess = ClassAccess.Public + ClassAccess.Super,
    /** Internal name of the superclass, or `null` for `java/lang/Object` itself. */
    public val superName: InternalName? = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
) {
    /** Direct superinterfaces declared by this class (defensively copied). */
    public val interfaces: List<InternalName> = interfaces.toList()

    init {
        name.requireClassName("Class info name")
        superName?.requireClassName("Class info superclass")
        for (iface in this.interfaces) {
            iface.requireClassName("Class info interface")
        }
    }

    /** Whether this is an interface or annotation (`ACC_INTERFACE`). */
    public val isInterface: Boolean
        get() = access.isInterface

    /** Whether this class is `final` (`ACC_FINAL`). */
    public val isFinal: Boolean
        get() = access.isFinal

    /** Whether this is an abstract class or interface (`ACC_ABSTRACT`). */
    public val isAbstract: Boolean
        get() = access.isAbstract

    /** Whether this is an annotation type (`ACC_ANNOTATION`). */
    public val isAnnotation: Boolean
        get() = access.isAnnotation

    /** Whether this is an enum class (`ACC_ENUM`). */
    public val isEnum: Boolean
        get() = access.isEnum

    /**
     * Returns a copy of this [ClassInfo] with the specified properties replaced.
     */
    public fun copy(
        name: InternalName = this.name,
        access: ClassAccess = this.access,
        superName: InternalName? = this.superName,
        interfaces: List<InternalName> = this.interfaces,
    ): ClassInfo = ClassInfo(name = name, access = access, superName = superName, interfaces = interfaces)

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is ClassInfo &&
                    name == other.name &&
                    access == other.access &&
                    superName == other.superName &&
                    interfaces == other.interfaces
            )

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + access.hashCode()
        result = 31 * result + (superName?.hashCode() ?: 0)
        result = 31 * result + interfaces.hashCode()
        return result
    }

    override fun toString(): String =
        "ClassInfo(name=$name, access=$access, superName=$superName, interfaces=$interfaces)"

    public companion object {
        /**
         * Reads classfile header metadata directly from [bytecode] in O(1) without visiting members.
         *
         * Captures header-level `ClassFile.access_flags` and does not synthesize attribute-derived
         * ASM pseudo-flags ([ClassAccess.Record], [ClassAccess.Deprecated]).
         */
        public fun ofBytes(bytecode: ByteArray): ClassInfo = ofReader(ClassReader(bytecode))

        /**
         * Extracts classfile header metadata directly from [reader] without visiting members.
         *
         * Captures header-level `ClassFile.access_flags` and does not synthesize attribute-derived
         * ASM pseudo-flags ([ClassAccess.Record], [ClassAccess.Deprecated]).
         */
        public fun ofReader(reader: ClassReader): ClassInfo =
            ClassInfo(
                name = InternalName(reader.className),
                access = ClassAccess(reader.access),
                superName = reader.superName?.let(::InternalName),
                interfaces = reader.interfaces.map(::InternalName),
            )

        /**
         * Constructs [ClassInfo] from a loaded non-primitive, non-array [Class].
         *
         * Captures header-level `ClassFile.access_flags` for symmetry with [ofBytes] and [ofReader],
         * without synthesizing attribute-derived ASM pseudo-flags ([ClassAccess.Record],
         * [ClassAccess.Deprecated]).
         */
        public fun of(clazz: Class<*>): ClassInfo {
            require(!clazz.isPrimitive && !clazz.isArray) {
                "ClassInfo requires a class or interface, got '${clazz.name}'"
            }
            val modifiers = clazz.modifiers
            var access = ClassAccess(modifiers and CLASS_MODIFIER_MASK)
            if (!clazz.isInterface) {
                access += ClassAccess.Super
            }
            if (clazz.isEnum) {
                access += ClassAccess.Enum
            }
            if (clazz.isAnnotation) {
                access += ClassAccess.Annotation
            }
            if (clazz.isSynthetic) {
                access += ClassAccess.Synthetic
            }
            val superName =
                when {
                    clazz == Any::class.java -> null
                    clazz.isInterface -> InternalName.Object
                    else -> clazz.superclass?.let(InternalName::of)
                }
            return ClassInfo(
                name = InternalName.of(clazz),
                access = access,
                superName = superName,
                interfaces = clazz.interfaces.map(InternalName::of),
            )
        }

        /**
         * Constructs [ClassInfo] for reified type [T].
         */
        public inline fun <reified T : Any> of(): ClassInfo = of(T::class.javaObjectType)

        /**
         * Constructs lightweight class metadata without parsing classfile bytes.
         */
        public fun ofClass(
            name: InternalName,
            superName: InternalName? = InternalName.Object,
            interfaces: List<InternalName> = emptyList(),
        ): ClassInfo =
            ClassInfo(
                name = name,
                access = ClassAccess.Public + ClassAccess.Super,
                superName = superName,
                interfaces = interfaces,
            )

        /**
         * Constructs lightweight interface metadata without parsing classfile bytes.
         */
        public fun ofInterface(
            name: InternalName,
            interfaces: List<InternalName> = emptyList(),
        ): ClassInfo =
            ClassInfo(
                name = name,
                access = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
                superName = InternalName.Object,
                interfaces = interfaces,
            )

        /** Header of a public annotation interface. */
        public fun ofAnnotation(name: InternalName): ClassInfo =
            ClassInfo(
                name = name,
                access = ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract + ClassAccess.Annotation,
                interfaces = listOf(InternalName.Annotation),
            )

        /** Header matching the default enum builder. */
        public fun ofEnum(
            name: InternalName,
            interfaces: List<InternalName> = emptyList(),
        ): ClassInfo =
            ClassInfo(
                name = name,
                access = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Enum,
                superName = InternalName.Enum,
                interfaces = interfaces,
            )

        /** Header matching the default record builder. */
        public fun ofRecord(
            name: InternalName,
            interfaces: List<InternalName> = emptyList(),
        ): ClassInfo =
            ClassInfo(
                name = name,
                access = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record,
                superName = InternalName.Record,
                interfaces = interfaces,
            )
    }
}

/** [java.lang.reflect.Modifier] bits that map 1:1 onto JVMS class `access_flags`. */
private const val CLASS_MODIFIER_MASK: Int =
    Modifier.PUBLIC or Modifier.FINAL or Modifier.INTERFACE or Modifier.ABSTRACT
