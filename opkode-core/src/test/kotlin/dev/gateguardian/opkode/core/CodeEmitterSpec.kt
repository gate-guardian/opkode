package dev.gateguardian.opkode.core

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.FieldRef
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.MethodRef
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dsl.emitClass
import dev.gateguardian.opkode.core.dynamic.Handles
import dev.gateguardian.opkode.core.emit.CodeEmitter
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.emit
import dev.gateguardian.opkode.core.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

class CodeEmitterSpec :
    FunSpec({
        test("emits boundary constants including -0.0f / -0.0, Byte/Short/Char, and Class/MethodType tokens") {
            val className = InternalName("dev/gateguardian/opkode/core/emit/ConstSample")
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

            val verified = BytecodeVerifier.verifyBytecode(bytes)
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

        test("emits arithmetic, conversions, boxing, arrays, multiANewArray, slot-aware pop/dup, and ref overloads") {
            val className = InternalName("dev/gateguardian/opkode/core/emit/OpsSample")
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
                        loadParameter(0)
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
                        loadParameter(0)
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
                        multiANewArray(intArr2d, 2)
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
                        loadParameter(0)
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

            val verified = BytecodeVerifier.verifyBytecode(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            clazz.getMethod("longToByte", Long::class.javaPrimitiveType).invoke(null, 255L) shouldBe 0.toByte()
            clazz.getMethod("boxAndUnbox", Int::class.javaPrimitiveType).invoke(null, 0x3A) shouldBe 0x0A
            clazz.getMethod("matrixValue").invoke(null) shouldBe 42
            clazz.getMethod("greet", String::class.java).invoke(null, "opkode") shouldBe "hi opkode"
            clazz.getMethod("emptyOut").invoke(null) shouldBe System.out
        }

        test("CodeEmitter and Handles reject array NEW targets, bad multiANewArray, void fields, and bad ctors") {
            val cw = HierarchyClassWriter()
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "example/InvalidSample", null, "java/lang/Object", null)
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "test", "()V", null, null)
            mv.visitCode()
            mv.emit {
                shouldThrow<IllegalArgumentException> { newObject(InternalName("[I")) }
                shouldThrow<IllegalArgumentException> { multiANewArray(TypeDescriptor.Int, 1) }
                shouldThrow<IllegalArgumentException> { multiANewArray(TypeDescriptor("[I"), 2) }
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
