package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.type
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class ControlFlowSpec :
    FunSpec({
        test("failed cases leave their keys available for retry") {
            val scope = IntSwitchScope<CodeEmitter>()
            scope.case(3) {}
            shouldThrow<IllegalArgumentException> { scope.case(1..3) {} }
            shouldThrow<IllegalArgumentException> { scope.case(1, 1) {} }
            scope.case(sequenceOf(1, 2).constrainOnce().asIterable()) {}
            scope.cases.size shouldBe 2
            scope.keyToLabel.keys shouldBe setOf(1, 2, 3)
        }

        test("untyped control flow preserves custom emitter receivers") {
            val visitor = object : MethodVisitor(Opcodes.ASM9) {}
            val custom =
                object : CodeEmitter by CodeEmitter(visitor) {
                    fun pushFlag() = push(true)
                }
            custom.pushFlag()
            custom.ifThen(Comparison.IsTrue) {
                pushFlag()
                ifThenElse(Comparison.IsTrue, thenBlock = { pushFlag() }, elseBlock = { pushFlag() })
                pop()
            }
            custom.whileLoop(condition = { pushFlag() }) { loop ->
                doWhileLoop(body = { nop() }, condition = { pushFlag() })
                loop.breakLoop()
            }
        }

        test("ifThen, ifThenElse, and Comparison.not() handle conditionals, abrupt returns, nulls, longs, doubles") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/BranchSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method(
                        "max",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        loadParam(0)
                        loadParam(1)
                        ifThenElse(
                            Comparison.Gt,
                            TypeDescriptor.Int,
                            thenBlock = {
                                loadParam(0)
                                returnValue(TypeDescriptor.Int)
                            },
                            elseBlock = {
                                loadParam(1)
                                returnValue(TypeDescriptor.Int)
                            },
                        )
                    }

                    method(
                        "labelOrDefault",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        staticPublic,
                    ) {
                        loadParam(0)
                        ifThenElse(
                            !Comparison.IsNull,
                            thenBlock = { loadParam(0) },
                            elseBlock = { push("default") },
                        )
                        returnValue(TypeDescriptor.String)
                    }

                    method(
                        "clampPositive",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val x = param(0)
                        load(x)
                        ifThen(Comparison.Lt) {
                            push(0)
                            store(x)
                        }
                        load(x)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "isGreaterThanZero",
                        MethodDescriptor.of(TypeDescriptor.Boolean, TypeDescriptor.Double),
                        staticPublic,
                    ) {
                        loadParam(0)
                        push(0.0)
                        compareDouble(nanGreater = false)
                        ifThenElse(
                            Comparison.Gt,
                            thenBlock = { push(true) },
                            elseBlock = { push(false) },
                        )
                        returnValue(TypeDescriptor.Boolean)
                    }

                    method(
                        "compareLongs",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Long, TypeDescriptor.Long),
                        staticPublic,
                    ) {
                        loadParam(0)
                        loadParam(1)
                        compareLong()
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            collectMethodOpcodes(verified, "max").count { it == Opcodes.GOTO } shouldBe 0

            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val max = clazz.getMethod("max", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            max.invoke(null, 10, 3) shouldBe 10
            max.invoke(null, 2, 9) shouldBe 9

            val labelOrDefault = clazz.getMethod("labelOrDefault", String::class.java)
            labelOrDefault.invoke(null, "hi") shouldBe "hi"
            labelOrDefault.invoke(null, null) shouldBe "default"

            val clampPositive = clazz.getMethod("clampPositive", Int::class.javaPrimitiveType)
            clampPositive.invoke(null, -5) shouldBe 0
            clampPositive.invoke(null, 7) shouldBe 7

            val isGtZero = clazz.getMethod("isGreaterThanZero", Double::class.javaPrimitiveType)
            isGtZero.invoke(null, 1.5) shouldBe true
            isGtZero.invoke(null, -1.5) shouldBe false
            isGtZero.invoke(null, Double.NaN) shouldBe false

            val cmpLongs = clazz.getMethod("compareLongs", Long::class.javaPrimitiveType, Long::class.javaPrimitiveType)
            cmpLongs.invoke(null, 100L, 50L) shouldBe 1
            cmpLongs.invoke(null, 50L, 50L) shouldBe 0
            cmpLongs.invoke(null, 10L, 50L) shouldBe -1
        }

        test("loop, whileLoop, and doWhileLoop support break and continue") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/LoopSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method("earlyReturn", MethodDescriptor.of(TypeDescriptor.Int), staticPublic) {
                        doWhileLoop(
                            Comparison.Lt,
                            type<Int>(),
                            body = {
                                push(42)
                                returnValue()
                            },
                            condition = { error("Unreachable condition") },
                        )
                    }

                    method(
                        "sumOddsUpTo",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val limit = param(0)
                        val i = newLocal(TypeDescriptor.Int)
                        val sum = newLocal(TypeDescriptor.Int)
                        push(0)
                        store(i)
                        push(0)
                        store(sum)

                        loop { loop ->
                            iinc(i, 1)
                            load(i)
                            load(limit)
                            loop.breakIf(Comparison.Gt, type<Int>())

                            load(i)
                            push(1)
                            bitAnd(TypeDescriptor.Int)
                            push(0)
                            loop.continueIf(Comparison.Eq, type<Int>())

                            load(sum)
                            load(i)
                            add(TypeDescriptor.Int)
                            store(sum)
                        }

                        load(sum)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "factorial",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val n = param(0)
                        val acc = newLocal(TypeDescriptor.Int)
                        push(1)
                        store(acc)

                        whileLoop(
                            comparison = Comparison.Gt,
                            condition = { load(n) },
                        ) { _ ->
                            load(acc)
                            load(n)
                            mul(TypeDescriptor.Int)
                            store(acc)
                            iinc(n, -1)
                        }

                        load(acc)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "countAtLeastOnce",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val cur = param(0)
                        val steps = newLocal(TypeDescriptor.Int)
                        push(0)
                        store(steps)

                        doWhileLoop(
                            comparison = Comparison.Lt,
                            body = { _ ->
                                iinc(steps, 1)
                                iinc(cur, 1)
                            },
                            condition = { load(cur) },
                        )

                        load(steps)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "countdownSteps",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val n = param(0)
                        val i = newLocal(TypeDescriptor.Int)
                        val steps = newLocal(TypeDescriptor.Int)
                        push(0)
                        store(i)
                        push(0)
                        store(steps)

                        doWhileLoop(
                            comparison = Comparison.Lt,
                            type = type<Int>(),
                            body = { _ ->
                                iinc(i, 1)
                                iinc(steps, 1)
                            },
                            condition = {
                                load(i)
                                load(n)
                            },
                        )

                        load(steps)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            clazz.getMethod("earlyReturn").invoke(null) shouldBe 42
            clazz.getMethod("sumOddsUpTo", Int::class.javaPrimitiveType).invoke(null, 7) shouldBe 16
            clazz.getMethod("factorial", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 120
            clazz.getMethod("factorial", Int::class.javaPrimitiveType).invoke(null, 0) shouldBe 1

            val count = clazz.getMethod("countAtLeastOnce", Int::class.javaPrimitiveType)
            count.invoke(null, 5) shouldBe 1
            count.invoke(null, -3) shouldBe 3

            val countdown = clazz.getMethod("countdownSteps", Int::class.javaPrimitiveType)
            countdown.invoke(null, 5) shouldBe 5
            countdown.invoke(null, 0) shouldBe 1
        }

        test("intSwitch selects TABLESWITCH vs LOOKUPSWITCH, handles multi-keys, empty, and no-default") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/SwitchSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method("denseSwitch", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int), staticPublic) {
                        val out = newLocal(TypeDescriptor.Int)
                        push(-1)
                        store(out)

                        loadParam(0)
                        intSwitch {
                            case(0) {
                                push(10)
                                store(out)
                            }
                            case(1, 2) {
                                push(20)
                                store(out)
                            }
                            case(4) {
                                push(40)
                                store(out)
                            }
                        }

                        load(out)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "sparseSwitch",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        loadParam(0)
                        intSwitch {
                            case(Int.MIN_VALUE) {
                                push("min")
                                returnValue(TypeDescriptor.String)
                            }
                            case(100) {
                                push("hundred")
                                returnValue(TypeDescriptor.String)
                            }
                            case(Int.MAX_VALUE) {
                                push("max")
                                returnValue(TypeDescriptor.String)
                            }
                            default {
                                push("other")
                                returnValue(TypeDescriptor.String)
                            }
                        }
                    }

                    method("emptySwitch", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int), staticPublic) {
                        loadParam(0)
                        intSwitch {
                            default { push(99) }
                        }
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            collectMethodOpcodes(verified, "denseSwitch")
                .filter {
                    it == Opcodes.TABLESWITCH || it == Opcodes.LOOKUPSWITCH
                }
                .shouldContainExactly(Opcodes.TABLESWITCH)

            collectMethodOpcodes(verified, "sparseSwitch")
                .filter {
                    it == Opcodes.TABLESWITCH || it == Opcodes.LOOKUPSWITCH
                }
                .shouldContainExactly(Opcodes.LOOKUPSWITCH)

            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val dense = clazz.getMethod("denseSwitch", Int::class.javaPrimitiveType)
            dense.invoke(null, 0) shouldBe 10
            dense.invoke(null, 1) shouldBe 20
            dense.invoke(null, 2) shouldBe 20
            dense.invoke(null, 3) shouldBe -1
            dense.invoke(null, 4) shouldBe 40

            val sparse = clazz.getMethod("sparseSwitch", Int::class.javaPrimitiveType)
            sparse.invoke(null, Int.MIN_VALUE) shouldBe "min"
            sparse.invoke(null, 100) shouldBe "hundred"
            sparse.invoke(null, Int.MAX_VALUE) shouldBe "max"
            sparse.invoke(null, 7) shouldBe "other"

            clazz.getMethod("emptySwitch", Int::class.javaPrimitiveType).invoke(null, 123) shouldBe 99
        }

        test("backward jumps with markLabel restore reachability so nested control flow emits trailing GOTOs") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/BackwardJumpSample")
            val bytes =
                emitClass(className) {
                    method(
                        "accumulate",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        val limit = param(0)
                        val i = newLocal(TypeDescriptor.Int)
                        val sum = newLocal(TypeDescriptor.Int)
                        val testLabel = newLabel()
                        val bodyLabel = label("body")

                        push(0)
                        store(i)
                        push(0)
                        store(sum)
                        goto(testLabel)

                        markLabel(bodyLabel)
                        load(i)
                        push(1)
                        bitAnd(TypeDescriptor.Int)
                        ifThenElse(
                            Comparison.Ne,
                            thenBlock = {
                                load(sum)
                                push(10)
                                add(TypeDescriptor.Int)
                                store(sum)
                            },
                            elseBlock = {
                                load(sum)
                                push(1)
                                add(TypeDescriptor.Int)
                                store(sum)
                            },
                        )
                        iinc(i, 1)

                        markLabel(testLabel)
                        load(i)
                        load(limit)
                        jumpIfCompare(Comparison.Lt, TypeDescriptor.Int, bodyLabel)

                        load(sum)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("accumulate", Int::class.javaPrimitiveType).invoke(null, 4) shouldBe 22
        }

        test("block emits an escapable region exited via goto(exit)") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/BlockExitSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method("pick", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int), staticPublic) {
                        val result = newLocal(TypeDescriptor.Int)
                        push(0)
                        store(result)
                        block { exit ->
                            loadParam(0)
                            jumpIf(Comparison.Ne, exit)
                            push(1)
                            store(result)
                        }
                        load(result)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val pick = clazz.getMethod("pick", Int::class.javaPrimitiveType)
            pick.invoke(null, 0) shouldBe 1
            pick.invoke(null, 5) shouldBe 0
        }
    })

