package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.testfixtures.AccessFlagFixtures
import dev.gateguardian.opkode.testfixtures.JsrFixtures
import dev.gateguardian.opkode.tree.insn.hasJsrOrRet
import dev.gateguardian.opkode.tree.insn.inlineJsrIfNeeded
import dev.gateguardian.opkode.tree.node.classVersion
import dev.gateguardian.opkode.tree.node.findField
import dev.gateguardian.opkode.tree.node.findMethod
import dev.gateguardian.opkode.tree.node.isCompileTimeConstant
import dev.gateguardian.opkode.tree.node.toClassNode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Opcodes

class JsrAndPredicatesSpec :
    FunSpec({
        test("inlineJsrIfNeeded eliminates JSR/RET, upgrades legacy ClassVersion to Java6, and passes verification") {
            val jsrNode = JsrFixtures.simpleJsrClassNode()
            jsrNode.version = Opcodes.V1_1
            jsrNode
                .findMethod("computeWithJsr")
                .shouldNotBeNull()
                .hasJsrOrRet()
                .shouldBeTrue()
            jsrNode
                .findMethod("<init>")
                .shouldNotBeNull()
                .hasJsrOrRet()
                .shouldBeFalse()

            jsrNode.inlineJsrIfNeeded(upgradeMinimumVersionToJava6 = true).shouldBeTrue()
            jsrNode.classVersion shouldBe ClassVersion.Java6
            jsrNode.methods.any { it.hasJsrOrRet() }.shouldBeFalse()

            jsrNode.inlineJsrIfNeeded(upgradeMinimumVersionToJava6 = true).shouldBeFalse()

            val verified = BytecodeVerifier.verifyClassNode(jsrNode, computeFrames = true)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("computeWithJsr", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 25
            clazz.getMethod("tryFinallyJsr", Boolean::class.javaPrimitiveType).invoke(null, false) shouldBe 43
        }

        test("FieldNode.isCompileTimeConstant distinguishes ConstantValue fields from dynamic/volatile fields") {
            val cn = AccessFlagFixtures.fieldFlagsClass().toClassNode()

            cn
                .findField("PUBLIC_CONST_INT")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeTrue()
            cn
                .findField("PUBLIC_CONST_STR")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeTrue()
            cn
                .findField("PRIVATE_CONST_INT")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeTrue()
            cn
                .findField("NON_COMPILE_CONST")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeFalse()
            cn
                .findField("volatileCounter")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeFalse()
        }
    })
