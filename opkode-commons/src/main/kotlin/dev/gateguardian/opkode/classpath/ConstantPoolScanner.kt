@file:JvmName("ConstantPoolScanners")

package dev.gateguardian.opkode.classpath

import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import org.objectweb.asm.ClassReader
import java.util.Collections

private const val CONSTANT_CLASS_TAG: Int = 7
private const val CONSTANT_FIELDREF_TAG: Int = 9
private const val CONSTANT_METHODREF_TAG: Int = 10
private const val CONSTANT_INTERFACE_METHODREF_TAG: Int = 11
private const val CONSTANT_NAME_AND_TYPE_TAG: Int = 12
private const val CONSTANT_METHOD_TYPE_TAG: Int = 16
private const val CONSTANT_MODULE_TAG: Int = 19
private const val CONSTANT_PACKAGE_TAG: Int = 20
private const val NAME_AND_TYPE_INDEX_OFFSET: Int = 2
private const val DESCRIPTOR_INDEX_OFFSET: Int = 2

/**
 * Immutable symbol dependency summary extracted from a JVM classfile constant pool in O(constant pool size)
 * without parsing method bodies or attributes.
 */
public class ClassDependencies(
    public val className: InternalName,
    referencedClasses: Set<InternalName>,
    fieldRefs: Set<FieldRef>,
    methodRefs: Set<MethodRef>,
    referencedModules: Set<String>,
    referencedPackages: Set<String>,
) {
    public val referencedClasses: Set<InternalName> = Collections.unmodifiableSet(LinkedHashSet(referencedClasses))
    public val fieldRefs: Set<FieldRef> = Collections.unmodifiableSet(LinkedHashSet(fieldRefs))
    public val methodRefs: Set<MethodRef> = Collections.unmodifiableSet(LinkedHashSet(methodRefs))
    public val referencedModules: Set<String> = Collections.unmodifiableSet(LinkedHashSet(referencedModules))
    public val referencedPackages: Set<String> = Collections.unmodifiableSet(LinkedHashSet(referencedPackages))

    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is ClassDependencies &&
                    className == other.className &&
                    referencedClasses == other.referencedClasses &&
                    fieldRefs == other.fieldRefs &&
                    methodRefs == other.methodRefs &&
                    referencedModules == other.referencedModules &&
                    referencedPackages == other.referencedPackages
            )

    override fun hashCode(): Int {
        var result = className.hashCode()
        result = 31 * result + referencedClasses.hashCode()
        result = 31 * result + fieldRefs.hashCode()
        result = 31 * result + methodRefs.hashCode()
        result = 31 * result + referencedModules.hashCode()
        result = 31 * result + referencedPackages.hashCode()
        return result
    }

    override fun toString(): String =
        "ClassDependencies(className=$className, referencedClasses=${referencedClasses.size}, " +
            "fieldRefs=${fieldRefs.size}, methodRefs=${methodRefs.size})"
}

/**
 * Constant-pool dependency scanner modeled after `jdeps` / `ClassModel` lazy constant-pool inspection.
 */
public object ConstantPoolScanner {
    /**
     * Scans classfile [bytecode] constant pool entries in O(CP size).
     */
    public fun scan(bytecode: ByteArray): ClassDependencies = scan(ClassReader(bytecode))

    /**
     * Scans [reader] constant pool entries in O(CP size) without visiting members or code.
     */
    public fun scan(reader: ClassReader): ClassDependencies {
        val self = InternalName(reader.className)
        val charBuffer = CharArray(reader.maxStringLength)
        val classes = LinkedHashSet<InternalName>()
        val fields = LinkedHashSet<FieldRef>()
        val methods = LinkedHashSet<MethodRef>()
        val modules = LinkedHashSet<String>()
        val packages = LinkedHashSet<String>()

        addHeaderSupertypes(reader, self, classes)

        for (index in 1 until reader.itemCount) {
            val offset = reader.getItem(index)
            if (offset == 0) {
                continue
            }
            val tag = reader.readByte(offset - 1)
            when (tag) {
                CONSTANT_CLASS_TAG -> {
                    reader
                        .readUTF8(offset, charBuffer)
                        ?.let { addInternalDependency(InternalName(it), self, classes) }
                }

                CONSTANT_FIELDREF_TAG -> {
                    scanFieldRef(reader, offset, charBuffer, fields)
                }

                CONSTANT_METHODREF_TAG, CONSTANT_INTERFACE_METHODREF_TAG -> {
                    scanMethodRef(
                        reader,
                        offset,
                        charBuffer,
                        tag == CONSTANT_INTERFACE_METHODREF_TAG,
                        methods,
                    )
                }

                CONSTANT_NAME_AND_TYPE_TAG -> {
                    reader
                        .readUTF8(offset + DESCRIPTOR_INDEX_OFFSET, charBuffer)
                        ?.let { addDescriptorDependencies(it, self, classes) }
                }

                CONSTANT_METHOD_TYPE_TAG -> {
                    reader
                        .readUTF8(offset, charBuffer)
                        ?.let { addMethodDescriptorDependencies(MethodDescriptor(it), self, classes) }
                }

                CONSTANT_MODULE_TAG -> {
                    reader.readUTF8(offset, charBuffer)?.let(modules::add)
                }

                CONSTANT_PACKAGE_TAG -> {
                    reader.readUTF8(offset, charBuffer)?.let(packages::add)
                }
            }
        }

        return ClassDependencies(
            className = self,
            referencedClasses = classes,
            fieldRefs = fields,
            methodRefs = methods,
            referencedModules = modules,
            referencedPackages = packages,
        )
    }
}

