package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.MethodRef
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.emit
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.emit.whileLoop
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.testfixtures.AccessFlagFixtures
import dev.gateguardian.opkode.tree.insn.MatchBoundary
import dev.gateguardian.opkode.tree.insn.RangePreservation
import dev.gateguardian.opkode.tree.insn.add
import dev.gateguardian.opkode.tree.insn.buildInsnList
import dev.gateguardian.opkode.tree.insn.constantValueOrNull
import dev.gateguardian.opkode.tree.insn.doubleConstantOrNull
import dev.gateguardian.opkode.tree.insn.findFirstMatch
import dev.gateguardian.opkode.tree.insn.findMatches
import dev.gateguardian.opkode.tree.insn.firstRealInsn
import dev.gateguardian.opkode.tree.insn.floatConstantOrNull
import dev.gateguardian.opkode.tree.insn.forEachRealInsn
import dev.gateguardian.opkode.tree.insn.insertBefore
import dev.gateguardian.opkode.tree.insn.insnPattern
import dev.gateguardian.opkode.tree.insn.intConstantOrNull
import dev.gateguardian.opkode.tree.insn.longConstantOrNull
import dev.gateguardian.opkode.tree.insn.nextRealInsn
import dev.gateguardian.opkode.tree.insn.previousRealInsn
import dev.gateguardian.opkode.tree.insn.realInsnCount
import dev.gateguardian.opkode.tree.insn.realInsns
import dev.gateguardian.opkode.tree.insn.removeRange
import dev.gateguardian.opkode.tree.insn.replace
import dev.gateguardian.opkode.tree.insn.replaceAllMatches
import dev.gateguardian.opkode.tree.insn.replaceRange
import dev.gateguardian.opkode.tree.insn.rewriteAllMatches
import dev.gateguardian.opkode.tree.insn.stringConstantOrNull
import dev.gateguardian.opkode.tree.node.buildClassNode
import dev.gateguardian.opkode.tree.node.findMethod
import dev.gateguardian.opkode.tree.node.toClassNode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FrameNode
import org.objectweb.asm.tree.JumpInsnNode
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.LineNumberNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.TryCatchBlockNode

