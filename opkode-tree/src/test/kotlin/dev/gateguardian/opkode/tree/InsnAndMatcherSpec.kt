package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.Comparison
import dev.gateguardian.opkode.emit
import dev.gateguardian.opkode.ifThenElse
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.type
import dev.gateguardian.opkode.testfixtures.AccessFlagFixtures
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.tryCatch
import dev.gateguardian.opkode.util.BytecodeVerifier
import dev.gateguardian.opkode.whileLoop
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.FrameNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.IntInsnNode
import org.objectweb.asm.tree.JumpInsnNode
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.LineNumberNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.TryCatchBlockNode

class InsnAndMatcherSpec :
    FunSpec({
        test("transform edits only the requested overload and counts non-overlapping removals") {
            val descriptor = MethodDescriptor("()I")
            val access = MethodAccess.Public + MethodAccess.Static
            val source =
                buildClassNode(InternalName("example/Edit")) {
                        method("value", descriptor, access) {
                            nop()
                            nop()
                            push(42)
                            returnValue()
                        }
                        method("value", MethodDescriptor("(I)I"), access) {
                            nop()
                            loadParam(0)
                            returnValue()
                        }
                    }
                    .toByteArray()
            val nops = insnPattern { opcode(Opcodes.NOP) }
            val result = source.transform {
                shouldThrow<IllegalArgumentException> { modifyMethod("value") {} }
                val missing = shouldThrow<NoSuchElementException> { modifyMethod("absent", descriptor) {} }
                missing.message shouldBe "example/Edit must declare absent()I"
                modifyMethod("value", descriptor) {
                    removeAllMatches(nops) shouldBe 2
                    removeAllMatches(nops) shouldBe 0
                }
            }
            val methods = result.toClassNode().findMethods("value")
            methods.first().instructions.realInsnCount shouldBe 2
            methods.last().instructions.removeAllMatches(nops) shouldBe 1
            val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(result))
            clazz.getMethod("value").invoke(null) shouldBe 42
            clazz.getMethod("value", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 5
        }

        test("transform rejects pre-Java 6 input before editing") {
            val writer = ClassWriter(0)
            writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "example/Legacy", null, "java/lang/Object", null)
            writer.visitEnd()
            shouldThrow<IllegalArgumentException> { writer.toByteArray().transform { error("unexpected edit") } }
        }

        test("forEachRealInsn, lambda mutations, and constant extractors work cleanly") {
            val insns = buildInsnList {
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

            val constants = buildInsnList {
                push(1L)
                push(99L)
                push(2.0f)
                push(3.5f)
                push(1.0)
                push(9.25)
                push("hello")
                pushNull()
            }
                .realInsns()
                .toList()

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
            mn.instructions = buildInsnList {
                // slot 0: n, slot 1: acc, slot 2: i
                push(0)
                store(1, TypeDescriptor.Int)
                push(1)
                store(2, TypeDescriptor.Int)
                whileLoop(
                    comparison = Comparison.Le,
                    type = type<Int>(),
                    condition = {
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
                    Comparison.Gt,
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

            val verified = BytecodeVerifier.verify(cn)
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
            val pushOne = method.instructions.firstRealInsn!!.nextRealInsn!!.nextRealInsn!!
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

            val verified = BytecodeVerifier.verify(cn)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val compute = clazz.getMethod("compute", Boolean::class.javaPrimitiveType)
            compute.invoke(null, false) shouldBe 99
            compute.invoke(null, true) shouldBe 77

            // Test removeRange with LabelsOnly vs None
            val rangeList = buildInsnList {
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
            val uoeName = InternalName.of<UnsupportedOperationException>()
            val uoeCtor =
                MethodRef(
                    uoeName,
                    "<init>",
                    MethodDescriptor.void(listOf(TypeDescriptor.String)),
                )
            val throwPattern = insnPattern {
                typeInsn(Opcodes.NEW, uoeName)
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
            mn.instructions = buildInsnList {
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

            val addConst = insnPattern {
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

            val verified = BytecodeVerifier.verify(cn)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("calc", Int::class.javaPrimitiveType).invoke(null, 12) shouldBe 27
        }

        test("InsnMatcher MatchBoundary distinguishes BasicBlock, Label, and Unrestricted") {
            val pattern = insnPattern {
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
            val pushPop = insnPattern {
                intConstant(0)
                opcode(Opcodes.POP)
            }
            tryMn.findFirstMatch(pushPop).shouldBeNull()
            tryMn.findFirstMatch(pushPop, boundary = MatchBoundary.Unrestricted).shouldNotBeNull()
        }

        test("InsnList and MethodNode mutations merge declared try/catch blocks") {
            val tcbs = mutableListOf<TryCatchBlockNode>()
            val insns =
                InsnList().apply {
                    add { push(0) }
                    add(tcbs) {
                        tryCatch<java.io.IOException>({ pop() }, { pop() })
                    }
                    add { returnVoid() }
                }
            tcbs shouldHaveSize 1
            tcbs[0].type shouldBe "java/io/IOException"
            insns.realInsnCount shouldBe 5

            val mn = MethodNode(Opcodes.ACC_PUBLIC, "guarded", "()V", null, null)
            mn.addInsns { push(0) }
            mn.insertInsnsBefore(mn.instructions.first) { nop() }
            mn.instructions.first.opcode shouldBe Opcodes.NOP

            mn.replaceInsn(mn.instructions.last) {
                tryCatch<IllegalStateException>({ pop() }, { pop() })
            }
            mn.tryCatchBlocks shouldHaveSize 1
            mn.tryCatchBlocks[0].type shouldBe "java/lang/IllegalStateException"

            shouldThrow<IllegalArgumentException> {
                buildInsnList {
                    tryCatch<java.io.IOException>({ pop() }, { pop() })
                }
            }
            shouldThrow<IllegalArgumentException> {
                InsnList().add {
                    tryCatch<java.io.IOException>({ pop() }, { pop() })
                }
            }
        }

        test("emit(node) splices prebuilt nodes and InsnLists into emit streams") {
            val fragment = buildInsnList {
                push(7)
                pop()
            }
            val mn = MethodNode(Opcodes.ACC_PUBLIC, "m", "()V", null, null)
            mn.emit {
                push(1)
                emit(LdcInsnNode("spliced"))
                emit(fragment)
                push(2)
            }

            mn.instructions.map { it.opcode } shouldBe
                listOf(
                    Opcodes.ICONST_1,
                    Opcodes.LDC,
                    Opcodes.BIPUSH,
                    Opcodes.POP,
                    Opcodes.ICONST_2,
                )
            (mn.instructions[1] as LdcInsnNode).cst shouldBe "spliced"
            fragment.size() shouldBe 2
        }

        test("labelNode bridges visitor labels to their inserted LabelNode") {
            val mn = MethodNode(Opcodes.ACC_PUBLIC, "m", "()V", null, null)
            val target = Label()
            mn.emit {
                goto(target)
                markLabel(target)
                returnVoid()
            }

            target.labelNode shouldBe mn.instructions[1]
            target.labelNode shouldBe target.labelNode

            val fresh = Label()
            fresh.labelNode.label shouldBe fresh
        }

        test("methodRef/fieldRef lift member nodes and toHandle dispatches on opcode") {
            val cn = ClassNode().apply { name = "a/B" }
            val fn = FieldNode(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "COUNT", "I", null, null)
            val mn = MethodNode(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "total", "()I", null, null)

            fn.fieldRef(cn) shouldBe FieldRef(InternalName("a/B"), "COUNT", TypeDescriptor.Int)
            mn.methodRef(cn) shouldBe MethodRef(InternalName("a/B"), "total", MethodDescriptor("()I"))

            MethodInsnNode(Opcodes.INVOKEVIRTUAL, "a/B", "m", "()V", false).toHandle() shouldBe
                Handle(Opcodes.H_INVOKEVIRTUAL, "a/B", "m", "()V", false)
            MethodInsnNode(Opcodes.INVOKESPECIAL, "a/B", "<init>", "()V", false).toHandle() shouldBe
                Handle(Opcodes.H_NEWINVOKESPECIAL, "a/B", "<init>", "()V", false)
            FieldInsnNode(Opcodes.GETSTATIC, "a/B", "COUNT", "I").toHandle() shouldBe
                Handle(Opcodes.H_GETSTATIC, "a/B", "COUNT", "I", false)

            shouldThrow<IllegalArgumentException> {
                MethodInsnNode(Opcodes.NOP, "a/B", "m", "()V", false).toHandle()
            }
        }

        test("pushInsn picks the most compact constant encoding") {
            (pushInsn(-1) as InsnNode).opcode shouldBe Opcodes.ICONST_M1
            (pushInsn(5) as InsnNode).opcode shouldBe Opcodes.ICONST_5
            (pushInsn(127) as IntInsnNode).opcode shouldBe Opcodes.BIPUSH
            (pushInsn(128) as IntInsnNode).opcode shouldBe Opcodes.SIPUSH
            (pushInsn(40000) as LdcInsnNode).cst shouldBe 40000
            (pushInsn(0L) as InsnNode).opcode shouldBe Opcodes.LCONST_0
            (pushInsn(1L) as InsnNode).opcode shouldBe Opcodes.LCONST_1
            (pushInsn(2f) as InsnNode).opcode shouldBe Opcodes.FCONST_2
            (pushInsn(-0.0f) as LdcInsnNode).cst shouldBe -0.0f
            (pushInsn(0.0) as InsnNode).opcode shouldBe Opcodes.DCONST_0
            (pushInsn(-0.0) as LdcInsnNode).cst shouldBe -0.0
        }
    })
