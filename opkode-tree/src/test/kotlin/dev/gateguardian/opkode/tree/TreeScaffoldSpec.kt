package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.testfixtures.JsrFixtures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.commons.JSRInlinerAdapter
import org.objectweb.asm.tree.ClassNode

class TreeScaffoldSpec :
    FunSpec({
        test("opkode-tree integrates asm-tree, internal asm-commons, opkode-test, and JsrFixtures") {
            val jsrBytes = JsrFixtures.simpleJsrBytes()
            val upgraded = ClassNode()
            val adapter =
                object : ClassVisitor(Opcodes.ASM9, upgraded) {
                    override fun visitMethod(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        exceptions: Array<out String>?,
                    ): MethodVisitor {
                        val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                        return JSRInlinerAdapter(mv, access, name, descriptor, signature, exceptions)
                    }
                }
            ClassReader(jsrBytes).accept(adapter, 0)
            upgraded.version = Opcodes.V1_8

            val hasJsrOrRet =
                upgraded.methods.any { method ->
                    method.instructions.toArray().any { it.opcode == Opcodes.JSR || it.opcode == Opcodes.RET }
                }
            hasJsrOrRet.shouldBeFalse()

            val verified = BytecodeVerifier.verifyClassNode(upgraded, computeFrames = true)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("computeWithJsr", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 25
            clazz.getMethod("tryFinallyJsr", Boolean::class.javaPrimitiveType).invoke(null, false) shouldBe 43
        }
    })
