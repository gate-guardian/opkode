package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.hierarchy.ClassInfo
import dev.gateguardian.opkode.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.model.BootstrapMethods
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.Handles
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.SamMethod
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.constantDynamic
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.tree.ClassNode
import java.io.Serializable
import java.lang.annotation.RetentionPolicy
import java.lang.invoke.LambdaMetafactory
import java.util.function.Function

class DynamicAndAnnotationsSpec :
    FunSpec({
        test("Handles builds handles and BootstrapMethods exposes JDK bootstrap handles") {
            val owner = InternalName("dev/gateguardian/Sample")
            val getter = Handles.getField(owner, "count", TypeDescriptor.Int)
            getter.tag shouldBe Opcodes.H_GETFIELD
            getter.desc shouldBe "I"
            getter.isInterface shouldBe false

            val iface = Handles.invokeInterface(owner, "run", MethodDescriptor.VoidNoArgs)
            iface.tag shouldBe Opcodes.H_INVOKEINTERFACE
            iface.isInterface shouldBe true

            val ctor = Handles.newInvokeSpecial(owner, MethodDescriptor.VoidNoArgs)
            ctor.tag shouldBe Opcodes.H_NEWINVOKESPECIAL
            ctor.name shouldBe "<init>"

            BootstrapMethods.StringConcat.name shouldBe "makeConcat"
            BootstrapMethods.StringConcatWithConstants.name shouldBe "makeConcatWithConstants"
            BootstrapMethods.ConstantBootstraps.NullConstant.name shouldBe "nullConstant"

            shouldThrow<IllegalArgumentException> {
                Handles.newInvokeSpecial(owner, MethodDescriptor.of(TypeDescriptor.String))
            }
            shouldThrow<IllegalArgumentException> {
                Handles.getStatic(owner, "bad", TypeDescriptor.Void)
            }
        }

        test("constantDynamic, invokeDynamic varargs, and stringConcat execute cleanly on JVM 11+") {
            val className = InternalName("dev/gateguardian/opkode/test/DynamicHost")
            val lookupName = InternalName("java/lang/invoke/MethodHandles\$Lookup")
            val methodTypeName = InternalName("java/lang/invoke/MethodType")
            val methodHandleName = InternalName("java/lang/invoke/MethodHandle")
            val callSiteName = InternalName("java/lang/invoke/CallSite")
            val constantCallSiteName = InternalName("java/lang/invoke/ConstantCallSite")

            val condyBsmDesc =
                MethodDescriptor.of(
                    TypeDescriptor.String,
                    lookupName.toTypeDescriptor(),
                    TypeDescriptor.String,
                    TypeDescriptor.Class,
                )
            val indyBsmDesc =
                MethodDescriptor(
                    "(${lookupName.toTypeDescriptor().value}" +
                        "${TypeDescriptor.String.value}" +
                        "${methodTypeName.toTypeDescriptor().value}" +
                        "${TypeDescriptor.String.value}" +
                        "${TypeDescriptor.Class.value}" +
                        "${methodTypeName.toTypeDescriptor().value})" +
                        callSiteName.toTypeDescriptor().value,
                )

            val selfInfo =
                ClassInfo(
                    name = className,
                    access = ClassAccess.Public + ClassAccess.Super,
                    superName = InternalName.Object,
                    interfaces = emptyList(),
                )
            val hierarchy = (ClassHierarchyResolver.of(selfInfo) + ClassHierarchyResolver.Default).toHierarchy()
            val cw = HierarchyClassWriter(hierarchy)
            cw.visit(
                Opcodes.V11,
                selfInfo.access.raw,
                className.value,
                null,
                InternalName.Object.value,
                null,
            )

            val staticPublic = (MethodAccess.Public + MethodAccess.Static).raw
            cw
                .visitMethod(staticPublic, "condyBsm", condyBsmDesc.value, null, null)
                .apply {
                    visitCode()
                    emit {
                        load(1, TypeDescriptor.String)
                        push(":condy")
                        invokeVirtual(
                            InternalName.String,
                            "concat",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )
                        returnValue(TypeDescriptor.String)
                    }
                    visitMaxs(0, 0)
                    visitEnd()
                }

            cw
                .visitMethod(
                    staticPublic,
                    "readCondy",
                    MethodDescriptor.of(TypeDescriptor.String).value,
                    null,
                    null,
                ).apply {
                    visitCode()
                    emit {
                        val cd =
                            constantDynamic(
                                name = "answer",
                                type = TypeDescriptor.String,
                                bootstrapMethod = Handles.invokeStatic(className, "condyBsm", condyBsmDesc),
                            )
                        push(cd)
                        returnValue(TypeDescriptor.String)
                    }
                    visitMaxs(0, 0)
                    visitEnd()
                }

            cw
                .visitMethod(
                    staticPublic,
                    "formatTarget",
                    MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String).value,
                    null,
                    null,
                ).apply {
                    visitCode()
                    emit {
                        push("dyn:")
                        load(0, TypeDescriptor.String)
                        invokeVirtual(
                            InternalName.String,
                            "concat",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )
                        returnValue(TypeDescriptor.String)
                    }
                    visitMaxs(0, 0)
                    visitEnd()
                }

            val findStaticDesc =
                MethodDescriptor.of(
                    methodHandleName.toTypeDescriptor(),
                    TypeDescriptor.Class,
                    TypeDescriptor.String,
                    methodTypeName.toTypeDescriptor(),
                )
            cw
                .visitMethod(staticPublic, "indyBsm", indyBsmDesc.value, null, null)
                .apply {
                    visitCode()
                    emit {
                        load(0, lookupName.toTypeDescriptor())
                        dup()
                        invokeVirtual(lookupName, "lookupClass", MethodDescriptor.of(TypeDescriptor.Class))
                        push("formatTarget")
                        load(5, methodTypeName.toTypeDescriptor())
                        invokeVirtual(lookupName, "findStatic", findStaticDesc)
                        val handleVar = 6
                        store(handleVar, methodHandleName.toTypeDescriptor())
                        construct(
                            constantCallSiteName,
                            MethodDescriptor.of(TypeDescriptor.Void, methodHandleName.toTypeDescriptor()),
                        ) {
                            load(handleVar, methodHandleName.toTypeDescriptor())
                        }
                        returnValue(callSiteName.toTypeDescriptor())
                    }
                    visitMaxs(0, 0)
                    visitEnd()
                }

            cw
                .visitMethod(
                    staticPublic,
                    "callDynamic",
                    MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String).value,
                    null,
                    null,
                ).apply {
                    visitCode()
                    emit {
                        load(0, TypeDescriptor.String)
                        invokeDynamic(
                            "greet",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                            Handles.invokeStatic(className, "indyBsm", indyBsmDesc),
                            "tag",
                            TypeDescriptor.String,
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )
                        returnValue(TypeDescriptor.String)
                    }
                    visitMaxs(0, 0)
                    visitEnd()
                }

            cw
                .visitMethod(
                    staticPublic,
                    "formatPair",
                    MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String, TypeDescriptor.Int).value,
                    null,
                    null,
                ).apply {
                    visitCode()
                    emit {
                        load(0, TypeDescriptor.String)
                        load(1, TypeDescriptor.Int)
                        stringConcat(
                            "[\u0001#\u0001]",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String, TypeDescriptor.Int),
                        )
                        returnValue(TypeDescriptor.String)
                    }
                    visitMaxs(0, 0)
                    visitEnd()
                }

            cw.visitEnd()

            val bytes = BytecodeVerifier.verify(cw.toByteArray())
            val clazz = InMemoryClassLoader().defineAndVerify(bytes)
            clazz.getMethod("readCondy").invoke(null) shouldBe "answer:condy"
            clazz.getMethod("callDynamic", String::class.java).invoke(null, "opkode") shouldBe "dyn:opkode"
            clazz
                .getMethod("formatPair", String::class.java, Int::class.javaPrimitiveType)
                .invoke(null, "ver", 10) shouldBe "[ver#10]"
        }

        test("lambda synthesizes metafactory and Serializable altMetafactory lambdas") {
            val className = InternalName("dev/gateguardian/opkode/test/LambdaHost")
            val implDesc = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String, TypeDescriptor.String)
            val fnType = TypeDescriptor.of(Function::class.java)

            val bytes =
                emitClass(className, version = ClassVersion.Java8) {
                    method("join", implDesc, MethodAccess.Private + MethodAccess.Static) {
                        loadParam(0)
                        push(":")
                        invokeVirtual(
                            InternalName.String,
                            "concat",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )
                        loadParam(1)
                        invokeVirtual(
                            InternalName.String,
                            "concat",
                            MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )
                        returnValue(TypeDescriptor.String)
                    }

                    val sam =
                        SamMethod(
                            name = "apply",
                            erasedDescriptor = MethodDescriptor.of(TypeDescriptor.Object, TypeDescriptor.Object),
                            instantiatedDescriptor = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        )

                    method(
                        "makeFormatter",
                        MethodDescriptor.of(fnType, TypeDescriptor.String),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParam(0)
                        lambda(
                            sam = sam,
                            factoryDescriptor = MethodDescriptor.of(fnType, TypeDescriptor.String),
                            implementation = Handles.invokeStatic(className, "join", implDesc),
                        )
                        returnValue(fnType)
                    }

                    method(
                        "makeSerializableFormatter",
                        MethodDescriptor.of(fnType, TypeDescriptor.String),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        loadParam(0)
                        lambda(
                            sam = sam,
                            factoryDescriptor = MethodDescriptor.of(fnType, TypeDescriptor.String),
                            implementation = Handles.invokeStatic(className, "join", implDesc),
                            flags = LambdaMetafactory.FLAG_SERIALIZABLE,
                            markerInterfaces = listOf(InternalName.of<Serializable>()),
                        )
                        returnValue(fnType)
                    }
                }

            val verified = BytecodeVerifier.verify(bytes)
            val clazz = InMemoryClassLoader().defineAndVerify(verified)

            @Suppress("UNCHECKED_CAST")
            val fn =
                clazz
                    .getMethod("makeFormatter", String::class.java)
                    .invoke(null, "opkode") as Function<String, String>
            fn.apply("lambdas") shouldBe "opkode:lambdas"

            @Suppress("UNCHECKED_CAST")
            val serFn =
                clazz
                    .getMethod("makeSerializableFormatter", String::class.java)
                    .invoke(null, "ser") as Function<String, String>
            (serFn is Serializable).shouldBeTrue()
            serFn.apply("ok") shouldBe "ser:ok"

            shouldThrow<IllegalArgumentException> {
                val badSam =
                    SamMethod(
                        name = "apply",
                        erasedDescriptor = MethodDescriptor.of(TypeDescriptor.Object, TypeDescriptor.Object),
                        instantiatedDescriptor = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                    )
                emitClass(InternalName("dev/gateguardian/opkode/test/BadLambdaMarker")) {
                    method("bad", MethodDescriptor.VoidNoArgs, MethodAccess.Public + MethodAccess.Static) {
                        lambda(
                            sam = badSam,
                            factoryDescriptor = MethodDescriptor.of(fnType),
                            implementation = Handles.invokeStatic(className, "join", implDesc),
                            markerInterfaces = listOf(InternalName("[I")),
                        )
                        returnVoid()
                    }
                }
            }
        }

        test("AnnotationBuilder emits visible/invisible scalars, enums, types, nested annotations, and arrays") {
            val cw = ClassWriter(0)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC,
                "dev/gateguardian/opkode/test/AnnotatedCore",
                null,
                "java/lang/Object",
                null,
            )
            cw.annotate(InternalName("example/CoreMeta")) {
                this["enabled"] = true
                this["count"] = 7
                this["ints"] = intArrayOf(4, 5)
                this["target"] = TypeDescriptor.of<String>()
                this["retention"] = RetentionPolicy.CLASS
                this["retention2"] = EnumConstant.of(RetentionPolicy.RUNTIME)
                annotation("nested", InternalName("example/Nested")) {
                    this["value"] = "inner"
                }
                array("tags") {
                    add("alpha")
                    add("beta")
                }
                array("classes") {
                    add(TypeDescriptor.of<Int>())
                    add(InternalName.String)
                }
                this["internalClasses"] = arrayOf(InternalName.String, InternalName("[I"))
            }
            val mv = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC, "id", "(Ljava/lang/String;)V", null, null)
            mv.emitParameterAnnotation(0, InternalName("example/ParamTag"), visible = false) {
                this["value"] = "param0"
            }
            mv.visitCode()
            mv.visitInsn(Opcodes.RETURN)
            mv.visitMaxs(0, 0)
            mv.visitEnd()
            cw.visitEnd()

            val cn = ClassNode().also { ClassReader(cw.toByteArray()).accept(it, 0) }
            val ann = cn.visibleAnnotations.single()
            ann.desc shouldBe "Lexample/CoreMeta;"
            val map = ann.values.chunked(2).associate { it[0] as String to it[1] }
            map["enabled"] shouldBe true
            map["count"] shouldBe 7
            map["ints"] shouldBe listOf(4, 5)
            map["target"] shouldBe Type.getType(String::class.java)
            (map["retention"] as Array<*>).toList() shouldBe listOf("Ljava/lang/annotation/RetentionPolicy;", "CLASS")
            (map["retention2"] as Array<*>).toList() shouldBe
                listOf("Ljava/lang/annotation/RetentionPolicy;", "RUNTIME")
            map["tags"] shouldBe listOf("alpha", "beta")
            map["classes"] shouldBe listOf(Type.INT_TYPE, Type.getObjectType("java/lang/String"))
            map["internalClasses"] shouldBe
                listOf(
                    Type.getObjectType("java/lang/String"),
                    Type.getObjectType("[I"),
                )

            val paramAnn =
                cn.methods
                    .single()
                    .invisibleParameterAnnotations[0]
                    .single()
            paramAnn.desc shouldBe "Lexample/ParamTag;"
            paramAnn.values.shouldContainExactly("value", "param0")
        }

        test("element values outside the closed universe, nested arrays, and null elements are rejected") {
            val cw = ClassWriter(0)

            cw.annotate(InternalName("example/Meta")) {
                this["ok"] = 1
            }

            shouldThrow<IllegalArgumentException> {
                cw.annotate(InternalName("example/Meta")) {
                    this["bad"] = Any()
                }
            }.message shouldBe
                "Annotation element value must be a primitive, String, TypeDescriptor, InternalName, " +
                "EnumConstant, Enum, or a one-dimensional array thereof, got java.lang.Object"

            shouldThrow<IllegalArgumentException> {
                cw.annotate(InternalName("example/Meta")) {
                    this["nested"] = arrayOf(intArrayOf(1))
                }
            }.message shouldBe "Annotation element arrays must be one-dimensional"

            shouldThrow<IllegalArgumentException> {
                cw.annotate(InternalName("example/Meta")) {
                    this["withNull"] = arrayOf("a", null)
                }
            }.message shouldBe "Annotation array elements cannot be null"
        }
    })
