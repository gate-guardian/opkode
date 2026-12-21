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
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Label

class SwitchAndComparisonSpec :
    FunSpec({
        test("tableSwitch and lookupSwitch support fallthrough and validate inputs") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/FallthroughSwitchSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method(
                        "fallthroughTable",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val acc by newLocal<Int>()
                        push(0)
                        store(acc)

                        val c0 = newLabel()
                        val c1 = newLabel()
                        val c2 = newLabel()
                        val dflt = newLabel()

                        loadParam(0)
                        tableSwitch(0, 2, dflt, c0, c1, c2)

                        markLabel(c0)
                        iinc(acc, 1)
                        // Intentional fallthrough to c1
                        markLabel(c1)
                        iinc(acc, 10)
                        // Intentional fallthrough to c2
                        markLabel(c2)
                        iinc(acc, 100)
                        goto(dflt)

                        markLabel(dflt)
                        load(acc)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "fallthroughLookup",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        staticPublic,
                    ) {
                        val acc by newLocal<Int>()
                        push(0)
                        store(acc)

                        val l10 = newLabel()
                        val l1000 = newLabel()
                        val dflt = newLabel()

                        loadParam(0)
                        lookupSwitch(dflt, mapOf(1000 to l1000, 10 to l10))

                        markLabel(l10)
                        iinc(acc, 5)
                        // Intentional fallthrough to l1000
                        markLabel(l1000)
                        iinc(acc, 50)
                        markLabel(dflt)
                        load(acc)
                        returnValue(TypeDescriptor.Int)
                    }

                    method("invalidSwitches", MethodDescriptor.VoidNoArgs, staticPublic) {
                        val lbl = newLabel()
                        shouldThrow<IllegalArgumentException> {
                            tableSwitch(2, 1, lbl, lbl)
                        }
                        shouldThrow<IllegalArgumentException> {
                            tableSwitch(0, 2, lbl, lbl, lbl)
                        }
                        shouldThrow<IllegalArgumentException> {
                            lookupSwitch(lbl, intArrayOf(1, 2), arrayOf(lbl))
                        }
                        shouldThrow<IllegalArgumentException> {
                            lookupSwitch(lbl, intArrayOf(2, 2), arrayOf(lbl, lbl))
                        }
                        returnVoid()
                    }
                }

            val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(bytes))
            val tbl = clazz.getMethod("fallthroughTable", Int::class.javaPrimitiveType)
            tbl.invoke(null, 0) shouldBe 111
            tbl.invoke(null, 1) shouldBe 110
            tbl.invoke(null, 2) shouldBe 100
            tbl.invoke(null, 99) shouldBe 0

            val lkp = clazz.getMethod("fallthroughLookup", Int::class.javaPrimitiveType)
            lkp.invoke(null, 10) shouldBe 55
            lkp.invoke(null, 1000) shouldBe 50
            lkp.invoke(null, 7) shouldBe 0
        }

        test("structured numeric branches use JVM comparison semantics for both operand positions") {
            checkStructuredComparisons("Ints", listOf(-1, 0, 1))
            checkStructuredComparisons("Longs", listOf(Long.MIN_VALUE, 0L, Long.MAX_VALUE))
            val values = listOf(Double.NEGATIVE_INFINITY, -1.0, -0.0, 0.0, 1.0, Double.POSITIVE_INFINITY, Double.NaN)
            checkStructuredComparisons("Floats", values.map { it.toFloat() })
            checkStructuredComparisons("Doubles", values)
        }

        test("jumpIfCompare follows Comparison and NaN semantics across long, float, and double") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/NumericJumpSample")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            fun MethodBuilder.emitBoolReturnJump(block: MethodBuilder.(Label) -> Unit) {
                val trueLabel = newLabel()
                block(trueLabel)
                push(false)
                returnValue(TypeDescriptor.Boolean)
                markLabel(trueLabel)
                push(true)
                returnValue(TypeDescriptor.Boolean)
            }

            val bytes =
                emitClass(className) {
                    for (cmp in Comparison.entries.filter { it.isRelational }) {
                        method(
                            "long${cmp.name}",
                            MethodDescriptor.of(TypeDescriptor.Boolean, TypeDescriptor.Long, TypeDescriptor.Long),
                            staticPublic,
                        ) {
                            emitBoolReturnJump { target ->
                                loadParam(0)
                                loadParam(1)
                                jumpIfCompare(cmp, TypeDescriptor.Long, target)
                            }
                        }

                        method(
                            "float${cmp.name}",
                            MethodDescriptor.of(TypeDescriptor.Boolean, TypeDescriptor.Float, TypeDescriptor.Float),
                            staticPublic,
                        ) {
                            emitBoolReturnJump { target ->
                                loadParam(0)
                                loadParam(1)
                                jumpIfCompare(cmp, TypeDescriptor.Float, target)
                            }
                        }

                        method(
                            "double${cmp.name}",
                            MethodDescriptor.of(TypeDescriptor.Boolean, TypeDescriptor.Double, TypeDescriptor.Double),
                            staticPublic,
                        ) {
                            emitBoolReturnJump { target ->
                                loadParam(0)
                                loadParam(1)
                                jumpIfCompare(cmp, TypeDescriptor.Double, target)
                            }
                        }
                    }

                    method(
                        "doubleNegatedGt",
                        MethodDescriptor.of(TypeDescriptor.Boolean, TypeDescriptor.Double, TypeDescriptor.Double),
                        staticPublic,
                    ) {
                        val fail = newLabel()
                        loadParam(0)
                        loadParam(1)
                        // Branch to fail when !(a > b), so NaN must also branch to fail (nanGreater = false for Le)
                        jumpIfCompare(!Comparison.Gt, TypeDescriptor.Double, fail, nanGreater = false)
                        push(true)
                        returnValue(TypeDescriptor.Boolean)
                        markLabel(fail)
                        push(false)
                        returnValue(TypeDescriptor.Boolean)
                    }
                }

            val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(bytes))
            for (cmp in Comparison.entries.filter { it.isRelational }) {
                val lMethod =
                    clazz.getMethod(
                        "long${cmp.name}",
                        Long::class.javaPrimitiveType,
                        Long::class.javaPrimitiveType,
                    )
                lMethod.invoke(null, 5L, 10L) shouldBe cmp.test(5.0, 10.0)
                lMethod.invoke(null, 10L, 10L) shouldBe cmp.test(10.0, 10.0)
                lMethod.invoke(null, 15L, 10L) shouldBe cmp.test(15.0, 10.0)

                val fMethod =
                    clazz.getMethod("float${cmp.name}", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType)
                fMethod.invoke(null, 1.5f, 2.5f) shouldBe cmp.test(1.5, 2.5)
                fMethod.invoke(null, Float.NaN, 1.0f) shouldBe cmp.test(Double.NaN, 1.0)

                val dMethod =
                    clazz.getMethod(
                        "double${cmp.name}",
                        Double::class.javaPrimitiveType,
                        Double::class.javaPrimitiveType,
                    )
                dMethod.invoke(null, 2.5, 1.5) shouldBe cmp.test(2.5, 1.5)
                dMethod.invoke(null, Double.NaN, Double.NaN) shouldBe cmp.test(Double.NaN, Double.NaN)
            }

            val negGt =
                clazz.getMethod("doubleNegatedGt", Double::class.javaPrimitiveType, Double::class.javaPrimitiveType)
            negGt.invoke(null, 3.0, 2.0) shouldBe true
            negGt.invoke(null, 2.0, 2.0) shouldBe false
            negGt.invoke(null, Double.NaN, 2.0) shouldBe false
        }
    })