/**
 * Scans constant-pool dependencies for [name] from this [ClassFileSource], or returns `null` if absent.
 */
public fun ClassFileSource.scanDependencies(name: InternalName): ClassDependencies? =
    readBytes(name)?.let(ConstantPoolScanner::scan)

/**
 * Scans constant-pool dependencies across all entries exposed by this [ClassPath].
 */
public fun ClassPath.scanAllDependencies(): Map<InternalName, ClassDependencies> {
    val result = LinkedHashMap<InternalName, ClassDependencies>()
    for (entry in entries()) {
        scanDependencies(entry)?.let { deps -> result[entry] = deps }
    }
    return Collections.unmodifiableMap(result)
}

private fun scanFieldRef(
    reader: ClassReader,
    offset: Int,
    charBuffer: CharArray,
    fields: MutableSet<FieldRef>,
) {
    val owner = InternalName(reader.readClass(offset, charBuffer))
    val natOffset = reader.getItem(reader.readUnsignedShort(offset + NAME_AND_TYPE_INDEX_OFFSET))
    val name = reader.readUTF8(natOffset, charBuffer)
    val desc = reader.readUTF8(natOffset + DESCRIPTOR_INDEX_OFFSET, charBuffer)
    if (name != null && desc != null) {
        fields.add(FieldRef(owner, name, TypeDescriptor(desc)))
    }
}

private fun scanMethodRef(
    reader: ClassReader,
    offset: Int,
    charBuffer: CharArray,
    isInterface: Boolean,
    methods: MutableSet<MethodRef>,
) {
    val owner = InternalName(reader.readClass(offset, charBuffer))
    val natOffset = reader.getItem(reader.readUnsignedShort(offset + NAME_AND_TYPE_INDEX_OFFSET))
    val name = reader.readUTF8(natOffset, charBuffer)
    val desc = reader.readUTF8(natOffset + DESCRIPTOR_INDEX_OFFSET, charBuffer)
    if (name != null && desc != null) {
        methods.add(MethodRef(owner, name, MethodDescriptor(desc), isInterface = isInterface))
    }
}

private fun addDescriptorDependencies(
    descriptor: String,
    self: InternalName,
    classes: MutableSet<InternalName>,
) {
    if (descriptor.startsWith("(")) {
        addMethodDescriptorDependencies(MethodDescriptor(descriptor), self, classes)
    } else {
        addTypeDescriptorDependency(TypeDescriptor(descriptor), self, classes)
    }
}

private fun addMethodDescriptorDependencies(
    descriptor: MethodDescriptor,
    self: InternalName,
    classes: MutableSet<InternalName>,
) {
    for (param in descriptor.parameterTypes) {
        addTypeDescriptorDependency(param, self, classes)
    }
    addTypeDescriptorDependency(descriptor.returnType, self, classes)
}

private fun addTypeDescriptorDependency(
    descriptor: TypeDescriptor,
    self: InternalName,
    classes: MutableSet<InternalName>,
) {
    val element = if (descriptor.isArray) descriptor.elementType() else descriptor
    if (element.isReference) {
        val internal = element.toInternalName()
        if (internal != self) {
            classes.add(internal)
        }
    }
}

private fun addInternalDependency(
    internal: InternalName,
    self: InternalName,
    classes: MutableSet<InternalName>,
) {
    if (internal.isArray) {
        addTypeDescriptorDependency(internal.toTypeDescriptor(), self, classes)
    } else if (internal != self) {
        classes.add(internal)
    }
}

private fun addHeaderSupertypes(
    reader: ClassReader,
    self: InternalName,
    classes: MutableSet<InternalName>,
) {
    reader.superName
        ?.let(::InternalName)
        ?.takeIf { it != self }
        ?.let(classes::add)
    for (iface in reader.interfaces) {
        InternalName(iface).takeIf { it != self }?.let(classes::add)
    }
}
