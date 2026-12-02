package dev.gateguardian.opkode.core.hierarchy

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import org.objectweb.asm.ClassReader

/**
 * Lightweight immutable metadata extracted from a JVM classfile header without full member parsing
 * or reflective class loading.
 */
public class ClassHeader(
    public val name: InternalName,
    public val access: ClassAccess,
    public val superName: InternalName?,
    interfaces: List<InternalName>,
) {
    public val interfaces: List<InternalName> = interfaces.toList()

    public val isInterface: Boolean
        get() = access.isInterface

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is ClassHeader &&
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
        "ClassHeader(name=$name, access=$access, superName=$superName, interfaces=$interfaces)"

    public companion object {
        /**
         * Reads the classfile header directly from [bytecode] in O(1) without visiting members.
         */
        public fun fromBytes(bytecode: ByteArray): ClassHeader {
            val reader = ClassReader(bytecode)
            return ClassHeader(
                name = InternalName(reader.className),
                access = ClassAccess(reader.access),
                superName = reader.superName?.let(::InternalName),
                interfaces = reader.interfaces.map(::InternalName),
            )
        }
    }
}
