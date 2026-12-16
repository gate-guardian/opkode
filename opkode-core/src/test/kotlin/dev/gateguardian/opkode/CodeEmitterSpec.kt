package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.Handles
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.JumpInsnNode
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.VarInsnNode

class CodeEmitterSpec :
    FunSpec({
        test("emits boundary constants including -0.0f / -0.0, Byte/Short/Char, and Class/MethodType tokens") {
            val className = InternalName("dev/gateguardian/opkode/emit/ConstSample")
            val bytes =
                buildSingleClass(className) { cw ->
                    fun emitStatic(
                        name: String,
                        ret: TypeDescriptor,
                        block: CodeEmitter.() -> Unit,
                    ) {
                        val mv =
                            cw.visitMethod(
                                (MethodAccess.Public + MethodAccess.Static).raw,
                                name,
                                MethodDescriptor.of(ret).value,
                                null,
                                null,
                            )
                        mv.visitCode()
                        mv.emit(block)
                        mv.visitMaxs(0, 0)
                        mv.visitEnd()
                    }

                    emitStatic("intM1", TypeDescriptor.Int) {
                        push(-1)
                        returnValue(TypeDescriptor.Int)
                    }
                    emitStatic("int5", TypeDescriptor.Int) {
                        push(5)
                        returnValue(TypeDescriptor.Int)
                    }
                    emitStatic("intByte", TypeDescriptor.Int) {
                        push(127.toByte())
                        returnValue(TypeDescriptor.Int)
                    }
                    emitStatic("intShort", TypeDescriptor.Int) {
                        push((-32768).toShort())
                        returnValue(TypeDescriptor.Int)
                    }
                    emitStatic("intChar", TypeDescriptor.Int) {
                        push('A')
                        returnValue(TypeDescriptor.Int)
                    }
                    emitStatic("intLdc", TypeDescriptor.Int) {
                        push(100_000)
                        returnValue(TypeDescriptor.Int)
                    }

                    emitStatic("negZeroF", TypeDescriptor.Float) {
                        push(-0.0f)
                        returnValue(TypeDescriptor.Float)
                    }
                    emitStatic("posZeroF", TypeDescriptor.Float) {
                        push(0.0f)
                        returnValue(TypeDescriptor.Float)
                    }
                    emitStatic("negZeroD", TypeDescriptor.Double) {
                        push(-0.0)
                        returnValue(TypeDescriptor.Double)
                    }
                    emitStatic("posZeroD", TypeDescriptor.Double) {
                        push(0.0)
                        returnValue(TypeDescriptor.Double)
                    }

                    emitStatic("intClass", TypeDescriptor.Class) {
                        push(TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Class)
                    }
                    emitStatic("voidClass", TypeDescriptor.Class) {
                        push(TypeDescriptor.Void)
                        returnValue(TypeDescriptor.Class)
                    }
                    emitStatic("strClass", TypeDescriptor.Class) {
                        push(InternalName.String)
                        returnValue(TypeDescriptor.Class)
                    }
                    emitStatic("methodTypeVal", TypeDescriptor("Ljava/lang/invoke/MethodType;")) {
                        push(MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.String))
                        returnValue(TypeDescriptor("Ljava/lang/invoke/MethodType;"))
                    }
                    emitStatic("defaultLong", TypeDescriptor.Long) {
                        returnDefault(TypeDescriptor.Long)
                    }
                    emitStatic("defaultStr", TypeDescriptor.String) {
                        returnDefault(TypeDescriptor.String)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            clazz.getMethod("intM1").invoke(null) shouldBe -1
            clazz.getMethod("int5").invoke(null) shouldBe 5
            clazz.getMethod("intByte").invoke(null) shouldBe 127
            clazz.getMethod("intShort").invoke(null) shouldBe -32768
            clazz.getMethod("intChar").invoke(null) shouldBe 65
            clazz.getMethod("intLdc").invoke(null) shouldBe 100_000

            val negZeroF = clazz.getMethod("negZeroF").invoke(null) as Float
            val posZeroF = clazz.getMethod("posZeroF").invoke(null) as Float
            java.lang.Float.floatToRawIntBits(negZeroF) shouldBe java.lang.Float.floatToRawIntBits(-0.0f)
            java.lang.Float.floatToRawIntBits(posZeroF) shouldBe java.lang.Float.floatToRawIntBits(0.0f)

            val negZeroD = clazz.getMethod("negZeroD").invoke(null) as Double
            val posZeroD = clazz.getMethod("posZeroD").invoke(null) as Double
            java.lang.Double.doubleToRawLongBits(negZeroD) shouldBe java.lang.Double.doubleToRawLongBits(-0.0)
            java.lang.Double.doubleToRawLongBits(posZeroD) shouldBe java.lang.Double.doubleToRawLongBits(0.0)

            clazz.getMethod("intClass").invoke(null) shouldBe Int::class.javaPrimitiveType
            clazz.getMethod("voidClass").invoke(null) shouldBe Void.TYPE
            clazz.getMethod("strClass").invoke(null) shouldBe String::class.java
            clazz.getMethod("methodTypeVal").invoke(null).toString() shouldBe "(String)int"
            clazz.getMethod("defaultLong").invoke(null) shouldBe 0L
            clazz.getMethod("defaultStr").invoke(null) shouldBe null
        }

        test("emits arithmetic, conversions, boxing, arrays, newMultiArray, slot-aware pop/dup, and ref overloads") {
            val className = InternalName("dev/gateguardian/opkode/emit/OpsSample")
            val sbName = InternalName("java/lang/StringBuilder")
            val intArr2d = TypeDescriptor.Int.arrayOf(2)
            val sbCtor = MethodRef.of(StringBuilder::class.java.getConstructor(String::class.java))
            val sbAppend = MethodRef.of(StringBuilder::class.java.getMethod("append", String::class.java))
            val sbToString = MethodRef.of(StringBuilder::class.java.getMethod("toString"))

            val bytes =
                emitClass(className) {
                    method(
                        "longToByte",
                        MethodDescriptor.of(TypeDescriptor.Byte, TypeDescriptor.Long),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        lineNumber(10)
                        loadParam(0)
                        push(1L)
                        add(TypeDescriptor.Long)
                        dup(TypeDescriptor.Long)
                        pop(TypeDescriptor.Long)
                        pop(TypeDescriptor.Void)
                        dup(TypeDescriptor.Void)
                        convertPrimitive(TypeDescriptor.Long, TypeDescriptor.Byte)
                        returnValue(TypeDescriptor.Byte)
                    }

                    method(
                        "boxAndUnbox",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParam(0)
                        box(TypeDescriptor.Int)
                        store(1, TypeDescriptor("Ljava/lang/Integer;"))
                        load(1, TypeDescriptor("Ljava/lang/Integer;"))
                        unbox(TypeDescriptor.Int)
                        push(0x0F)
                        bitAnd(TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "matrixValue",
                        MethodDescriptor.of(TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        val m = newLocal(intArr2d)
                        push(2)
                        push(3)
                        newMultiArray(intArr2d, 2)
                        store(m)

                        load(m)
                        push(1)
                        arrayLoad(TypeDescriptor.Int.arrayOf())
                        push(2)
                        push(42)
                        arrayStore(TypeDescriptor.Int)

                        load(m)
                        push(1)
                        arrayLoad(TypeDescriptor.Int.arrayOf())
                        push(2)
                        arrayLoad(TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "greet",
                        MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        construct(sbCtor) {
                            push("hi ")
                        }
                        loadParam(0)
                        invokeVirtual(sbAppend)
                        invokeVirtual(sbToString)
                        returnValue(TypeDescriptor.String)
                    }

                    method(
                        "emptyOut",
                        MethodDescriptor.of(TypeDescriptor("Ljava/io/PrintStream;")),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        getStatic(FieldRef.of(System::class.java.getField("out")))
                        returnValue(TypeDescriptor("Ljava/io/PrintStream;"))
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            clazz.getMethod("longToByte", Long::class.javaPrimitiveType).invoke(null, 255L) shouldBe 0.toByte()
            clazz.getMethod("boxAndUnbox", Int::class.javaPrimitiveType).invoke(null, 0x3A) shouldBe 0x0A
            clazz.getMethod("matrixValue").invoke(null) shouldBe 42
            clazz.getMethod("greet", String::class.java).invoke(null, "opkode") shouldBe "hi opkode"
            clazz.getMethod("emptyOut").invoke(null) shouldBe System.out
        }

        test("CodeEmitter and Handles reject array NEW targets, bad newMultiArray, void fields, and bad ctors") {
            val cw = HierarchyClassWriter()
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "example/InvalidSample", null, "java/lang/Object", null)
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "test", "()V", null, null)
            mv.visitCode()
            mv.emit {
                shouldThrow<IllegalArgumentException> { newObject(InternalName("[I")) }
                shouldThrow<IllegalArgumentException> { newMultiArray(TypeDescriptor.Int, 1) }
                shouldThrow<IllegalArgumentException> { newMultiArray(TypeDescriptor("[I"), 2) }
                shouldThrow<IllegalArgumentException> { construct(InternalName("[Ljava/lang/String;")) }
                shouldThrow<IllegalArgumentException> {
                    construct(InternalName.String, MethodDescriptor.of(TypeDescriptor.Int))
                }
                shouldThrow<IllegalArgumentException> { getField(InternalName("[I"), "x", TypeDescriptor.Int) }
                shouldThrow<IllegalArgumentException> { putField(InternalName.String, "x", TypeDescriptor.Void) }
                shouldThrow<IllegalArgumentException> {
                    getStatic(InternalName("[Ljava/lang/Object;"), "x", TypeDescriptor.Int)
                }
                shouldThrow<IllegalArgumentException> { putStatic(InternalName.String, "x", TypeDescriptor.Void) }
            }

            shouldThrow<IllegalArgumentException> {
                Handles.newInvokeSpecial(InternalName("[I"), MethodDescriptor.VoidNoArgs)
            }
            shouldThrow<IllegalArgumentException> {
                Handles.getField(InternalName("[I"), "x", TypeDescriptor.Int)
            }
            shouldThrow<IllegalArgumentException> {
                Handles.putStatic(InternalName("[I"), "x", TypeDescriptor.Int)
            }
        }

        test("unbox enforces exact wrapper CHECKCAST, unboxNumber converts Number, and returnValue emits returns") {
            val className = InternalName("dev/gateguardian/opkode/test/UnboxAndReturnConst")
            val staticPublic = MethodAccess.Public + MethodAccess.Static

            val bytes =
                emitClass(className) {
                    method(
                        "exactUnboxInt",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Object),
                        staticPublic,
                    ) {
                        loadParam(0)
                        unbox(TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "exactUnboxChar",
                        MethodDescriptor.of(TypeDescriptor.Char, TypeDescriptor.Object),
                        staticPublic,
                    ) {
                        loadParam(0)
                        unbox(TypeDescriptor.Char)
                        returnValue(TypeDescriptor.Char)
                    }

                    method(
                        "looseNumberInt",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Object),
                        staticPublic,
                    ) {
                        loadParam(0)
                        unboxNumber(TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Int)
                    }

                    method("retNull", MethodDescriptor.of<String>(), staticPublic) { returnNull() }
                    method(
                        "retBool",
                        MethodDescriptor.of(TypeDescriptor.Boolean),
                        staticPublic,
                    ) {
                        push(true)
                        returnValue()
                    }
                    method(
                        "retByte",
                        MethodDescriptor.of(TypeDescriptor.Byte),
                        staticPublic,
                    ) {
                        push(7.toByte())
                        returnValue()
                    }
                    method(
                        "retShort",
                        MethodDescriptor.of(TypeDescriptor.Short),
                        staticPublic,
                    ) {
                        push(300.toShort())
                        returnValue()
                    }
                    method("retChar", MethodDescriptor.of(TypeDescriptor.Char), staticPublic) {
                        push('Z')
                        returnValue()
                    }
                    method("retInt", MethodDescriptor.of(TypeDescriptor.Int), staticPublic) {
                        push(42)
                        returnValue()
                    }
                    method("retLong", MethodDescriptor.of(TypeDescriptor.Long), staticPublic) {
                        push(99L)
                        returnValue()
                    }
                    method("retFloat", MethodDescriptor.of(TypeDescriptor.Float), staticPublic) {
                        push(1.5f)
                        returnValue()
                    }
                    method(
                        "retDouble",
                        MethodDescriptor.of(TypeDescriptor.Double),
                        staticPublic,
                    ) {
                        push(2.5)
                        returnValue()
                    }
                    method(
                        "retString",
                        MethodDescriptor.of(TypeDescriptor.String),
                        staticPublic,
                    ) {
                        push("ok")
                        returnValue()
                    }

                    method("rejectInvalidUnboxNumber", MethodDescriptor.VoidNoArgs, staticPublic) {
                        shouldThrow<IllegalArgumentException> { unboxNumber(TypeDescriptor.Boolean) }
                        shouldThrow<IllegalArgumentException> { unboxNumber(TypeDescriptor.Char) }
                        shouldThrow<IllegalArgumentException> { unbox(TypeDescriptor.Void) }
                        returnVoid()
                    }
                }

            val cls = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(bytes))
            val exactInt = cls.getMethod("exactUnboxInt", Any::class.java)
            exactInt.invoke(null, 123) shouldBe 123
            val ex = shouldThrow<java.lang.reflect.InvocationTargetException> { exactInt.invoke(null, 123L) }
            (ex.cause is ClassCastException) shouldBe true

            cls.getMethod("exactUnboxChar", Any::class.java).invoke(null, 'A') shouldBe 'A'
            cls.getMethod("looseNumberInt", Any::class.java).invoke(null, 123L) shouldBe 123

            cls.getMethod("retNull").invoke(null) shouldBe null
            cls.getMethod("retBool").invoke(null) shouldBe true
            cls.getMethod("retByte").invoke(null) shouldBe 7.toByte()
            cls.getMethod("retShort").invoke(null) shouldBe 300.toShort()
            cls.getMethod("retChar").invoke(null) shouldBe 'Z'
            cls.getMethod("retInt").invoke(null) shouldBe 42
            cls.getMethod("retLong").invoke(null) shouldBe 99L
            cls.getMethod("retFloat").invoke(null) shouldBe 1.5f
            cls.getMethod("retDouble").invoke(null) shouldBe 2.5
            cls.getMethod("retString").invoke(null) shouldBe "ok"
        }

        test("array invokeVirtual/Handles.invokeVirtual, and non-virtual array owner rejections") {
            val className = InternalName("dev/gateguardian/opkode/test/ArrayInvokeAndReturnRef")
            val staticPublic = MethodAccess.Public + MethodAccess.Static
            val intArrName = InternalName("[I")
            val intArrType = TypeDescriptor("[I")
            val cloneDesc = MethodDescriptor.of(TypeDescriptor.Object)

            val bytes =
                emitClass(className) {
                    method("cloneInts", MethodDescriptor.of(intArrType, intArrType), staticPublic) {
                        loadParam(0)
                        invokeVirtual(intArrName, "clone", cloneDesc)
                        checkCast(intArrName)
                        returnValue()
                    }
                    method("rejectArrayOwners", MethodDescriptor.VoidNoArgs, staticPublic) {
                        shouldThrow<IllegalArgumentException> {
                            invokeVirtual(intArrName, "clone", cloneDesc, isInterface = true)
                        }
                        shouldThrow<IllegalArgumentException> {
                            invokeSpecial(intArrName, "clone", cloneDesc)
                        }
                        shouldThrow<IllegalArgumentException> {
                            invokeSpecial(MethodRef(intArrName, "clone", cloneDesc))
                        }
                        shouldThrow<IllegalArgumentException> {
                            invokeStatic(intArrName, "of", MethodDescriptor.VoidNoArgs)
                        }
                        shouldThrow<IllegalArgumentException> {
                            invokeStatic(MethodRef(intArrName, "of", MethodDescriptor.VoidNoArgs))
                        }
                        shouldThrow<IllegalArgumentException> {
                            invokeInterface(intArrName, "run", MethodDescriptor.VoidNoArgs)
                        }
                        shouldThrow<IllegalArgumentException> {
                            invokeInterface(
                                MethodRef(intArrName, "run", MethodDescriptor.VoidNoArgs, isInterface = false),
                            )
                        }
                        returnVoid()
                    }
                }

            val cls = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(bytes))
            val input = intArrayOf(1, 2, 3)
            val cloned = cls.getMethod("cloneInts", IntArray::class.java).invoke(null, input) as IntArray
            cloned.toList() shouldBe listOf(1, 2, 3)
            (cloned !== input) shouldBe true

            Handles.invokeVirtual(intArrName, "clone", cloneDesc).owner shouldBe "[I"
            shouldThrow<IllegalArgumentException> {
                Handles.invokeStatic(intArrName, "m", MethodDescriptor.VoidNoArgs)
            }
            shouldThrow<IllegalArgumentException> {
                Handles.invokeSpecial(intArrName, "m", MethodDescriptor.VoidNoArgs)
            }
            shouldThrow<IllegalArgumentException> {
                Handles.invokeInterface(intArrName, "m", MethodDescriptor.VoidNoArgs)
            }
        }

        test("emits legacy JSR/RET and resolves named labels via markLabel(name)") {
            val mn =
                MethodNode((MethodAccess.Public + MethodAccess.Static).raw, "m", "()V", null, null)
            mn.emit {
                jsr(label("sub"))
                markLabel("sub")
                ret(2)
                returnVoid()
            }

            val jump = mn.instructions[0] as JumpInsnNode
            jump.opcode shouldBe Opcodes.JSR
            jump.label.label shouldBe (mn.instructions[1] as LabelNode).label
            val retInsn = mn.instructions[2] as VarInsnNode
            retInsn.opcode shouldBe Opcodes.RET
            retInsn.`var` shouldBe 2
        }

        test("label() keys on arbitrary objects and localVariable writes raw LVT entries") {
            val mn =
                MethodNode((MethodAccess.Public + MethodAccess.Static).raw, "m", "()V", null, null)
            val sentinel = Any()
            mn.emit {
                label(sentinel) shouldBe label(sentinel)
                label(7) shouldBe label(7)
                (label("7") === label(7)) shouldBe false

                val start = markLabel("lvtStart")
                val end = markLabel("lvtEnd")
                localVariable(
                    "items",
                    TypeDescriptor("Ljava/util/List;"),
                    "Ljava/util/List<Ljava/lang/String;>;",
                    start,
                    end,
                    0,
                )
                returnVoid()
            }

            val lvt = mn.localVariables
            lvt.size shouldBe 1
            val entry = lvt[0]
            entry.name shouldBe "items"
            entry.desc shouldBe "Ljava/util/List;"
            entry.signature shouldBe "Ljava/util/List<Ljava/lang/String;>;"
            entry.index shouldBe 0
        }
    })

private fun buildSingleClass(
    name: InternalName,
    body: (ClassWriter) -> Unit,
): ByteArray {
    val cw = HierarchyClassWriter()
    cw.visit(
        Opcodes.V1_8,
        (ClassAccess.Public + ClassAccess.Super).raw,
        name.value,
        null,
        InternalName.Object.value,
        null,
    )
    body(cw)
    cw.visitEnd()
    return cw.toByteArray()
}
