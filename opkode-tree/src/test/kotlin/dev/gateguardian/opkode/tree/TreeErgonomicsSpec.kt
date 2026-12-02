package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.annotation.EnumConstant
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.add
import dev.gateguardian.opkode.core.emit.returnValue
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.test.verifyBytecode
import dev.gateguardian.opkode.tree.annotation.addAnnotation
import dev.gateguardian.opkode.tree.annotation.addParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.buildAnnotationNode
import dev.gateguardian.opkode.tree.annotation.findAnnotation
import dev.gateguardian.opkode.tree.annotation.findParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.get
import dev.gateguardian.opkode.tree.annotation.getList
import dev.gateguardian.opkode.tree.annotation.hasAnnotation
import dev.gateguardian.opkode.tree.annotation.hasParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.removeAnnotation
import dev.gateguardian.opkode.tree.annotation.removeParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.set
import dev.gateguardian.opkode.tree.insn.buildInsnList
import dev.gateguardian.opkode.tree.insn.findFirstMatch
import dev.gateguardian.opkode.tree.insn.findMatches
import dev.gateguardian.opkode.tree.insn.firstInsnOfTypeOrNull
import dev.gateguardian.opkode.tree.insn.forEachInsnOfType
import dev.gateguardian.opkode.tree.insn.intConstantOrNull
import dev.gateguardian.opkode.tree.insn.realInsnsOfType
import dev.gateguardian.opkode.tree.insn.removeRange
import dev.gateguardian.opkode.tree.insn.replaceRange
import dev.gateguardian.opkode.tree.node.addField
import dev.gateguardian.opkode.tree.node.addMethod
import dev.gateguardian.opkode.tree.node.buildClassNode
import dev.gateguardian.opkode.tree.node.findField
import dev.gateguardian.opkode.tree.node.findMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.MethodInsnNode
import java.lang.annotation.RetentionPolicy

annotation class TreeTestMeta(
    val count: Int = 0,
    val policy: RetentionPolicy = RetentionPolicy.RUNTIME,
    val tags: Array<String> = [],
    val policies: Array<RetentionPolicy> = [],
    val target: kotlin.reflect.KClass<*> = Any::class,
)