class InsnAndMatcherSpec :
    FunSpec({
        test("forEachRealInsn, lambda mutations, and constant extractors work cleanly") {
            val insns =
                buildInsnList {
                    nop()
                    push(10)
                    nop()
                    push(32)
                    add(TypeDescriptor.Int)
                    returnValue(TypeDescriptor.Int)
                }
            insns.realInsnCount shouldBe 6

            insns.forEachRealInsn { node ->
                if (node.opcode == Opcodes.NOP) {
                    insns.remove(node)
                } else if (node.intConstantOrNull() == 10) {
                    insns.replace(node) { push(100) }
                }
            }
            insns.realInsnCount shouldBe 4
            insns.firstRealInsn?.intConstantOrNull() shouldBe 100

            val constants =
                buildInsnList {
                    push(1L)
                    push(99L)
                    push(2.0f)
                    push(3.5f)
                    push(1.0)
                    push(9.25)
                    push("hello")
                    pushNull()
                }.realInsns().toList()

            constants[0].longConstantOrNull() shouldBe 1L
            constants[1].longConstantOrNull() shouldBe 99L
            constants[2].floatConstantOrNull() shouldBe 2.0f
            constants[3].floatConstantOrNull() shouldBe 3.5f
            constants[4].doubleConstantOrNull() shouldBe 1.0
            constants[5].doubleConstantOrNull() shouldBe 9.25
            constants[6].stringConstantOrNull() shouldBe "hello"
            constants[6].constantValueOrNull() shouldBe "hello"
            constants[7].constantValueOrNull().shouldBeNull()
        }

        test("buildInsnList natively supports structured control flow (ifThenElse and whileLoop)") {
            val cn =
                buildClassNode(InternalName("dev/gateguardian/opkode/tree/test/TreeControlFlow")) {
                    defaultConstructor()
                }
            val mn =
                MethodNode(
                    (MethodAccess.Public + MethodAccess.Static).raw,
                    "sumUpTo",
                    "(I)I",
                    null,
                    null,
                )
            mn.instructions =
                buildInsnList {
                    // slot 0: n, slot 1: acc, slot 2: i
                    push(0)
                    store(1, TypeDescriptor.Int)
                    push(1)
                    store(2, TypeDescriptor.Int)
                    whileLoop(
                        condition = Condition.IntLe,
                        pushCondition = {
                            load(2, TypeDescriptor.Int)
                            load(0, TypeDescriptor.Int)
                        },
                    ) { _ ->
                        load(1, TypeDescriptor.Int)
                        load(2, TypeDescriptor.Int)
                        add(TypeDescriptor.Int)
                        store(1, TypeDescriptor.Int)
                        iinc(2, 1)
                    }
                    load(1, TypeDescriptor.Int)
                    ifThenElse(
                        Condition.GtZero,
                        thenBlock = {
                            load(1, TypeDescriptor.Int)
                            returnValue(TypeDescriptor.Int)
                        },
                        elseBlock = {
                            push(0)
                            returnValue(TypeDescriptor.Int)
                        },
                    )
                }
            cn.methods.add(mn)

            val verified = BytecodeVerifier.verifyClassNode(cn)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val sumUpTo = clazz.getMethod("sumUpTo", Int::class.javaPrimitiveType)
            sumUpTo.invoke(null, 5) shouldBe 15
            sumUpTo.invoke(null, 0) shouldBe 0
        }

        test("replaceRange and removeRange obey RangePreservation policies") {
            val className = InternalName("dev/gateguardian/opkode/tree/test/JumpRewrite")
            val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
            cw.visit(
                Opcodes.V1_8,
                (ClassAccess.Public + ClassAccess.Super).raw,
                className.value,
                null,
                "java/lang/Object",
                null,
            )
            val mv = cw.visitMethod((MethodAccess.Public + MethodAccess.Static).raw, "compute", "(Z)I", null, null)
            val targetLabel = Label()
            mv.visitCode()
            mv.emit {
                load(0, TypeDescriptor.Boolean)
                mv.visitJumpInsn(Opcodes.IFNE, targetLabel)
                push(1)
                returnValue(TypeDescriptor.Int)
                mv.visitLabel(targetLabel)
                mv.visitLineNumber(42, targetLabel)
                push(2)
                returnValue(TypeDescriptor.Int)
            }
            mv.visitMaxs(0, 0)
            mv.visitEnd()
            cw.visitEnd()

            val cn = cw.toByteArray().toClassNode()
            val method = cn.findMethod("compute").shouldNotBeNull()
            val pushOne =
                method.instructions.firstRealInsn!!
                    .nextRealInsn!!
                    .nextRealInsn!!
            val retOne = pushOne.nextRealInsn!!
            val pushTwo = retOne.nextRealInsn!!
            pushOne.intConstantOrNull() shouldBe 1
            pushTwo.intConstantOrNull() shouldBe 2
            pushTwo.previousRealInsn shouldBe retOne

            method.instructions.replaceRange(
                first = pushOne,
                last = pushTwo,
                preservation = RangePreservation.LabelsAndFrames,
            ) {
                push(99)
                returnValue(TypeDescriptor.Int)
            }

            val retNode = method.instructions.last!!
            method.instructions.insertBefore(retNode) {
                push(77)
            }

            val verified = BytecodeVerifier.verifyClassNode(cn)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val compute = clazz.getMethod("compute", Boolean::class.javaPrimitiveType)
            compute.invoke(null, false) shouldBe 99
            compute.invoke(null, true) shouldBe 77

            // Test removeRange with LabelsOnly vs None
            val rangeList =
                buildInsnList {
                    push(1)
                    push(2)
                }
            rangeList.insert(rangeList.first, LabelNode())
            rangeList.insert(rangeList.first, FrameNode(Opcodes.F_SAME, 0, null, 0, null))
            rangeList.removeRange(rangeList.first!!, rangeList.last!!, RangePreservation.LabelsOnly)
            rangeList.toArray().any { it is FrameNode } shouldBe false
            rangeList.toArray().any { it is LabelNode } shouldBe true
            rangeList.realInsnCount shouldBe 0
        }

        test("InsnMatcher 2.0 supports named captures, null-skipping replaceAllMatches, and rewriteAllMatches") {
            val bridgeNode = AccessFlagFixtures.genericBridgeSubClass().toClassNode()
            val throwsMethod = bridgeNode.findMethod("alwaysThrows").shouldNotBeNull()
            val uoeCtor =
                MethodRef(
                    InternalName.UnsupportedOperationException,
                    "<init>",
                    MethodDescriptor.void(TypeDescriptor.String),
                )
            val throwPattern =
                insnPattern {
                    typeInsn(Opcodes.NEW, InternalName.UnsupportedOperationException)
                    opcode(Opcodes.DUP)
                    capture("msg") {
                        stringConstant()
                    }
                    capture("tail") {
                        methodInsn(uoeCtor, Opcodes.INVOKESPECIAL)
                        opcode(Opcodes.ATHROW)
                    }
                }
            val throwMatch = throwsMethod.findFirstMatch(throwPattern).shouldNotBeNull()
            throwMatch.size shouldBe 5
            throwMatch.capture<LdcInsnNode>("msg").cst shouldBe "not implemented"
            throwMatch.captureNodes("tail") shouldHaveSize 2
            (throwMatch.captureNodes("tail")[0] as MethodInsnNode).name shouldBe "<init>"
            throwMatch.captureOrNull<MethodInsnNode>("msg").shouldBeNull()
            shouldThrow<IllegalStateException> { throwMatch.captureNode("tail") }

            val className = InternalName("dev/gateguardian/opkode/tree/test/PeepholeSample")
            val cn = ClassNode()
            cn.version = Opcodes.V1_8
            cn.access = (ClassAccess.Public + ClassAccess.Super).raw
            cn.name = className.value
            cn.superName = InternalName.Object.value

            val mn = MethodNode((MethodAccess.Public + MethodAccess.Static).raw, "calc", "(I)I", null, null)
            mn.instructions =
                buildInsnList {
                    load(0, TypeDescriptor.Int)
                    val l1 = Label()
                    mv.visitLabel(l1)
                    mv.visitLineNumber(10, l1)
                    push(1)
                    add(TypeDescriptor.Int)
                    val l2 = Label()
                    mv.visitLabel(l2)
                    push(2)
                    add(TypeDescriptor.Int)
                    returnValue(TypeDescriptor.Int)
                }
            cn.methods.add(mn)

            val addConst =
                insnPattern {
                    capture("c") { intConstant() }
                    opcode(Opcodes.IADD)
                }
            mn.findMatches(addConst) shouldHaveSize 2

            // Skip matching +1, only replace +2 -> +10
            val skipped =
                mn.replaceAllMatches(addConst) { match ->
                    val k = match.captureNode("c").intConstantOrNull()!!
                    if (k == 1) {
                        null
                    } else {
                        buildInsnList {
                            push(10)
                            add(TypeDescriptor.Int)
                        }
                    }
                }
            skipped shouldBe 1

            // Now rewrite remaining +1 -> +5 using rewriteAllMatches
            val rewritten =
                mn.rewriteAllMatches(addConst) { match ->
                    val k = match.captureNode("c").intConstantOrNull()!!
                    if (k == 1) {
                        push(5)
                        add(TypeDescriptor.Int)
                    } else {
                        push(k)
                        add(TypeDescriptor.Int)
                    }
                }
            rewritten shouldBe 2

            val verified = BytecodeVerifier.verifyClassNode(cn)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("calc", Int::class.javaPrimitiveType).invoke(null, 12) shouldBe 27
        }

        test("InsnMatcher MatchBoundary distinguishes BasicBlock, Label, and Unrestricted") {
            val pattern =
                insnPattern {
                    intConstant(0)
                    opcode(Opcodes.IADD)
                }

            val debugLabel = LabelNode()
            val jumpTarget = LabelNode()
            val frameNode = FrameNode(Opcodes.F_SAME, 0, null, 0, null)
            val mn =
                MethodNode((MethodAccess.Public + MethodAccess.Static).raw, "split", "(I)I", null, null).apply {
                    instructions.apply {
                        add { load(0, TypeDescriptor.Int) }
                        add { push(0) }
                        add(debugLabel)
                        add(LineNumberNode(42, debugLabel))
                        add { add(TypeDescriptor.Int) }
                        add(JumpInsnNode(Opcodes.GOTO, jumpTarget))
                        add { push(0) }
                        add(jumpTarget)
                        add(frameNode)
                        add {
                            add(TypeDescriptor.Int)
                            returnValue(TypeDescriptor.Int)
                        }
                    }
                }

            mn.instructions.findMatches(pattern).shouldBeEmpty()
            mn.instructions.findMatches(pattern, boundary = MatchBoundary.Unrestricted) shouldHaveSize 2

            mn.findMatches(pattern) shouldHaveSize 1
            mn.findMatches(pattern, boundary = MatchBoundary.Unrestricted) shouldHaveSize 2
            mn.replaceAllMatches(pattern) {
                buildInsnList {
                    push(1)
                    add(TypeDescriptor.Int)
                }
            } shouldBe 1

            val tryStart = LabelNode()
            val tryEnd = LabelNode()
            val tryHandler = LabelNode()
            val tryMn =
                MethodNode(Opcodes.ACC_PUBLIC, "guarded", "()V", null, null).apply {
                    tryCatchBlocks.add(TryCatchBlockNode(tryStart, tryEnd, tryHandler, "java/lang/Throwable"))
                    instructions.apply {
                        add { push(0) }
                        add(tryStart)
                        add { pop() }
                        add(tryEnd)
                        add { returnVoid() }
                        add(tryHandler)
                        add {
                            pop()
                            returnVoid()
                        }
                    }
                }
            val pushPop =
                insnPattern {
                    intConstant(0)
                    opcode(Opcodes.POP)
                }
            tryMn.findFirstMatch(pushPop).shouldBeNull()
            tryMn.findFirstMatch(pushPop, boundary = MatchBoundary.Unrestricted).shouldNotBeNull()
        }
    })
