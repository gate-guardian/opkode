@file:JvmName("Attributes")

package dev.gateguardian.opkode

import org.objectweb.asm.Attribute
import org.objectweb.asm.ByteVector
import org.objectweb.asm.ClassWriter

/**
 * Emits a custom class-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL — vendor
 * extensions, tool-private metadata, or future JVMS additions.
 */
public fun ClassBuilder.attribute(
    name: String,
    data: ByteArray,
) {
    require(name.isNotEmpty()) { "Attribute name must not be empty." }
    cv.visitAttribute(RawAttribute(name, data))
}

/**
 * Emits a custom field-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
 */
public fun FieldBuilder.attribute(
    name: String,
    data: ByteArray,
) {
    require(name.isNotEmpty()) { "Attribute name must not be empty." }
    fv.visitAttribute(RawAttribute(name, data))
}

/**
 * Emits a custom method-level `attribute_info` entry (JVMS §4.7) not modeled by the DSL.
 */
public fun MethodBuilder.attribute(
    name: String,
    data: ByteArray,
) {
    require(name.isNotEmpty()) { "Attribute name must not be empty." }
    mv.visitAttribute(RawAttribute(name, data))
}

private class RawAttribute(
    type: String,
    private val data: ByteArray,
) : Attribute(type) {
    override fun write(
        classWriter: ClassWriter,
        code: ByteArray?,
        codeLength: Int,
        maxStack: Int,
        maxLocals: Int,
    ): ByteVector = ByteVector(data.size).also { it.putByteArray(data, 0, data.size) }
}
