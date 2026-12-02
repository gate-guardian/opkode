package dev.gateguardian.opkode.core.dsl

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.InnerClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.access.ParameterAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.hierarchy.ClassHeader
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.cached
import dev.gateguardian.opkode.core.hierarchy.plus
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class ClassAndMethodBuilderSpec :
    FunSpec({
        test("emitClass emits fields, ConstantValue initializers, clinit, constructor, innerClass, and methods") {
            val className = InternalName("dev/gateguardian/opkode/core/dsl/test/Counter")
            val bytes =
                emitClass(className) {
                    sourceInfo("Counter.kt")
                    innerClass(
                        InternalName("dev/gateguardian/opkode/core/dsl/test/Counter\$Inner"),
                        outerName = className,
                        innerName = "Inner",
                        access = InnerClassAccess.Public + InnerClassAccess.Static,
                    )

                    val staticConst = FieldAccess.Public + FieldAccess.Static + FieldAccess.Final
                    field("FLAG", TypeDescriptor.Boolean, staticConst, value = true)
                    field("BYTE_CONST", TypeDescriptor.Byte, staticConst, value = 7.toByte())
                    field("CHAR_CONST", TypeDescriptor.Char, staticConst, value = 'K')
                    field("SHORT_CONST", TypeDescriptor.Short, staticConst, value = 300.toShort())
                    field("INT_CONST", TypeDescriptor.Int, staticConst, value = 42)
                    field("TAG", TypeDescriptor.String, staticConst, value = "opkode")
                    field("DYNAMIC_TAG", TypeDescriptor.String, staticConst)
                    field("value", TypeDescriptor.Int, FieldAccess.Private)

                    clinit {
                        push("init-ok")
                        putStatic(className, "DYNAMIC_TAG", TypeDescriptor.String)
                        returnVoid()
                    }

                    constructor(MethodDescriptor.of(TypeDescriptor.Void, TypeDescriptor.Int)) {
                        parameterInfo("initial", ParameterAccess.Final)
                        loadThis()
                        invokeSpecial(InternalName.Object, "<init>", MethodDescriptor.VoidNoArgs)
                        loadThis()
                        loadParameter(0)
                        putField(className, "value", TypeDescriptor.Int)
                        returnVoid()
                    }

                    method("addAndGet", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int)) {
                        loadThis()
                        dup()
                        getField(className, "value", TypeDescriptor.Int)
                        loadParameter(0)
                        add(TypeDescriptor.Int)
                        dupX1()
                        putField(className, "value", TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verifyBytecode(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            clazz.getField("FLAG").getBoolean(null) shouldBe true
            clazz.getField("BYTE_CONST").getByte(null) shouldBe 7.toByte()
            clazz.getField("CHAR_CONST").getChar(null) shouldBe 'K'
            clazz.getField("SHORT_CONST").getShort(null) shouldBe 300.toShort()
            clazz.getField("INT_CONST").getInt(null) shouldBe 42
            clazz.getField("TAG").get(null) shouldBe "opkode"
            clazz.getField("DYNAMIC_TAG").get(null) shouldBe "init-ok"

            val instance = clazz.getConstructor(Int::class.javaPrimitiveType).newInstance(10)
            clazz.getMethod("addAndGet", Int::class.javaPrimitiveType).invoke(instance, 32) shouldBe 42
        }

        test("emitInterface supports abstract and default methods implemented by emitClass") {
            val ifaceName = InternalName("dev/gateguardian/opkode/core/dsl/test/Greeter")
            val implName = InternalName("dev/gateguardian/opkode/core/dsl/test/FriendlyGreeter")

            val ifaceBytes =
                emitInterface(ifaceName) {
                    abstractMethod("name", MethodDescriptor.of(TypeDescriptor.String))
                    method("greet", MethodDescriptor.of(TypeDescriptor.String)) {
                        push("Hello, ")
                        loadThis()
                        invokeInterface(ifaceName, "name", MethodDescriptor.of(TypeDescriptor.String))
                        invokeVirtual(
                            InternalName.String,
                            "concat",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )
                        returnValue(TypeDescriptor.String)
                    }
                }

            val implBytes =
                emitClass(implName, interfaces = listOf(ifaceName)) {
                    defaultConstructor()
                    method("name", MethodDescriptor.of(TypeDescriptor.String)) {
                        push("World")
                        returnValue(TypeDescriptor.String)
                    }
                }

            val loader = InMemoryClassLoader()
            val classes = loader.loadAll(ifaceBytes, implBytes)
            BytecodeVerifier.verifyBytecode(ifaceBytes, loader = loader)
            BytecodeVerifier.verifyBytecode(implBytes, loader = loader)

            val implClass = classes.getValue(implName.binaryName)
            val instance = implClass.getConstructor().newInstance()
            implClass.getMethod("greet").invoke(instance) shouldBe "Hello, World"
        }

        test("MethodBuilder allocates double-width slots, supports withLocal slot reuse, and buildMethod") {
            val className = InternalName("dev/gateguardian/opkode/core/dsl/test/SlotsSample")
            val desc =
                MethodDescriptor.of(
                    TypeDescriptor.Double,
                    TypeDescriptor.Int,
                    TypeDescriptor.Long,
                    TypeDescriptor.Double,
                )
            val bytes =
                emitClass(className) {
                    defaultConstructor()
                    method("compute", desc) {
                        val pInt = parameter(0, "count")
                        val pLong = parameter(1, "factor")
                        val pDouble = parameter(2, "bias")
                        val tempLong = newLocal(TypeDescriptor.Long, "scaled")
                        val tempInt = newLocal(TypeDescriptor.Int, "adjusted")

                        pInt.slot shouldBe 1
                        pLong.slot shouldBe 2
                        pDouble.slot shouldBe 4
                        tempLong.slot shouldBe 6
                        tempInt.slot shouldBe 8

                        load(pInt)
                        convertPrimitive(TypeDescriptor.Int, TypeDescriptor.Long)
                        load(pLong)
                        mul(TypeDescriptor.Long)
                        store(tempLong)

                        load(pInt)
                        store(tempInt)
                        iinc(tempInt, 1)

                        load(tempLong)
                        convertPrimitive(TypeDescriptor.Long, TypeDescriptor.Double)
                        load(tempInt)
                        convertPrimitive(TypeDescriptor.Int, TypeDescriptor.Double)
                        add(TypeDescriptor.Double)
                        load(pDouble)
                        add(TypeDescriptor.Double)
                        returnValue(TypeDescriptor.Double)
                    }

                    method(
                        "scopedReuse",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        var firstSlot = -1
                        var secondSlot = -1
                        var longSlot = -1
                        withLocal(TypeDescriptor.Int, "first") { x ->
                            firstSlot = x.slot
                            loadParameter(0)
                            push(1)
                            add(TypeDescriptor.Int)
                            store(x)
                        }
                        withLocal(TypeDescriptor.Int, "second") { y ->
                            secondSlot = y.slot
                            loadParameter(0)
                            push(2)
                            add(TypeDescriptor.Int)
                            store(y)
                            load(y)
                        }
                        // Slot reused for second int
                        secondSlot shouldBe firstSlot
                        withLocal(TypeDescriptor.Long, "wide") { w ->
                            longSlot = w.slot
                            convertPrimitive(TypeDescriptor.Int, TypeDescriptor.Long)
                            store(w)
                            load(w)
                            convertPrimitive(TypeDescriptor.Long, TypeDescriptor.Int)
                        }
                        (longSlot >= firstSlot).shouldBe(true)
                        returnValue(TypeDescriptor.Int)
                    }

                    method(
                        "staticNoThis",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        shouldThrow<IllegalStateException> { thisLocal }
                        loadAllParameters()
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verifyBytecode(bytes)
            val lvtEntries = collectLvt(verified, "compute")
            lvtEntries.shouldContainExactly(
                Triple("count", "I", 1),
                Triple("factor", "J", 2),
                Triple("bias", "D", 4),
                Triple("scaled", "J", 6),
                Triple("adjusted", "I", 8),
            )
            val scopedLvt = collectLvt(verified, "scopedReuse")
            scopedLvt.map { it.first } shouldBe listOf("first", "second", "wide")
            scopedLvt[0].third shouldBe scopedLvt[1].third

            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            val instance = clazz.getConstructor().newInstance()
            val result =
                clazz
                    .getMethod(
                        "compute",
                        Int::class.javaPrimitiveType,
                        Long::class.javaPrimitiveType,
                        Double::class.javaPrimitiveType,
                    ).invoke(instance, 3, 10L, 0.5)
            result shouldBe 34.5
            clazz.getMethod("scopedReuse", Int::class.javaPrimitiveType).invoke(null, 40) shouldBe 42
            clazz.getMethod("staticNoThis", Int::class.javaPrimitiveType).invoke(null, 9) shouldBe 9
        }

        test("MethodVisitor.buildMethod populates standalone MethodVisitor") {
            val owner = InternalName("dev/gateguardian/opkode/core/dsl/test/StandaloneMv")
            val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, owner.value, null, "java/lang/Object", null)
            val desc = MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int)
            cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "inc", desc.value, null, null).buildMethod(
                owner = owner,
                access = MethodAccess.Public + MethodAccess.Static,
                name = "inc",
                descriptor = desc,
            ) {
                val p = parameter(0, "x")
                load(p)
                push(1)
                add(TypeDescriptor.Int)
                returnValue(TypeDescriptor.Int)
            }
            cw.visitEnd()

            val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verifyBytecode(cw.toByteArray()))
            clazz.getMethod("inc", Int::class.javaPrimitiveType).invoke(null, 41) shouldBe 42
        }

        test("emitClass respects ClassWriteOptions DSL with unloaded ClassHierarchyResolver") {
            val baseName = InternalName("dev/gateguardian/opkode/core/dsl/test/BaseObj")
            val leftName = InternalName("dev/gateguardian/opkode/core/dsl/test/LeftObj")
            val rightName = InternalName("dev/gateguardian/opkode/core/dsl/test/RightObj")
            val userName = InternalName("dev/gateguardian/opkode/core/dsl/test/UserObj")

            val baseBytes =
                emitClass(baseName, ClassAccess.Public + ClassAccess.Abstract) {
                    defaultConstructor()
                    abstractMethod("id", MethodDescriptor.of(TypeDescriptor.Int))
                }
            val leftBytes =
                emitClass(leftName, superName = baseName) {
                    defaultConstructor()
                    method("id", MethodDescriptor.of(TypeDescriptor.Int)) {
                        push(1)
                        returnValue(TypeDescriptor.Int)
                    }
                }
            val rightBytes =
                emitClass(rightName, superName = baseName) {
                    defaultConstructor()
                    method("id", MethodDescriptor.of(TypeDescriptor.Int)) {
                        push(2)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val customResolver =
                (
                    ClassHierarchyResolver.fromHeaders(
                        ClassHeader.fromBytes(baseBytes),
                        ClassHeader.fromBytes(leftBytes),
                        ClassHeader.fromBytes(rightBytes),
                    ) + ClassHierarchyResolver.ofClassLoader()
                ).cached()
            val options =
                ClassWriteOptions {
                    resolver = customResolver
                }
            options.copy { lenientHierarchy = true }.lenientHierarchy shouldBe true

            val userBytes =
                emitClass(userName, options = options) {
                    method(
                        "pick",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Boolean),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParameter(0)
                        ifThenElse(
                            Condition.IsTrue,
                            thenBlock = { construct(leftName) },
                            elseBlock = { construct(rightName) },
                        )
                        invokeVirtual(baseName, "id", MethodDescriptor.of(TypeDescriptor.Int))
                        returnValue(TypeDescriptor.Int)
                    }
                }

            // Verify userBytes completely offline without a ClassLoader!
            BytecodeVerifier.verifyBytecode(userBytes, resolver = customResolver)

            val loaded = InMemoryClassLoader().loadAll(baseBytes, leftBytes, rightBytes, userBytes)
            val userClass = loaded.getValue(userName.binaryName)
            val pick = userClass.getMethod("pick", Boolean::class.javaPrimitiveType)
            pick.invoke(null, true) shouldBe 1
            pick.invoke(null, false) shouldBe 2
        }

        test("ClassBuilder validates ConstantValue compatibility and constructor signatures") {
            val staticConst = FieldAccess.Public + FieldAccess.Static + FieldAccess.Final
            emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/ValidConstSample")) {
                field("LONG_VAL", TypeDescriptor.Long, staticConst, value = 123L)
                field("FLOAT_VAL", TypeDescriptor.Float, staticConst, value = 1.5f)
                field("DOUBLE_VAL", TypeDescriptor.Double, staticConst, value = 2.5)
            }

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadConst1")) {
                    field("LONG_BAD", TypeDescriptor.Long, staticConst, value = 0)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadConst2")) {
                    field("INT_BAD", TypeDescriptor.Int, staticConst, value = true)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadConst3")) {
                    field("OBJ_BAD", TypeDescriptor.Object, staticConst, value = "str")
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadConst4")) {
                    field("STR_BAD", TypeDescriptor.String, staticConst, value = 1)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadCtorRet")) {
                    constructor(MethodDescriptor.of(TypeDescriptor.Int)) { returnValue(TypeDescriptor.Int) }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadCtorStatic")) {
                    constructor(MethodDescriptor.VoidNoArgs, access = MethodAccess.Public + MethodAccess.Static) {
                        returnVoid()
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/core/dsl/test/BadInitMethod")) {
                    method("<init>", MethodDescriptor.of(TypeDescriptor.Int)) { returnValue(TypeDescriptor.Int) }
                }
            }
        }
    })

private fun collectLvt(
    bytecode: ByteArray,
    methodName: String,
): List<Triple<String, String, Int>> {
    val entries = ArrayList<Triple<String, String, Int>>()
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
                    override fun visitLocalVariable(
                        varName: String,
                        varDesc: String,
                        varSig: String?,
                        start: Label,
                        end: Label,
                        index: Int,
                    ) {
                        entries += Triple(varName, varDesc, index)
                    }
                }
            }
        },
        0,
    )
    return entries.sortedBy { it.third }
}