private fun collectMethodOpcodes(
    bytecode: ByteArray,
    methodName: String,
): List<Int> {
    val opcodes = ArrayList<Int>()
    ClassReader(bytecode)
        .accept(
            object : ClassVisitor(Opcodes.ASM9) {
                override fun visitMethod(
                    access: Int,
                    name: String,
                    descriptor: String,
                    signature: String?,
                    exceptions: Array<out String>?,
                ): MethodVisitor? {
                    if (name != methodName) {
                        return null
                    }
                    return object : MethodVisitor(Opcodes.ASM9) {
                        override fun visitInsn(opcode: Int) {
                            opcodes += opcode
                        }

                        override fun visitJumpInsn(
                            opcode: Int,
                            label: Label,
                        ) {
                            opcodes += opcode
                        }

                        override fun visitTableSwitchInsn(
                            min: Int,
                            max: Int,
                            dflt: Label,
                            vararg labels: Label,
                        ) {
                            opcodes += Opcodes.TABLESWITCH
                        }

                        override fun visitLookupSwitchInsn(
                            dflt: Label,
                            keys: IntArray,
                            labels: Array<out Label>,
                        ) {
                            opcodes += Opcodes.LOOKUPSWITCH
                        }
                    }
                }
            },
            0,
        )
    return opcodes
}
