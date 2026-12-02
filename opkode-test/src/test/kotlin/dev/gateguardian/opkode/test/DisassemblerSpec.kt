package dev.gateguardian.opkode.test

import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dsl.emitClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import org.objectweb.asm.ClassReader
import org.objectweb.asm.tree.ClassNode

class DisassemblerSpec :
    FunSpec({
        test("disassemble and toAsmifierSource render ByteArray and ClassNode cleanly") {
            val bytes =
                emitClass(InternalName("dev/gateguardian/opkode/test/DisasmSample")) {
                    method(
                        "answer",
                        MethodDescriptor.of(TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        push(42)
                        returnValue(TypeDescriptor.Int)
                    }
                }
            val cn = ClassNode().also { ClassReader(bytes).accept(it, 0) }

            val text = bytes.disassemble()
            text.shouldContain("DisasmSample")
            text.shouldContain("BIPUSH 42")
            text.shouldContain("IRETURN")
            cn.disassemble() shouldContain "BIPUSH 42"

            val asmSrc = bytes.toAsmifierSource()
            asmSrc.shouldContain("classWriter.visit")
            asmSrc.shouldContain("visitIntInsn(BIPUSH, 42)")
            cn.toAsmifierSource().shouldContain("visitIntInsn(BIPUSH, 42)")
        }
    })
