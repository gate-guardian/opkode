package dev.gateguardian.opkode.core

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.annotation.EnumConstant
import dev.gateguardian.opkode.core.descriptor.FieldRef
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.MethodRef
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.descriptor.internalName
import dev.gateguardian.opkode.core.descriptor.methodDescriptor
import dev.gateguardian.opkode.core.descriptor.toInternalName
import dev.gateguardian.opkode.core.descriptor.toMethodDescriptor
import dev.gateguardian.opkode.core.descriptor.toTypeDescriptor
import dev.gateguardian.opkode.core.descriptor.typeDescriptor
import dev.gateguardian.opkode.core.dsl.AnnotatableBuilder
import dev.gateguardian.opkode.core.dsl.ClassWriteOptions
import dev.gateguardian.opkode.core.dsl.Local
import dev.gateguardian.opkode.core.dsl.annotation
import dev.gateguardian.opkode.core.dsl.catchLocal
import dev.gateguardian.opkode.core.dsl.emitClass
import dev.gateguardian.opkode.core.dsl.emitModule
import dev.gateguardian.opkode.core.dsl.emitRecord
import dev.gateguardian.opkode.core.dsl.tryCatchLocal
import dev.gateguardian.opkode.core.dynamic.Handles
import dev.gateguardian.opkode.core.dynamic.constantDynamic
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.add
import dev.gateguardian.opkode.core.emit.arrayLoad
import dev.gateguardian.opkode.core.emit.arrayStore
import dev.gateguardian.opkode.core.emit.box
import dev.gateguardian.opkode.core.emit.checkCast
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.convertPrimitive
import dev.gateguardian.opkode.core.emit.dup
import dev.gateguardian.opkode.core.emit.getField
import dev.gateguardian.opkode.core.emit.ifThen
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.emit.instanceOf
import dev.gateguardian.opkode.core.emit.intSwitch
import dev.gateguardian.opkode.core.emit.invokeVirtual
import dev.gateguardian.opkode.core.emit.label
import dev.gateguardian.opkode.core.emit.newArray
import dev.gateguardian.opkode.core.emit.pop
import dev.gateguardian.opkode.core.emit.pushDefault
import dev.gateguardian.opkode.core.emit.pushType
import dev.gateguardian.opkode.core.emit.putField
import dev.gateguardian.opkode.core.emit.returnDefault
import dev.gateguardian.opkode.core.emit.returnValue
import dev.gateguardian.opkode.core.emit.tryCatch
import dev.gateguardian.opkode.core.emit.unbox
import dev.gateguardian.opkode.core.emit.whileLoop
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.allInterfaces
import dev.gateguardian.opkode.core.hierarchy.resolve
import dev.gateguardian.opkode.core.hierarchy.superClassChain
import dev.gateguardian.opkode.core.hierarchy.superTypes
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.test.verifyBytecode
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import java.lang.annotation.RetentionPolicy
import java.util.function.IntUnaryOperator

annotation class SampleMeta(
    val tag: String,
    val policy: RetentionPolicy = RetentionPolicy.RUNTIME,
    val extras: Array<String> = [],
    val target: kotlin.reflect.KClass<*> = Any::class,
)

class FieldBox(
    @JvmField var value: Int = 0,
)

