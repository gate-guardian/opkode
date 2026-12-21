package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class TryCatchSpec :
    FunSpec({
        test("failed catches allow retries and registered handlers own their exception types") {
            val scope = TryCatchScope<CodeEmitter>()
            val first = InternalName.of<IllegalArgumentException>()
            val second = InternalName.of<IllegalStateException>()
            scope.catch(first) {}
            shouldThrow<IllegalArgumentException> { scope.catch(listOf(second, first)) {} }
            shouldThrow<IllegalArgumentException> { scope.catch(listOf(second, second)) {} }
            shouldThrow<IllegalArgumentException> { scope.catch(listOf(second, InternalName("[I"))) {} }
            val types = mutableListOf(second, InternalName.of<RuntimeException>())
            scope.catch(types) {}
            types.clear()
            scope.handlers.size shouldBe 2
            scope.handlers.last().exceptionTypes.toList() shouldBe listOf(second, InternalName.of<RuntimeException>())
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
                                loadParam(0)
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
                            catchLocal(ise, name = "iseEx") { _ ->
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

        test("tryCatch finally duplicates onto normal, caught, uncaught, and handler-throw paths") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/FinallySample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static
            val ise = InternalName("java/lang/IllegalStateException")
            val uoe = InternalName("java/lang/UnsupportedOperationException")
            val fin = FieldRef(className, "fin", TypeDescriptor.Int)

            val bytes =
                emitClass(className) {
                    field("fin", TypeDescriptor.Int, FieldAccess.Static + FieldAccess.Public)

                    method("tryFinallyOnly", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock { nop() }
                            finally {
                                getStatic(fin)
                                push(1)
                                add(TypeDescriptor.Int)
                                putStatic(fin)
                            }
                        }
                        returnVoid()
                    }

                    method("path", MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int), staticPublic) {
                        val result = newLocal(TypeDescriptor.String)
                        tryCatch {
                            tryBlock {
                                loadParam(0)
                                intSwitch {
                                    case(1) {
                                        construct(ise)
                                        throwException()
                                    }
                                    case(2) {
                                        construct(uoe)
                                        throwException()
                                    }
                                    default {
                                        push("normal")
                                        store(result)
                                    }
                                }
                            }
                            catch(ise) {
                                pop()
                                push("caught")
                                store(result)
                            }
                            finally {
                                getStatic(fin)
                                push(1)
                                add(TypeDescriptor.Int)
                                putStatic(fin)
                            }
                        }
                        load(result)
                        returnValue(TypeDescriptor.String)
                    }

                    method("handlerThrows", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock {
                                construct(ise)
                                throwException()
                            }
                            catch(ise) {
                                pop()
                                construct(uoe)
                                throwException()
                            }
                            finally {
                                getStatic(fin)
                                push(1)
                                add(TypeDescriptor.Int)
                                putStatic(fin)
                            }
                        }
                        returnVoid()
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val finField = clazz.getField("fin")

            clazz.getMethod("tryFinallyOnly").invoke(null)
            finField.getInt(null) shouldBe 1

            val path = clazz.getMethod("path", Int::class.javaPrimitiveType)
            path.invoke(null, 0) shouldBe "normal"
            finField.getInt(null) shouldBe 2
            path.invoke(null, 1) shouldBe "caught"
            finField.getInt(null) shouldBe 3
            val uncaught = shouldThrow<java.lang.reflect.InvocationTargetException> { path.invoke(null, 2) }
            (uncaught.cause is UnsupportedOperationException) shouldBe true
            finField.getInt(null) shouldBe 4

            val handlerThrow =
                shouldThrow<java.lang.reflect.InvocationTargetException> {
                    clazz.getMethod("handlerThrows").invoke(null)
                }
            (handlerThrow.cause is UnsupportedOperationException) shouldBe true
            finField.getInt(null) shouldBe 5

            shouldThrow<IllegalStateException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/DuplicateFinally")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock { nop() }
                            finally { nop() }
                            finally { nop() }
                        }
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/EmptyTryCatch")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock { nop() }
                        }
                    }
                }
            }
        }

        test("tryCatch finally intercepts early returns and goto escapes, rejects forward/conditional escapes") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/FinallyIntercept")
            val staticPublic = MethodAccess.Public + MethodAccess.Static
            val ise = InternalName("java/lang/IllegalStateException")
            val fin = FieldRef(className, "fin", TypeDescriptor.Int)
            val finInner = FieldRef(className, "finInner", TypeDescriptor.Int)

            fun CodeEmitter.bump(field: FieldRef) {
                getStatic(field)
                push(1)
                add(TypeDescriptor.Int)
                putStatic(field)
            }

            val bytes =
                emitClass(className) {
                    field("fin", TypeDescriptor.Int, FieldAccess.Static + FieldAccess.Public)
                    field("finInner", TypeDescriptor.Int, FieldAccess.Static + FieldAccess.Public)

                    method("earlyReturn", MethodDescriptor.of(TypeDescriptor.String), staticPublic) {
                        tryCatch {
                            tryBlock {
                                push("x")
                                returnValue(TypeDescriptor.String)
                            }
                            finally { bump(fin) }
                        }
                        push("dead")
                        returnValue(TypeDescriptor.String)
                    }

                    method("handlerReturn", MethodDescriptor.of(TypeDescriptor.String), staticPublic) {
                        tryCatch {
                            tryBlock {
                                construct(ise)
                                throwException()
                            }
                            catch(ise) {
                                pop()
                                push("h")
                                returnValue(TypeDescriptor.String)
                            }
                            finally { bump(fin) }
                        }
                        push("dead")
                        returnValue(TypeDescriptor.String)
                    }

                    method("nestedReturn", MethodDescriptor.of(TypeDescriptor.String), staticPublic) {
                        tryCatch {
                            tryBlock {
                                tryCatch {
                                    tryBlock {
                                        push("i")
                                        returnValue(TypeDescriptor.String)
                                    }
                                    finally { bump(finInner) }
                                }
                                push("dead")
                                returnValue(TypeDescriptor.String)
                            }
                            finally { bump(fin) }
                        }
                        push("dead2")
                        returnValue(TypeDescriptor.String)
                    }

                    method(
                        "backwardEscape",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val n = param(0)
                        markLabel("head")
                        tryCatch {
                            tryBlock {
                                load(n)
                                ifThen(Comparison.Ne) {
                                    load(n)
                                    push(1)
                                    sub(TypeDescriptor.Int)
                                    store(n)
                                    goto(label("head"))
                                }
                                load(n)
                                returnValue(TypeDescriptor.Int)
                            }
                            finally { bump(fin) }
                        }
                        push(-1)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val finField = clazz.getField("fin")
            val finInnerField = clazz.getField("finInner")

            clazz.getMethod("earlyReturn").invoke(null) shouldBe "x"
            finField.getInt(null) shouldBe 1

            clazz.getMethod("handlerReturn").invoke(null) shouldBe "h"
            finField.getInt(null) shouldBe 2

            clazz.getMethod("nestedReturn").invoke(null) shouldBe "i"
            finInnerField.getInt(null) shouldBe 1
            finField.getInt(null) shouldBe 3

            clazz.getMethod("backwardEscape", Int::class.javaPrimitiveType).invoke(null, 2) shouldBe 0
            finField.getInt(null) shouldBe 6

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/ForwardEscape")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        val out = label("out")
                        tryCatch {
                            tryBlock { goto(out) }
                            finally { nop() }
                        }
                        markLabel(out)
                        returnVoid()
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/ConditionalEscape")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        markLabel("early")
                        tryCatch {
                            tryBlock {
                                push(1)
                                jumpIf(Comparison.Ne, label("early"))
                            }
                            finally { nop() }
                        }
                        returnVoid()
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BreakEscape")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        loop { scope ->
                            tryCatch {
                                tryBlock { scope.breakLoop() }
                                finally { nop() }
                            }
                        }
                        returnVoid()
                    }
                }
            }
        }

        test("catch(list) shares one handler across exception types and rejects duplicates") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/MultiCatchSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static
            val iae = InternalName("java/lang/IllegalArgumentException")
            val ise = InternalName("java/lang/IllegalStateException")

            val bytes =
                emitClass(className) {
                    method("f", MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int), staticPublic) {
                        tryCatch {
                            tryBlock {
                                loadParam(0)
                                intSwitch {
                                    case(1) {
                                        construct(iae)
                                        throwException()
                                    }
                                    case(2) {
                                        construct(ise)
                                        throwException()
                                    }
                                    default {
                                        construct(InternalName.of<UnsupportedOperationException>())
                                        throwException()
                                    }
                                }
                            }
                            catch(listOf(iae, ise)) {
                                pop()
                                push("shared")
                                returnValue(TypeDescriptor.String)
                            }
                            catch(InternalName.of<UnsupportedOperationException>()) {
                                pop()
                                push("uoe")
                                returnValue(TypeDescriptor.String)
                            }
                        }
                        push("unreachable")
                        returnValue(TypeDescriptor.String)
                    }
                }

            val tcbCount = countTryCatchBlocks(bytes, "f")
            tcbCount shouldBe 3

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val f = clazz.getMethod("f", Int::class.javaPrimitiveType)
            f.invoke(null, 1) shouldBe "shared"
            f.invoke(null, 2) shouldBe "shared"
            f.invoke(null, 3) shouldBe "uoe"

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/DupCatch1")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock { returnVoid() }
                            catch(iae) { pop() }
                            catch(iae) { pop() }
                        }
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/DupCatch2")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock { returnVoid() }
                            catch(listOf(iae, ise)) { pop() }
                            catch(ise) { pop() }
                        }
                    }
                }
            }
        }

        test("tryCatch rejects empty tryBlock") {
            val staticPublic = MethodAccess.Public + MethodAccess.Static
            val iae = InternalName("java/lang/IllegalArgumentException")

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/EmptyTry")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch {
                            tryBlock {}
                            catch(iae) { pop() }
                        }
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/EmptyTry2")) {
                    method("bad", MethodDescriptor.VoidNoArgs, staticPublic) {
                        tryCatch(
                            exceptionType = iae,
                            tryBlock = {},
                            catchBlock = { pop() },
                        )
                    }
                }
            }
        }
    })

private fun countTryCatchBlocks(
    bytecode: ByteArray,
    methodName: String,
): Int {
    var count = 0
    ClassReader(bytecode)
        .accept(
            object : ClassVisitor(Opcodes.ASM9) {
                override fun visitMethod(
                    access: Int,
                    name: String,
                    descriptor: String,
                    signature: String?,
                    exceptions: Array<out String>?,
                ): MethodVisitor? =
                    if (name == methodName) {
                        object : MethodVisitor(Opcodes.ASM9) {
                            override fun visitTryCatchBlock(
                                start: Label,
                                end: Label,
                                handler: Label,
                                type: String?,
                            ) {
                                count++
                            }
                        }
                    } else {
                        null
                    }
            },
            0,
        )
    return count
}
