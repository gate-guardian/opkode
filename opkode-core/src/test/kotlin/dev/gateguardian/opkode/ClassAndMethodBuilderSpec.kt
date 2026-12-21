package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InnerClassAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ParameterAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import dev.gateguardian.opkode.util.VerificationOptions
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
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
            val className = InternalName("dev/gateguardian/opkode/dsl/test/Counter")
            val bytes =
                emitClass(className) {
                    sourceInfo("Counter.kt")
                    innerClass(
                        InternalName("dev/gateguardian/opkode/dsl/test/Counter\$Inner"),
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
                        paramInfo("initial", ParameterAccess.Final)
                        loadThis()
                        invokeSpecial(InternalName.Object, "<init>", MethodDescriptor.VoidNoArgs)
                        loadThis()
                        loadParam(0)
                        putField(className, "value", TypeDescriptor.Int)
                        returnVoid()
                    }

                    method("addAndGet", MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int)) {
                        loadThis()
                        dup()
                        getField(className, "value", TypeDescriptor.Int)
                        loadParam(0)
                        add(TypeDescriptor.Int)
                        dupX1()
                        putField(className, "value", TypeDescriptor.Int)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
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
            val ifaceName = InternalName("dev/gateguardian/opkode/dsl/test/Greeter")
            val implName = InternalName("dev/gateguardian/opkode/dsl/test/FriendlyGreeter")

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
            val loaderOptions =
                VerificationOptions(hierarchy = ClassHierarchyResolver.ofClassLoader(loader).cached().toHierarchy())
            BytecodeVerifier.verify(ifaceBytes, loaderOptions)
            BytecodeVerifier.verify(implBytes, loaderOptions)

            val implClass = classes.getValue(implName.binaryName)
            val instance = implClass.getConstructor().newInstance()
            implClass.getMethod("greet").invoke(instance) shouldBe "Hello, World"
        }

        test("MethodBuilder allocates double-width slots, supports withLocal slot reuse, and emitMethod") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/SlotsSample")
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
                    method("forward", desc) {
                        loadThis()
                        loadAllParams()
                        invokeVirtual(className, "compute", desc)
                        returnValue()
                    }
                    method("compute", desc) {
                        val pInt = param(0, "count")
                        val pLong = param(1, "factor")
                        val pDouble = param(2, "bias")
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
                            loadParam(0)
                            push(1)
                            add(TypeDescriptor.Int)
                            store(x)
                        }
                        withLocal(TypeDescriptor.Int, "second") { y ->
                            secondSlot = y.slot
                            loadParam(0)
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
                        loadAllParams()
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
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
                        "forward",
                        Int::class.javaPrimitiveType,
                        Long::class.javaPrimitiveType,
                        Double::class.javaPrimitiveType,
                    )
                    .invoke(instance, 3, 10L, 0.5)
            result shouldBe 34.5
            clazz.getMethod("scopedReuse", Int::class.javaPrimitiveType).invoke(null, 40) shouldBe 42
            clazz.getMethod("staticNoThis", Int::class.javaPrimitiveType).invoke(null, 9) shouldBe 9
        }

        test("delegating named parameters and locals reuses their slots and replaces their LVT names") {
            val bytes =
                buildClass(InternalName("example/Delegates")) {
                    method("copy", MethodDescriptor.of(TypeDescriptor.Long, TypeDescriptor.Long)) {
                        val input by param(0, "original")
                        val temp by newLocal<Long>("temporary")
                        val result by temp
                        load(input)
                        store(result)
                        load(result)
                        returnValue()
                    }
                }
            collectLvt(BytecodeVerifier.verify(bytes), "copy")
                .shouldContainExactly(
                    Triple("input", "J", 1),
                    Triple("result", "J", 3),
                )
        }

        test("MethodVisitor.emitCode populates standalone MethodVisitor") {
            val owner = InternalName("dev/gateguardian/opkode/dsl/test/StandaloneMv")
            val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, owner.value, null, "java/lang/Object", null)
            val desc = MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int)
            cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "inc", desc.value, null, null).emitCode(
                owner = owner,
                access = MethodAccess.Public + MethodAccess.Static,
                name = "inc",
                descriptor = desc,
            ) {
                val p = param(0, "x")
                load(p)
                push(1)
                add(TypeDescriptor.Int)
                returnValue(TypeDescriptor.Int)
            }
            cw.visitEnd()

            val clazz = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(cw.toByteArray()))
            clazz.getMethod("inc", Int::class.javaPrimitiveType).invoke(null, 41) shouldBe 42
        }

        test("ClassVisitor.emitMethod and emitField append members in visitEnd, and emit allows non-local return") {
            val baseBytes =
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/StreamingTarget")) {
                    defaultConstructor()
                }
            val targetName = InternalName("dev/gateguardian/opkode/dsl/test/StreamingTarget")

            val cr = ClassReader(baseBytes)
            val cw = HierarchyClassWriter()
            cr.accept(
                object : ClassVisitor(Opcodes.ASM9, cw) {
                    override fun visitEnd() {
                        emitField<Int>(
                            "ADDED_CONST",
                            FieldAccess.Public + FieldAccess.Static + FieldAccess.Final,
                            value = 7,
                        )
                        emitMethod(
                            owner = targetName,
                            name = "compute",
                            descriptor = MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                            access = MethodAccess.Public + MethodAccess.Static,
                        ) {
                            val x by param(0)
                            val doubled by newLocal<Int>()
                            load(x)
                            push(2)
                            mul(TypeDescriptor.Int)
                            store(doubled)
                            load(doubled)
                            getStatic(targetName, "ADDED_CONST", TypeDescriptor.Int)
                            add(TypeDescriptor.Int)
                            returnValue(TypeDescriptor.Int)
                        }
                        super.visitEnd()
                    }
                },
                0,
            )

            val cls = InMemoryClassLoader().defineAndVerify(BytecodeVerifier.verify(cw.toByteArray()))
            cls.getField("ADDED_CONST").getInt(null) shouldBe 7
            cls.getMethod("compute", Int::class.javaPrimitiveType).invoke(null, 5) shouldBe 17

            // Verify MethodVisitor.emit allows non-local return inside a second-layer inline helper
            val cw2 = HierarchyClassWriter()
            cw2.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "example/NonLocalEmit", null, "java/lang/Object", null)
            val mv2 = cw2.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "noop", "()V", null, null)
            mv2.visitCode()
            val earlyExitResult = run {
                emitWithWrapper(mv2) {
                    returnVoid()
                    return@run 99
                }
                0
            }
            mv2.visitMaxs(0, 0)
            mv2.visitEnd()
            cw2.visitEnd()
            earlyExitResult shouldBe 99
            BytecodeVerifier.verify(cw2.toByteArray())
        }

        test("HierarchyClassWriter computes stack frames cleanly with unloaded ClassHierarchy") {
            val baseName = InternalName("dev/gateguardian/opkode/dsl/test/BaseObj")
            val leftName = InternalName("dev/gateguardian/opkode/dsl/test/LeftObj")
            val rightName = InternalName("dev/gateguardian/opkode/dsl/test/RightObj")
            val userName = InternalName("dev/gateguardian/opkode/dsl/test/UserObj")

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

            val customHierarchy =
                (ClassHierarchyResolver.of(
                        ClassInfo.ofBytes(baseBytes),
                        ClassInfo.ofBytes(leftBytes),
                        ClassInfo.ofBytes(rightBytes),
                    ) + ClassHierarchyResolver.Default)
                    .cached()
                    .toHierarchy()
            customHierarchy.lenient().isLenient.shouldBeTrue()

            val userBytes =
                emitClass(userName, hierarchy = customHierarchy) {
                    method(
                        "pick",
                        MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Boolean),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParam(0)
                        ifThenElse(
                            Comparison.IsTrue,
                            thenBlock = { construct(leftName) },
                            elseBlock = { construct(rightName) },
                        )
                        invokeVirtual(baseName, "id", MethodDescriptor.of(TypeDescriptor.Int))
                        returnValue(TypeDescriptor.Int)
                    }
                }

            // Verify userBytes completely offline without a ClassLoader!
            BytecodeVerifier.verify(userBytes, VerificationOptions(hierarchy = customHierarchy))

            val loaded = InMemoryClassLoader().loadAll(baseBytes, leftBytes, rightBytes, userBytes)
            val userClass = loaded.getValue(userName.binaryName)
            val pick = userClass.getMethod("pick", Boolean::class.javaPrimitiveType)
            pick.invoke(null, true) shouldBe 1
            pick.invoke(null, false) shouldBe 2
        }

        test("ClassBuilder validates ConstantValue compatibility and constructor signatures") {
            val staticConst = FieldAccess.Public + FieldAccess.Static + FieldAccess.Final
            emitClass(InternalName("dev/gateguardian/opkode/dsl/test/ValidConstSample")) {
                field("LONG_VAL", TypeDescriptor.Long, staticConst, value = 123L)
                field("FLOAT_VAL", TypeDescriptor.Float, staticConst, value = 1.5f)
                field("DOUBLE_VAL", TypeDescriptor.Double, staticConst, value = 2.5)
            }

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadConst1")) {
                    field("LONG_BAD", TypeDescriptor.Long, staticConst, value = 0)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadConst2")) {
                    field("INT_BAD", TypeDescriptor.Int, staticConst, value = true)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadConst3")) {
                    field("OBJ_BAD", TypeDescriptor.Object, staticConst, value = "str")
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadConst4")) {
                    field("STR_BAD", TypeDescriptor.String, staticConst, value = 1)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadCtorRet")) {
                    constructor(MethodDescriptor.of(TypeDescriptor.Int)) { returnValue(TypeDescriptor.Int) }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadCtorStatic")) {
                    constructor(MethodDescriptor.VoidNoArgs, access = MethodAccess.Public + MethodAccess.Static) {
                        returnVoid()
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadInitMethod")) {
                    method("<init>", MethodDescriptor.of(TypeDescriptor.Int)) { returnValue(TypeDescriptor.Int) }
                }
            }
        }

        test("classType, ownerType, and class-only !isArray guards behave as expected") {
            val hostName = InternalName("dev/gateguardian/opkode/dsl/test/OwnerAndClassType")
            val bytes =
                emitClass(hostName) {
                    classType shouldBe hostName.toTypeDescriptor()
                    defaultConstructor()
                    method("selfType", MethodDescriptor.of(classType), MethodAccess.Public + MethodAccess.Static) {
                        ownerType shouldBe hostName.toTypeDescriptor()
                        pushNull()
                        returnValue()
                    }
                }
            BytecodeVerifier.verify(bytes)

            val arrName = InternalName("[I")
            shouldThrow<IllegalArgumentException> { emitClass(arrName) {} }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadSuper"), superName = arrName) {}
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadIface"), interfaces = listOf(arrName)) {}
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadInner1")) {
                    innerClass(arrName)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadInner2")) {
                    innerClass(InternalName("example/Inner"), outerName = arrName)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadMethodEx")) {
                    method("m", MethodDescriptor.VoidNoArgs, exceptions = listOf(arrName)) {
                        returnVoid()
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitInterface(InternalName("example/BadAbstractEx")) {
                    abstractMethod("m", MethodDescriptor.VoidNoArgs, exceptions = listOf(arrName))
                }
            }

            val cw = ClassWriter(0)
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "example/BadBuildMethodOwner", null, "java/lang/Object", null)
            shouldThrow<IllegalArgumentException> {
                cw.emitMethod(arrName, "m", MethodDescriptor.VoidNoArgs) { returnVoid() }
            }
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "m", "()V", null, null)
            shouldThrow<IllegalArgumentException> {
                mv.emitCode(arrName, "m", MethodDescriptor.VoidNoArgs) { returnVoid() }
            }
        }

        test("outerClass, nestHost, nestMember, permittedSubclass, and module provides reject array InternalName") {
            val arrName = InternalName("[I")
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadOuter")) { outerClass(arrName) }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadNestHost"), version = ClassVersion.Java11) { nestHost(arrName) }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("example/BadNestMember"), version = ClassVersion.Java11) {
                    nestMember(arrName)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitInterface(InternalName("example/BadSealed"), version = ClassVersion.Java17) {
                    permittedSubclass(arrName)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitModule("com.example.bad") {
                    provides(InternalName("com/example/Spi"), listOf(arrName))
                }
            }
        }

        test("invokeSuperConstructor emits aload_0, arguments, and invokespecial inside <init>") {
            val className = InternalName("dev/gateguardian/opkode/dsl/test/SuperCtor")
            val superName = InternalName("dev/gateguardian/opkode/dsl/test/SuperBase")
            val superBytes =
                emitClass(superName) {
                    constructor(MethodDescriptor.of(TypeDescriptor.Void, TypeDescriptor.Int)) {
                        invokeSuperConstructor(InternalName.Object)
                        loadThis()
                        loadParam(0)
                        putField(superName, "base", TypeDescriptor.Int)
                        returnVoid()
                    }
                    field("base", TypeDescriptor.Int, FieldAccess.Public)
                }
            val bytes =
                emitClass(className, superName = superName) {
                    field("value", TypeDescriptor.Int, FieldAccess.Public)
                    constructor(MethodDescriptor.of(TypeDescriptor.Void, TypeDescriptor.Int)) {
                        invokeSuperConstructor(
                            superName,
                            MethodDescriptor.of(TypeDescriptor.Void, TypeDescriptor.Int),
                        ) {
                            push(7)
                        }
                        loadThis()
                        loadParam(0)
                        putField(className, "value", TypeDescriptor.Int)
                        returnVoid()
                    }
                }

            val loader = InMemoryClassLoader()
            loader.defineAndVerify(BytecodeVerifier.verify(superBytes))
            val clazz = loader.defineAndVerify(BytecodeVerifier.verify(bytes))

            val instance = clazz.getConstructor(Int::class.javaPrimitiveType).newInstance(5)
            clazz.getDeclaredField("value").getInt(instance) shouldBe 5
            instance.javaClass.superclass.getDeclaredField("base").getInt(instance) shouldBe 7

            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadSuperCtorCall")) {
                    method("notCtor", MethodDescriptor.VoidNoArgs) {
                        invokeSuperConstructor(InternalName.Object)
                        returnVoid()
                    }
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/BadSuperCtorDesc")) {
                    constructor {
                        invokeSuperConstructor(
                            InternalName.Object,
                            MethodDescriptor.of(TypeDescriptor.Int),
                        )
                        returnVoid()
                    }
                }
            }
        }

        test("version-gated attributes reject classfile versions below their introduction") {
            val host = InternalName("dev/gateguardian/opkode/dsl/test/Host")
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/LowNestHost"), version = ClassVersion.Java8) {
                    nestHost(host)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(
                    InternalName("dev/gateguardian/opkode/dsl/test/LowNestMember"),
                    version = ClassVersion.Java10,
                ) {
                    nestMember(host)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/LowPermits"), version = ClassVersion.Java14) {
                    permittedSubclass(host)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/LowRecComp"), version = ClassVersion.Java15) {
                    recordComponent("x", TypeDescriptor.Int)
                }
            }
            shouldThrow<IllegalArgumentException> {
                emitRecord(InternalName("dev/gateguardian/opkode/dsl/test/LowRecord"), version = ClassVersion.Java15) {}
            }
            shouldThrow<IllegalArgumentException> {
                emitEnum(InternalName("dev/gateguardian/opkode/dsl/test/LowEnum"), version = ClassVersion.ofJava(4)) {}
            }
            shouldThrow<IllegalArgumentException> {
                emitAnnotation(
                    InternalName("dev/gateguardian/opkode/dsl/test/LowAnno"),
                    version = ClassVersion.ofJava(4),
                ) {}
            }
            shouldThrow<IllegalArgumentException> {
                emitClass(
                    InternalName("dev/gateguardian/opkode/dsl/test/LowSig"),
                    version = ClassVersion.ofJava(4),
                    signature = JvmSignature("<T:Ljava/lang/Object;>Ljava/lang/Object;"),
                ) {}
            }
        }

        test("interface fields are normalized to public static final") {
            val ifaceName = InternalName("dev/gateguardian/opkode/dsl/test/ConstIface")
            val bytes =
                emitInterface(ifaceName) {
                    field("PLAIN", TypeDescriptor.Int, FieldAccess.Private, value = 42)
                    field(
                        "ALREADY",
                        TypeDescriptor.Int,
                        FieldAccess.Public + FieldAccess.Static + FieldAccess.Final,
                        value = 7,
                    )
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)
            clazz.isInterface.shouldBeTrue()

            val plain = clazz.getField("PLAIN")
            java.lang.reflect.Modifier.isPublic(plain.modifiers).shouldBeTrue()
            java.lang.reflect.Modifier.isStatic(plain.modifiers).shouldBeTrue()
            java.lang.reflect.Modifier.isFinal(plain.modifiers).shouldBeTrue()
            plain.get(null) shouldBe 42

            clazz.getField("ALREADY").get(null) shouldBe 7
        }
    })

private fun collectLvt(
    bytecode: ByteArray,
    methodName: String,
): List<Triple<String, String, Int>> {
    val entries = ArrayList<Triple<String, String, Int>>()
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

private inline fun emitWithWrapper(
    mv: MethodVisitor,
    block: CodeEmitter.() -> Unit,
) {
    mv.emit {
        block()
    }
}
