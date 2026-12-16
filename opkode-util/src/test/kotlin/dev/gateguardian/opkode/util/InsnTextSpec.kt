package dev.gateguardian.opkode.util

import dev.gateguardian.opkode.emitClass
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.LdcInsnNode

class InsnTextSpec :
    FunSpec({
        test("toText renders node list method and class as javap-style text") {
            val node =
                ClassNode().apply {
                    emitClass(InternalName("dev/gateguardian/opkode/test/text/Greeter")) {
                        defaultConstructor()
                        method("greet", MethodDescriptor.of<String>()) {
                            push("hi")
                            returnValue(TypeDescriptor.Object)
                        }
                    }
                }

            val method = node.methods.single { it.name == "greet" }
            val ldc = method.instructions.filterIsInstance<LdcInsnNode>().single()

            ldc.toText() shouldContain "LDC \"hi\""
            method.instructions.toText() shouldContain "LDC \"hi\""
            method.toText() shouldContain "greet()Ljava/lang/String;"
            node.toText() shouldContain "dev/gateguardian/opkode/test/text/Greeter"
        }
    })
