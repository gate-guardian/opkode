package dev.gateguardian.opkode.testfixtures

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode

class FixturesSpec :
    FunSpec({
        test("JsrFixtures produces valid V1_5 ClassNode containing JSR and RET") {
            val node = JsrFixtures.simpleJsrClassNode()
            node.version shouldBe Opcodes.V1_5
            val opcodes =
                node.methods.flatMap { method ->
                    method.instructions.toArray().map { it.opcode }
                }
            (Opcodes.JSR in opcodes).shouldBeTrue()
            (Opcodes.RET in opcodes).shouldBeTrue()
        }

        test("HierarchyFixtures exposes expected package and constructor visibility boundaries") {
            val privateSuper =
                ClassNode().also {
                    ClassReader(
                        HierarchyFixtures.privateOnlyCtorSuperClass(),
                    ).accept(it, 0)
                }
            val privateCtors = privateSuper.methods.filter { it.name == "<init>" }
            privateCtors.size shouldBe 1
            (privateCtors.single().access and Opcodes.ACC_PRIVATE != 0).shouldBeTrue()

            val sameSub = ClassNode().also { ClassReader(HierarchyFixtures.samePackageSubClass()).accept(it, 0) }
            sameSub.name.substringBeforeLast('/') shouldBe
                HierarchyFixtures.MULTI_VISIBILITY_SUPER.substringBeforeLast('/')

            val crossSub = ClassNode().also { ClassReader(HierarchyFixtures.crossPackageSubClass()).accept(it, 0) }
            (
                crossSub.name.substringBeforeLast('/') !=
                    HierarchyFixtures.MULTI_VISIBILITY_SUPER.substringBeforeLast('/')
            ).shouldBeTrue()
        }

        test("AccessFlagFixtures exposes ACC_VOLATILE, ACC_BRIDGE, and ConstantValue flags") {
            val fieldNode = ClassNode().also { ClassReader(AccessFlagFixtures.fieldFlagsClass()).accept(it, 0) }
            val volatileField = fieldNode.fields.first { it.name == "volatileCounter" }
            (volatileField.access and Opcodes.ACC_VOLATILE != 0).shouldBeTrue()
            fieldNode.fields.first { it.name == "PUBLIC_CONST_INT" }.value shouldBe 42
            fieldNode.fields.first { it.name == "NON_COMPILE_CONST" }.value shouldBe null

            val subNode = ClassNode().also { ClassReader(AccessFlagFixtures.genericBridgeSubClass()).accept(it, 0) }
            val bridgeMethod = subNode.methods.first { it.name == "value" && it.desc == "()Ljava/lang/Object;" }
            (bridgeMethod.access and Opcodes.ACC_BRIDGE != 0).shouldBeTrue()
            (bridgeMethod.access and Opcodes.ACC_SYNTHETIC != 0).shouldBeTrue()
        }
    })