class TreeErgonomicsSpec :
    FunSpec({
        test("AnnotationNodes reified helpers, subscript operators, and typed get/getList work") {
            val cn = buildClassNode(InternalName("dev/gateguardian/opkode/tree/test/TreeAnnoErgonomics")) {}
            cn.addAnnotation<TreeTestMeta> {
                this["count"] = 7
                this["policy"] = RetentionPolicy.CLASS
                this["target"] = InternalName.String
                array("tags", "alpha", "beta")
                array("policies") {
                    add(RetentionPolicy.SOURCE)
                    add(RetentionPolicy.RUNTIME)
                }
            }
            cn.addField<Int>("ANSWER", FieldAccess.Public + FieldAccess.Static + FieldAccess.Final, value = 42)
            cn.findField<Int>("ANSWER").shouldNotBeNull().value shouldBe 42

            val mn =
                cn.addMethod(
                    "echo",
                    MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                    MethodAccess.Public + MethodAccess.Static,
                ) {
                    loadParameter(0)
                    returnValue<String>()
                }
            mn.addParameterAnnotation<TreeTestMeta>(0) {
                this["count"] = 99
            }
            mn.hasParameterAnnotation<TreeTestMeta>(0).shouldBeTrue()
            mn.findParameterAnnotation<TreeTestMeta>(0)?.get<Int>("count") shouldBe 99
            mn.removeParameterAnnotation<TreeTestMeta>(0).shouldBeTrue()
            mn.hasParameterAnnotation<TreeTestMeta>(0).shouldBeFalse()

            cn.hasAnnotation<TreeTestMeta>().shouldBeTrue()
            val ann = cn.findAnnotation<TreeTestMeta>().shouldNotBeNull()
            ann["count"] shouldBe 7
            ann.get<Int>("count") shouldBe 7
            ann.get<RetentionPolicy>("policy") shouldBe RetentionPolicy.CLASS
            ann.get<EnumConstant>("policy") shouldBe EnumConstant.of<RetentionPolicy>("CLASS")
            ann.get<TypeDescriptor>("target") shouldBe TypeDescriptor.String
            ann.get<InternalName>("target") shouldBe InternalName.String
            ann.getList<String>("tags").shouldContainExactly("alpha", "beta")
            ann.getList<RetentionPolicy>("policies").shouldContainExactly(
                RetentionPolicy.SOURCE,
                RetentionPolicy.RUNTIME,
            )

            ann["count"] = 123
            ann.get<Int>("count") shouldBe 123
            cn.removeAnnotation<TreeTestMeta>().shouldBeTrue()
            cn.hasAnnotation<TreeTestMeta>().shouldBeFalse()

            val standalone =
                buildAnnotationNode<TreeTestMeta> {
                    "count" assign 5
                }
            standalone.get<Int>("count") shouldBe 5

            val cls = InMemoryClassLoader().defineAndVerify(cn.verifyBytecode())
            cls.getField("ANSWER").getInt(null) shouldBe 42
        }

        test("InsnTraversal and InsnMatcher reified, subscript, inline pattern, and match-range helpers") {
            val cn =
                buildClassNode(InternalName("dev/gateguardian/opkode/tree/test/MatcherErgonomics")) {
                    method(
                        "compute",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParameter(0)
                        push(1)
                        add<Int>()
                        push(2)
                        add<Int>()
                        push("ignored")
                        pop()
                        returnValue<Int>()
                    }
                }
            val method = cn.findMethod("compute").shouldNotBeNull()

            method.instructions.realInsnsOfType<LdcInsnNode>().toList() shouldHaveSize 1
            method.instructions.firstInsnOfTypeOrNull<LdcInsnNode> { it.cst == "ignored" }.shouldNotBeNull()

            // Remove LDC "ignored" + POP via inline findFirstMatch and removeRange(match)
            val deadLdc =
                method
                    .findFirstMatch {
                        ldc<String>()
                        insn<InsnNode> { it.opcode == Opcodes.POP }
                    }.shouldNotBeNull()
            method.instructions.removeRange(deadLdc)
            method.instructions.firstInsnOfTypeOrNull<LdcInsnNode>().shouldBeNull()

            // Inline findMatches + match["k"] + captureNodes<T> + replaceRange(match)
            val addMatches =
                method.findMatches {
                    capture("num") { intConstant() }
                    capture("op") { insn<InsnNode> { it.opcode == Opcodes.IADD } }
                }
            addMatches shouldHaveSize 2
            addMatches[0]["num"].intConstantOrNull() shouldBe 1
            addMatches[0].captureNodes<InsnNode>("op") shouldHaveSize 1

            method.instructions.replaceRange(addMatches[1]) {
                push(10)
                add<Int>()
            }

            // Mutation-safe forEachInsnOfType<T>
            var seenAddCount = 0
            method.instructions.forEachInsnOfType<InsnNode> { insn ->
                if (insn.opcode == Opcodes.IADD) {
                    seenAddCount++
                }
            }
            seenAddCount shouldBe 2

            val cls = InMemoryClassLoader().defineAndVerify(cn.verifyBytecode())
            cls.getMethod("compute", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 16

            // Check reified and non-generic defaulted matchers compile without overload ambiguity
            val callList =
                buildInsnList {
                    push("abc")
                    invokeVirtual(InternalName.String, "length", MethodDescriptor.of<Int>())
                }
            val lenMatch =
                callList
                    .findFirstMatch {
                        ldc<String>()
                        methodInsn<String>(Opcodes.INVOKEVIRTUAL, "length", MethodDescriptor.of<Int>())
                    }.shouldNotBeNull()
            lenMatch.captureNodeOrNull("missing").shouldBeNull()
            (lenMatch[1] is MethodInsnNode).shouldBeTrue()

            callList
                .findFirstMatch {
                    ldc()
                    methodInsn(Opcodes.INVOKEVIRTUAL)
                }.shouldNotBeNull()

            val newSbList =
                buildInsnList {
                    newObject(InternalName.of<StringBuilder>())
                    getStatic(InternalName.of<System>(), "out", TypeDescriptor.of<java.io.PrintStream>())
                    pop()
                    pop()
                }
            newSbList
                .findFirstMatch {
                    typeInsn<StringBuilder>(Opcodes.NEW)
                    fieldInsn<System, java.io.PrintStream>(Opcodes.GETSTATIC, "out")
                }.shouldNotBeNull()
            newSbList
                .findFirstMatch {
                    typeInsn(Opcodes.NEW)
                    fieldInsn(Opcodes.GETSTATIC)
                }.shouldNotBeNull()
        }
    })