class KotlinErgonomicsSpec :
    FunSpec({
        test("access scope DSL, descriptor bridges, methodDescriptor DSL, and destructuring") {
            val clsFlags = ClassAccess { Public + Final + Super }
            clsFlags shouldBe (ClassAccess.Public + ClassAccess.Final + ClassAccess.Super)
            FieldAccess { Private + Static + Final } shouldBe
                (FieldAccess.Private + FieldAccess.Static + FieldAccess.Final)
            MethodAccess { Public + Static } shouldBe (MethodAccess.Public + MethodAccess.Static)

            String::class.internalName shouldBe InternalName.String
            Int::class.typeDescriptor shouldBe TypeDescriptor.Int
            Type.getType(String::class.java).toInternalName() shouldBe InternalName.String
            Type.getType(Int::class.javaPrimitiveType).toTypeDescriptor() shouldBe TypeDescriptor.Int
            Type.getMethodType(Type.VOID_TYPE, Type.INT_TYPE).toMethodDescriptor() shouldBe MethodDescriptor.void<Int>()
            TypeDescriptor.arrayOf<String>(2) shouldBe TypeDescriptor("[[Ljava/lang/String;")

            MethodDescriptor.of<Int>() shouldBe MethodDescriptor.of(TypeDescriptor.Int)
            MethodDescriptor.of<Unit>() shouldBe MethodDescriptor("()Lkotlin/Unit;")
            MethodDescriptor.void<String, Int>() shouldBe MethodDescriptor("(Ljava/lang/String;I)V")

            val multiDesc =
                methodDescriptor {
                    param<Int>()
                    param<Long>()
                    param<String>()
                    param<Double>()
                    param<Boolean>()
                    returns<String>()
                }
            multiDesc shouldBe
                MethodDescriptor(
                    "(ILjava/lang/Long;Ljava/lang/String;DZ)Ljava/lang/String;".replace("Ljava/lang/Long;", "J"),
                )
            methodDescriptor { param<Int>() } shouldBe MethodDescriptor("(I)V")

            val (fOwner, fName, fType) = FieldRef.of<System, java.io.PrintStream>("out")
            fOwner shouldBe InternalName.of<System>()
            fName shouldBe "out"
            fType shouldBe TypeDescriptor.of<java.io.PrintStream>()

            val (mOwner, mName, mDesc, mItf) =
                MethodRef.of<CharSequence>("length", MethodDescriptor.of<Int>())
            mOwner shouldBe InternalName.of<CharSequence>()
            mName shouldBe "length"
            mDesc shouldBe MethodDescriptor.of<Int>()
            mItf.shouldBeTrue()

            val (eType, eName) = EnumConstant.of<RetentionPolicy>("RUNTIME")
            eType shouldBe TypeDescriptor.of<RetentionPolicy>()
            eName shouldBe "RUNTIME"

            val (lSlot, lType, lName) = Local(3, TypeDescriptor.Long, "acc")
            lSlot shouldBe 3
            lType shouldBe TypeDescriptor.Long
            lName shouldBe "acc"

            Handles.getStatic<System, java.io.PrintStream>("out").name shouldBe "out"
            Handles.invokeInterface<CharSequence>("length", MethodDescriptor.of<Int>()).isInterface.shouldBeTrue()
            val cd =
                constantDynamic<String>(
                    "x",
                    Handles.invokeStatic<System>("lineSeparator", MethodDescriptor.of<String>()),
                )
            cd.descriptor shouldBe "Ljava/lang/String;"

            val resolver = ClassHierarchyResolver.ofClassLoader()
            resolver.resolve<ArrayList<*>>().shouldNotBeNull()
            resolver.superClassChain<ArrayList<*>>() shouldContain InternalName("java/util/AbstractList")
            resolver.allInterfaces<ArrayList<*>>() shouldContain InternalName.of<List<*>>()
            resolver.superTypes<ArrayList<*>>() shouldContain InternalName.of<Iterable<*>>()
        }

        test("CodeEmitter reified ops, MethodBuilder delegates, inline control flow, and single-block tryCatch") {
            val className = InternalName("dev/gateguardian/opkode/core/test/ErgonomicsHost")
            val lvtEntries = ArrayList<Triple<String, String, Int>>()
            val seenTryResult: String

            fun AnnotatableBuilder.tagWith(label: String) {
                annotation<SampleMeta> {
                    this["tag"] = label
                    "policy" assign RetentionPolicy.RUNTIME
                    "extras" assign arrayOf("a", "b")
                    "target" assign String::class.internalName
                }
            }

            val bytes =
                emitClass(
                    className,
                    access = ClassAccess { Public + Final + Super },
                    interfaces = listOf(IntUnaryOperator::class.internalName),
                ) {
                    tagWith("class-level")
                    defaultConstructor()
                    field<Int>("counter", FieldAccess { Private }) {
                        tagWith("field-level")
                    }
                    field<Int>("STATIC_COUNT", FieldAccess { Public + Static }, value = 0)

                    method("applyAsInt", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int)) {
                        tagWith("method-level")
                        val input by param(0)
                        val acc by local<Long>()
                        val i by local<Int>()
                        val loopStart by label()

                        // Verify callsInPlace on inline control flow and value-returning withLocal
                        val initializedInIf: String
                        push(true)
                        ifThen(Condition.IsTrue) {
                            initializedInIf = "branch-ok"
                        }
                        val scopedSlot =
                            withLocal(TypeDescriptor.Int, "tmp") { tmp ->
                                push(1)
                                store(tmp)
                                tmp.slot
                            }
                        withLocal<Int>("scoped") { extra ->
                            push(2)
                            store(extra)
                        }
                        (scopedSlot >= 0).shouldBeTrue()
                        initializedInIf shouldBe "branch-ok"

                        // Ensure val initialized inside control flow is definitely assigned
                        load(input)
                        convertPrimitive<Int, Long>()
                        store(acc)

                        push(0)
                        store(i)
                        goto(loopStart)

                        markLabel(loopStart)
                        whileLoop(
                            condition = Condition.IntLt,
                            pushCondition = {
                                load(i)
                                push(3)
                            },
                        ) { _ ->
                            load(acc)
                            load(i)
                            convertPrimitive<Int, Long>()
                            add<Long>()
                            store(acc)
                            iinc(i, 1)
                        }

                        load(acc)
                        convertPrimitive<Long, Int>()
                        loadThis()
                        getField(className, "counter", TypeDescriptor.Int)
                        pop<Int>()
                        pop<Int>()

                        // Exercise reified getField/putField against a real FieldBox instance
                        construct<FieldBox>()
                        dup()
                        push(99)
                        putField<FieldBox, Int>("value")
                        getField<FieldBox, Int>("value")
                        pop<Int>()

                        load(acc)
                        convertPrimitive<Long, Int>()
                        returnValue<Int>()
                    }

                    method(
                        "switchRange",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int),
                        MethodAccess { Public + Static },
                    ) {
                        loadParameter(0)
                        intSwitch {
                            case(1..3) {
                                push("small")
                                returnValue<String>()
                            }
                            case(listOf(10, 20)) {
                                push("tens")
                                returnValue<String>()
                            }
                            default {
                                push("other")
                                returnValue<String>()
                            }
                        }
                    }

                    method(
                        "singleBlockTry",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int),
                        MethodAccess { Public + Static },
                    ) {
                        val out by local<String>()
                        tryCatch {
                            tryBlock {
                                loadParameter(0)
                                intSwitch {
                                    case(0) {
                                        construct<IllegalArgumentException>(MethodDescriptor.void<String>()) {
                                            push("bad-arg")
                                        }
                                        throwException()
                                    }
                                    case(1) {
                                        construct<IllegalStateException>(MethodDescriptor.void<String>()) {
                                            push("bad-state")
                                        }
                                        throwException()
                                    }
                                    default {
                                        push("fine")
                                        store(out)
                                    }
                                }
                            }
                            catch<IllegalArgumentException> {
                                invokeVirtual<Throwable>("getMessage", MethodDescriptor.of<String>())
                                store(out)
                            }
                            catchLocal<IllegalStateException>("ise") { ise ->
                                load(ise)
                                invokeVirtual<Throwable>("getMessage", MethodDescriptor.of<String>())
                                store(out)
                            }
                            catchAll {
                                pop()
                                push("any")
                                store(out)
                            }
                        }
                        load(out)
                        returnValue<String>()
                    }

                    method(
                        "arraysAndBoxes",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess { Public + Static },
                    ) {
                        push(2)
                        newArray<Int>()
                        dup()
                        push(0)
                        loadParameter(0)
                        arrayStore<Int>()
                        dup()
                        push(1)
                        loadParameter(0)
                        box<Int>()
                        unbox<Int>()
                        arrayStore<Int>()
                        push(0)
                        arrayLoad<Int>()
                        returnValue<Int>()
                    }

                    method(
                        "defaultString",
                        MethodDescriptor.of<String>(),
                        MethodAccess { Public + Static },
                    ) {
                        returnDefault<String>()
                    }

                    method(
                        "typedTryAndTryLocal",
                        MethodDescriptor.of<Int>(),
                        MethodAccess { Public + Static },
                    ) {
                        var caught = 0
                        tryCatch<IllegalArgumentException>(
                            tryBlock = {
                                construct<IllegalArgumentException>()
                                throwException()
                            },
                            catchBlock = {
                                pop()
                                caught++
                                push(10)
                            },
                        )
                        tryCatchLocal<IllegalStateException>("iseEx", tryBlock = {
                            pop()
                            construct<IllegalStateException>()
                            throwException()
                        }) { _ ->
                            caught++
                            push(20)
                        }
                        caught shouldBe 2
                        returnValue<Int>()
                    }
                }.verifyBytecode()

            // Verify ClassWriteOptions builder helpers
            val maxsOpts =
                ClassWriteOptions {
                    computeMaxs()
                }
            maxsOpts.flags shouldBe ClassWriter.COMPUTE_MAXS
            maxsOpts.copy { manualFrames() }.flags shouldBe 0

            // Inspect LVT names generated by `by param(0)` / `by local<T>()`
            ClassReader(bytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visitMethod(
                        access: Int,
                        name: String,
                        descriptor: String,
                        signature: String?,
                        exceptions: Array<out String>?,
                    ): MethodVisitor? {
                        if (name != "applyAsInt") return null
                        return object : MethodVisitor(Opcodes.ASM9) {
                            override fun visitLocalVariable(
                                varName: String,
                                varDesc: String,
                                varSig: String?,
                                start: Label,
                                end: Label,
                                index: Int,
                            ) {
                                lvtEntries += Triple(varName, varDesc, index)
                            }
                        }
                    }
                },
                0,
            )
            lvtEntries.map { it.first } shouldContainExactly listOf("input", "acc", "i", "tmp", "scoped")
            lvtEntries[1].second shouldBe "J"

            val loader = InMemoryClassLoader()
            val op = loader.defineAndInstantiate<IntUnaryOperator>(bytes)
            op.applyAsInt(10) shouldBe 13

            val cls = loader[className]
            val sw = cls.getMethod("switchRange", Int::class.javaPrimitiveType)
            sw.invoke(null, 2) shouldBe "small"
            sw.invoke(null, 20) shouldBe "tens"
            sw.invoke(null, 99) shouldBe "other"

            val tb = cls.getMethod("singleBlockTry", Int::class.javaPrimitiveType)
            seenTryResult = tb.invoke(null, 0) as String
            seenTryResult shouldBe "bad-arg"
            tb.invoke(null, 1) shouldBe "bad-state"
            tb.invoke(null, 2) shouldBe "fine"

            cls.getMethod("arraysAndBoxes", Int::class.javaPrimitiveType).invoke(null, 42) shouldBe 42
            cls.getMethod("defaultString").invoke(null) shouldBe null
            cls.getMethod("typedTryAndTryLocal").invoke(null) shouldBe 20

            // RecordBuilder.component<T> and ModuleBuilder.provides<Service, Impl>
            val recBytes =
                emitRecord(InternalName("dev/gateguardian/opkode/core/test/PairRecord")) {
                    component<Int>("x")
                    component<String>("label")
                }.verifyBytecode()
            val recCls = InMemoryClassLoader().defineAndVerify(recBytes)
            recCls.recordComponents.map { it.name }.shouldContainExactly("x", "label")

            emitModule("dev.gateguardian.ergo.mod") {
                requires("java.base")
                provides<CharSequence, String>()
            }.verifyBytecode()

            // Check pushType/instanceOf/checkCast compile & verify cleanly
            val castBytes =
                emitClass(InternalName("dev/gateguardian/opkode/core/test/CastCheck")) {
                    method(
                        "castStr",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Object),
                        MethodAccess {
                            Public +
                                Static
                        },
                    ) {
                        pushType<String>()
                        pop()
                        pushDefault<Int>()
                        pop<Int>()
                        loadParameter(0)
                        ifThenElse(
                            Condition.IsNonNull,
                            thenBlock = {
                                loadParameter(0)
                                instanceOf<String>()
                                ifThen(Condition.IsTrue) {
                                    loadParameter(0)
                                    checkCast<String>()
                                    returnValue<String>()
                                }
                            },
                            elseBlock = {},
                        )
                        push("")
                        returnValue<String>()
                    }
                }.verifyBytecode()
            val castCls = InMemoryClassLoader().defineAndVerify(castBytes)
            castCls.getMethod("castStr", Any::class.java).invoke(null, "hi") shouldBe "hi"
            castCls.getMethod("castStr", Any::class.java).invoke(null, 123) shouldBe ""
        }
    })
