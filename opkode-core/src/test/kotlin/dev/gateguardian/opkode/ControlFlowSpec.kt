package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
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
        test("ifThen, ifThenElse, and Condition.not() handle conditionals, abrupt returns, nulls, longs, doubles") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/BranchSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method(
                        "max",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        loadParameter(0)
                        loadParameter(1)
                        ifThenElse(
                            Condition.IntGt,
                            thenBlock = {
                                loadParameter(0)
                                returnValue(TypeDescriptor.Int)
                            },
                            elseBlock = {
                                loadParameter(1)
                                returnValue(TypeDescriptor.Int)
                            },
                        )
                    }

                    method(
                        "labelOrDefault",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        staticPublic,
                    ) {
                        loadParameter(0)
                        ifThenElse(
                            !Condition.IsNull,
                            thenBlock = { loadParameter(0) },
                            elseBlock = { push("default") },
                        )
                        returnValue(TypeDescriptor.String)
                    }

                    method(
                        "clampPositive",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val x = parameter(0)
                        load(x)
                        ifThen(Condition.LtZero) {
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
                        loadParameter(0)
                        push(0.0)
                        compareDouble(nanGreater = false)
                        ifThenElse(
                            Condition.GtZero,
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
                        loadParameter(0)
                        loadParameter(1)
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

        test("tryCatch (stack-top) and tryCatchLocal / catchLocal handle single, multi-handler, and uncaught") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/TryCatchSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static
            val iae = InternalName("java/lang/IllegalArgumentException")
            val ise = InternalName("java/lang/IllegalStateException")

            val bytes =
                emitClass(className) {
                    method("classify", MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int), staticPublic) {
                        val result = newLocal(TypeDescriptor.String)
                        tryCatch {
                            tryBlock {
                                loadParameter(0)
                                intSwitch {
                                    case(1) {
                                        construct(iae)
                                        throwException()
                                    }
                                    case(2) {
                                        construct(ise)
                                        throwException()
                                    }
                                    case(3) {
                                        construct(InternalName.of<UnsupportedOperationException>())
                                        throwException()
                                    }
                                    default {
                                        push("ok")
                                        store(result)
                                    }
                                }
                            }
                            catch(iae) {
                                pop()
                                push("caught-iae")
                                store(result)
                            }
                            catchLocal(ise, "iseEx") { _ ->
                                push("caught-ise")
                                store(result)
                            }
                            catchAllLocal("anyEx") { ex ->
                                load(ex)
                                invokeVirtual(
                                    InternalName.Object,
                                    "getClass",
                                    MethodDescriptor.of(TypeDescriptor.Class),
                                )
                                invokeVirtual(
                                    InternalName.Class,
                                    "getSimpleName",
                                    MethodDescriptor.of(TypeDescriptor.String),
                                )
                                store(result)
                            }
                        }
                        load(result)
                        returnValue(TypeDescriptor.String)
                    }

                    method("uncaughtPassesThrough", MethodDescriptor.of(TypeDescriptor.Int), staticPublic) {
                        tryCatch {
                            tryBlock {
                                construct(ise)
                                throwException()
                            }
                            catchLocal(iae) { _ ->
                                push(1)
                                returnValue(TypeDescriptor.Int)
                            }
                        }
                        push(0)
                        returnValue(TypeDescriptor.Int)
                    }

                    method("stackTopSingleCatch", MethodDescriptor.of(TypeDescriptor.String), staticPublic) {
                        tryCatch(
                            exceptionType = ise,
                            tryBlock = {
                                construct(ise, MethodDescriptor.void(listOf(TypeDescriptor.String))) {
                                    push("stack-msg")
                                }
                                throwException()
                            },
                            catchBlock = {
                                // Caught exception is directly on top of the stack
                                invokeVirtual(
                                    InternalName.Throwable,
                                    "getMessage",
                                    MethodDescriptor.of(TypeDescriptor.String),
                                )
                                returnValue(TypeDescriptor.String)
                            },
                        )
                        push("none")
                        returnValue(TypeDescriptor.String)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            val classify = clazz.getMethod("classify", Int::class.javaPrimitiveType)
            classify.invoke(null, 0) shouldBe "ok"
            classify.invoke(null, 1) shouldBe "caught-iae"
            classify.invoke(null, 2) shouldBe "caught-ise"
            classify.invoke(null, 3) shouldBe "UnsupportedOperationException"

            val uncaught = clazz.getMethod("uncaughtPassesThrough")
            val thrown = shouldThrow<java.lang.reflect.InvocationTargetException> { uncaught.invoke(null) }
            (thrown.cause is IllegalStateException) shouldBe true

            clazz.getMethod("stackTopSingleCatch").invoke(null) shouldBe "stack-msg"

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadCatchArray1")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock { returnVoid() }
                            catch(InternalName("[I")) { pop() }
                        }
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadCatchArray2")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch(
                            exceptionType = InternalName("[Ljava/lang/Exception;"),
                            tryBlock = { returnVoid() },
                            catchBlock = { pop() },
                        )
                    }
                }
            }
        }

        test("loop, whileLoop, and doWhileLoop support break and continue") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/LoopSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method(
                        "sumOddsUpTo",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val limit = parameter(0)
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
                            loop.breakIf(Condition.IntGt)

                            load(i)
                            push(1)
                            bitAnd(TypeDescriptor.Int)
                            loop.continueIf(Condition.EqZero)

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
                        val n = parameter(0)
                        val acc = newLocal(TypeDescriptor.Int)
                        push(1)
                        store(acc)

                        whileLoop(
                            condition = Condition.GtZero,
                            pushCondition = { load(n) },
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
                        val cur = parameter(0)
                        val steps = newLocal(TypeDescriptor.Int)
                        push(0)
                        store(steps)

                        doWhileLoop(
                            condition = Condition.LtZero,
                            body = { _ ->
                                iinc(steps, 1)
                                iinc(cur, 1)
                            },
                            pushCondition = { load(cur) },
                        )

                        load(steps)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            clazz.getMethod("sumOddsUpTo", Int::class.javaPrimitiveType).invoke(null, 7) shouldBe 16
            clazz.getMethod("factorial", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 120
            clazz.getMethod("factorial", Int::class.javaPrimitiveType).invoke(null, 0) shouldBe 1

            val count = clazz.getMethod("countAtLeastOnce", Int::class.javaPrimitiveType)
            count.invoke(null, 5) shouldBe 1
            count.invoke(null, -3) shouldBe 3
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

                        loadParameter(0)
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
                        loadParameter(0)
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
                        loadParameter(0)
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
                }.shouldContainExactly(Opcodes.TABLESWITCH)

            collectMethodOpcodes(verified, "sparseSwitch")
                .filter {
                    it == Opcodes.TABLESWITCH || it == Opcodes.LOOKUPSWITCH
                }.shouldContainExactly(Opcodes.LOOKUPSWITCH)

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
                        val limit = parameter(0)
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
                            Condition.NeZero,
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
                        jumpIf(Condition.IntLt, bodyLabel)

                        load(sum)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.getMethod("accumulate", Int::class.javaPrimitiveType).invoke(null, 4) shouldBe 22
        }
    })

private fun collectMethodOpcodes(
    bytecode: ByteArray,
    methodName: String,
): List<Int> {
    val opcodes = ArrayList<Int>()
    ClassReader(bytecode).accept(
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