private fun Comparison.test(
    a: Double,
    b: Double,
): Boolean =
    when (this) {
        Comparison.Eq -> a == b
        Comparison.Ne -> a != b
        Comparison.Lt -> a < b
        Comparison.Ge -> a >= b
        Comparison.Gt -> a > b
        Comparison.Le -> a <= b
        else -> error("Non-relational comparison in numeric test")
    }

private inline fun <reified T : Number> checkStructuredComparisons(
    name: String,
    values: List<T>,
) {
    val type = type<T>()
    val descriptor = MethodDescriptor.of(TypeDescriptor.Int, type, type)
    val comparisons = Comparison.entries.filter { it.isRelational }
    val bytes =
        buildClass(InternalName("test/Compare$name")) {
            for (comparison in comparisons) {
                method(comparison.name, descriptor, MethodAccess.Public + MethodAccess.Static) {
                    val result: Local
                    loadAllParams()
                    ifThenElse(
                        comparison,
                        type,
                        thenBlock = {
                            result = newLocal<Int>()
                            push(1)
                        },
                        elseBlock = { push(0) },
                    )
                    store(result)

                    loadAllParams()
                    ifThen(comparison, type) {
                        iinc(result, 2)
                    }
                    whileLoop(comparison, type, condition = { loadAllParams() }) { loop ->
                        iinc(result, 4)
                        loop.breakLoop()
                    }
                    load(result)
                    returnValue()
                }
            }
        }
    val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(bytes))
    for (comparison in comparisons) {
        val method = clazz.getMethod(comparison.name, T::class.javaPrimitiveType, T::class.javaPrimitiveType)
        for (a in values) {
            for (b in values) {
                // Each construct sets its own bit when the comparison holds.
                val expected = if (comparison.test(a.toDouble(), b.toDouble())) 7 else 0
                method.invoke(null, a, b) shouldBe expected
            }
        }
    }
}
