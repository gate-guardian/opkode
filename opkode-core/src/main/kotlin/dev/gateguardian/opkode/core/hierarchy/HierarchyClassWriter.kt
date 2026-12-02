package dev.gateguardian.opkode.core.hierarchy

import dev.gateguardian.opkode.core.descriptor.InternalName
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter

/**
 * [ClassWriter] subclass computing stack-map frames via a non-reflective [ClassHierarchyResolver]
 * instead of loading classes with `Class.forName`.
 */
public open class HierarchyClassWriter : ClassWriter {
    private val resolver: ClassHierarchyResolver
    private val lenient: Boolean

    public constructor(
        flags: Int = COMPUTE_FRAMES,
        resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
        lenient: Boolean = false,
    ) : super(flags) {
        this.resolver = resolver
        this.lenient = lenient
    }

    public constructor(
        classReader: ClassReader,
        flags: Int = COMPUTE_FRAMES,
        resolver: ClassHierarchyResolver = ClassHierarchyResolver.ofClassLoader().cached(),
        lenient: Boolean = false,
    ) : super(classReader, flags) {
        this.resolver = resolver
        this.lenient = lenient
    }

    override fun getCommonSuperClass(
        type1: String,
        type2: String,
    ): String = resolver.commonSuperClass(InternalName(type1), InternalName(type2), lenient = lenient).value
}
