package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.add
import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.returnValue
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.verify
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.lang.annotation.RetentionPolicy
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.MethodInsnNode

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
                this["tags"] = arrayOf("alpha", "beta")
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
                    loadParam(0)
                    returnValue<String>()
                }
            mn.addParameterAnnotation<TreeTestMeta>(0) {
                this["count"] = 99
            }
            mn.hasParameterAnnotation<TreeTestMeta>(0).shouldBeTrue()
            mn.findParameterAnnotation<TreeTestMeta>(0)?.getTyped<Int>("count") shouldBe 99
            mn.removeParameterAnnotation<TreeTestMeta>(0).shouldBeTrue()
            mn.hasParameterAnnotation<TreeTestMeta>(0).shouldBeFalse()

            cn.hasAnnotation<TreeTestMeta>().shouldBeTrue()
            val ann = cn.findAnnotation<TreeTestMeta>().shouldNotBeNull()
            ann["count"] shouldBe 7
            ann.getTyped<Int>("count") shouldBe 7
            ann.getTyped<RetentionPolicy>("policy") shouldBe RetentionPolicy.CLASS
            ann.getTyped<EnumConstant>("policy") shouldBe EnumConstant.of<RetentionPolicy>("CLASS")
            ann.getTyped<TypeDescriptor>("target") shouldBe TypeDescriptor.String
            ann.getTyped<InternalName>("target") shouldBe InternalName.String
            ann.getTypedList<String>("tags").shouldContainExactly("alpha", "beta")
            ann.getTypedList<RetentionPolicy>("policies")
                .shouldContainExactly(
                    RetentionPolicy.SOURCE,
                    RetentionPolicy.RUNTIME,
                )

            ann["count"] = 123
            ann.getTyped<Int>("count") shouldBe 123
            cn.removeAnnotation<TreeTestMeta>().shouldBeTrue()
            cn.hasAnnotation<TreeTestMeta>().shouldBeFalse()

            val standalone =
                buildAnnotationNode<TreeTestMeta> {
                    this["count"] = 5
                }
            standalone.getTyped<Int>("count") shouldBe 5

            val cls = InMemoryClassLoader().defineAndVerify(cn.verify())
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
                        loadParam(0)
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
                    }
                    .shouldNotBeNull()
            method.instructions.removeRange(deadLdc)
            method.instructions.firstInsnOfTypeOrNull<LdcInsnNode>().shouldBeNull()

            // Inline findMatches + match["k"] + captureNodes<T> + replaceRange(match)
            val addMatches = method.findMatches {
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

            val cls = InMemoryClassLoader().defineAndVerify(cn.verify())
            cls.getMethod("compute", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 16

            // Check reified and non-generic defaulted matchers compile without overload ambiguity
            val callList = buildInsnList {
                push("abc")
                invokeVirtual(InternalName.String, "length", MethodDescriptor.of<Int>())
            }
            val lenMatch =
                callList
                    .findFirstMatch {
                        ldc<String>()
                        methodInsn<String>(Opcodes.INVOKEVIRTUAL, "length", MethodDescriptor.of<Int>())
                    }
                    .shouldNotBeNull()
            lenMatch.captureNodeOrNull("missing").shouldBeNull()
            (lenMatch[1] is MethodInsnNode).shouldBeTrue()

            callList
                .findFirstMatch {
                    ldc()
                    methodInsn(Opcodes.INVOKEVIRTUAL)
                }
                .shouldNotBeNull()

            val newSbList = buildInsnList {
                newObject(InternalName.of<StringBuilder>())
                getStatic(InternalName.of<System>(), "out", TypeDescriptor.of<java.io.PrintStream>())
                pop()
                pop()
            }
            newSbList
                .findFirstMatch {
                    typeInsn<StringBuilder>(Opcodes.NEW)
                    fieldInsn<System, java.io.PrintStream>(Opcodes.GETSTATIC, "out")
                }
                .shouldNotBeNull()
            newSbList
                .findFirstMatch {
                    typeInsn(Opcodes.NEW)
                    fieldInsn(Opcodes.GETSTATIC)
                }
                .shouldNotBeNull()
        }
    })
