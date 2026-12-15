package dev.gateguardian.opkode

import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.ModuleAccess
import dev.gateguardian.opkode.model.ModulePackageAccess
import dev.gateguardian.opkode.model.ModuleRequireAccess
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.typePath
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import dev.gateguardian.opkode.util.VerificationOptions
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.TypePath
import org.objectweb.asm.TypeReference
import java.lang.annotation.RetentionPolicy
import java.lang.module.ModuleDescriptor
import java.nio.ByteBuffer

class ModernClassFeaturesSpec :
    FunSpec({
        test("emitAnnotation, AnnotationDefaultBuilder defaultValue, outerClass, and typeAnnotation work end-to-end") {
            val annName = InternalName("dev/gateguardian/opkode/dsl/test/Marker")
            val retentionName = InternalName("java/lang/annotation/Retention")
            val typeUseAnn = InternalName("dev/gateguardian/opkode/dsl/test/NonNullType")
            val holderName = InternalName("dev/gateguardian/opkode/dsl/test/AnnotatedHolder")

            val annBytes =
                BytecodeVerifier.verify(
                    emitAnnotation(annName) {
                        annotation(retentionName) {
                            this["value"] = RetentionPolicy.RUNTIME
                        }
                        abstractMethod("tag", MethodDescriptor.of(TypeDescriptor.String)) {
                            defaultValue { value("default-tag") }
                        }
                        abstractMethod("weights", MethodDescriptor.of(TypeDescriptor.Int.arrayOf())) {
                            defaultValue {
                                array {
                                    add(1)
                                    add(2)
                                }
                            }
                        }
                        abstractMethod(
                            "typeDefaults",
                            MethodDescriptor.of(TypeDescriptor.Class.arrayOf()),
                        ) {
                            defaultValue {
                                value(arrayOf(InternalName.String, InternalName("[I")))
                            }
                        }
                    },
                )

            // Empty or duplicate AnnotationDefaultBuilder emissions fail eagerly
            shouldThrow<IllegalStateException> {
                emitAnnotation(InternalName("dev/gateguardian/opkode/dsl/test/EmptyDefault")) {
                    abstractMethod("x", MethodDescriptor.of(TypeDescriptor.Int)) {
                        defaultValue {}
                    }
                }
            }
            shouldThrow<IllegalStateException> {
                emitAnnotation(InternalName("dev/gateguardian/opkode/dsl/test/DoubleDefault")) {
                    abstractMethod("x", MethodDescriptor.of(TypeDescriptor.Int)) {
                        defaultValue {
                            value(1)
                            value(2)
                        }
                    }
                }
            }

            var seenOuterOwner: String? = null
            var seenMethodTypeAnn: String? = null
            val holderBytes =
                BytecodeVerifier.verify(
                    emitClass(holderName) {
                        outerClass(
                            InternalName("dev/gateguardian/opkode/dsl/test/OuterHost"),
                            "make",
                            MethodDescriptor.VoidNoArgs,
                        )
                        annotation(annName) {
                            this["tag"] = "on-class"
                            this["weights"] = intArrayOf(9, 10)
                        }
                        typeAnnotation(AnnotationTarget.superType(), type = typeUseAnn, visible = false)
                        defaultConstructor()
                        field("value", TypeDescriptor.Int, FieldAccess.Public) {
                            annotation(annName) {
                                this["tag"] = "on-field"
                            }
                            typeAnnotation(AnnotationTarget.field(), type = typeUseAnn)
                        }
                        method(
                            name = "echo",
                            descriptor = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.String),
                        ) {
                            annotation(annName) {
                                this["tag"] = "on-method"
                            }
                            typeAnnotation(
                                AnnotationTarget.methodReturn(),
                                type = typeUseAnn,
                                visible = false,
                            )
                            parameterInfo("input")
                            parameterAnnotation(0, annName) {
                                this["tag"] = "on-param"
                            }
                            loadParameter(0)
                            returnValue(TypeDescriptor.String)
                        }
                    },
                )

            ClassReader(holderBytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visitOuterClass(
                        owner: String?,
                        name: String?,
                        descriptor: String?,
                    ) {
                        seenOuterOwner = owner
                    }

                    override fun visitMethod(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        exceptions: Array<out String>?,
                    ): org.objectweb.asm.MethodVisitor? {
                        if (name != "echo") return null
                        return object : org.objectweb.asm.MethodVisitor(Opcodes.ASM9) {
                            override fun visitTypeAnnotation(
                                typeRef: Int,
                                typePath: org.objectweb.asm.TypePath?,
                                desc: String?,
                                visible: Boolean,
                            ): org.objectweb.asm.AnnotationVisitor? {
                                seenMethodTypeAnn = desc
                                return null
                            }
                        }
                    }
                },
                0,
            )
            seenOuterOwner shouldBe "dev/gateguardian/opkode/dsl/test/OuterHost"
            seenMethodTypeAnn shouldBe typeUseAnn.toTypeDescriptor().value

            val loaded = InMemoryClassLoader().loadAll(annBytes, holderBytes)

            @Suppress("UNCHECKED_CAST")
            val annClass = loaded.getValue(annName.binaryName) as Class<out Annotation>
            val holderClass = loaded.getValue(holderName.binaryName)
            val tagMethod = annClass.getMethod("tag")
            val weightsMethod = annClass.getMethod("weights")
            val typeDefaultsMethod = annClass.getMethod("typeDefaults")

            val classAnn = holderClass.getAnnotation(annClass).shouldNotBeNull()
            tagMethod.invoke(classAnn) shouldBe "on-class"
            (weightsMethod.invoke(classAnn) as IntArray).toList().shouldContainExactly(9, 10)
            (typeDefaultsMethod.invoke(classAnn) as Array<*>).toList().shouldContainExactly(
                String::class.java,
                IntArray::class.java,
            )

            val fieldAnn = holderClass.getDeclaredField("value").getAnnotation(annClass).shouldNotBeNull()
            tagMethod.invoke(fieldAnn) shouldBe "on-field"
            (weightsMethod.invoke(fieldAnn) as IntArray).toList().shouldContainExactly(1, 2)

            val echoMethod = holderClass.getMethod("echo", String::class.java)
            val methodAnn = echoMethod.getAnnotation(annClass).shouldNotBeNull()
            tagMethod.invoke(methodAnn) shouldBe "on-method"

            val paramAnn = echoMethod.parameterAnnotations[0].single { annClass.isInstance(it) }
            tagMethod.invoke(paramAnn) shouldBe "on-param"

            shouldThrow<IllegalStateException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/InvalidAnnOrder")) {
                    method("bad", MethodDescriptor.VoidNoArgs, MethodAccess.Public + MethodAccess.Static) {
                        returnVoid()
                        annotation(annName)
                    }
                }
            }
        }

        test("emitEnum synthesizes simple and parameterized enums with values(), valueOf(), and user clinit") {
            val simpleEnumName = InternalName("dev/gateguardian/opkode/dsl/test/Color")
            val simpleBytes =
                BytecodeVerifier.verify(
                    emitEnum(simpleEnumName) {
                        constant("RED")
                        constant("GREEN")
                        constant("BLUE")
                    },
                )

            val paramEnumName = InternalName("dev/gateguardian/opkode/dsl/test/HttpStatus")
            val ctorDesc =
                MethodDescriptor.void(listOf(TypeDescriptor.String, TypeDescriptor.Int, TypeDescriptor.Int))
            val paramBytes =
                BytecodeVerifier.verify(
                    emitEnum(paramEnumName) {
                        field("code", TypeDescriptor.Int, FieldAccess.Private + FieldAccess.Final)
                        field("EXTRA", TypeDescriptor.Int, FieldAccess.Public + FieldAccess.Static + FieldAccess.Final)

                        constant("OK", ctorDesc) { push(200) }
                        constant("NOT_FOUND", ctorDesc) { push(404) }

                        constructor(ctorDesc) {
                            loadThis()
                            loadParameter(0)
                            loadParameter(1)
                            invokeSpecial(InternalName.Enum, "<init>", DefaultEnumCtorDescriptor)
                            loadThis()
                            loadParameter(2)
                            putField(paramEnumName, "code", TypeDescriptor.Int)
                            returnVoid()
                        }

                        method("code", MethodDescriptor.of(TypeDescriptor.Int)) {
                            loadThis()
                            getField(paramEnumName, "code", TypeDescriptor.Int)
                            returnValue(TypeDescriptor.Int)
                        }

                        clinit {
                            push(999)
                            putStatic(paramEnumName, "EXTRA", TypeDescriptor.Int)
                        }
                    },
                )

            val loader = InMemoryClassLoader()
            val classes = loader.loadAll(simpleBytes, paramBytes)

            val colorClass = classes.getValue(simpleEnumName.binaryName)
            colorClass.isEnum.shouldBeTrue()
            val colors = colorClass.enumConstants.map { (it as Enum<*>).name }
            colors.shouldContainExactly("RED", "GREEN", "BLUE")
            (colorClass.getMethod("valueOf", String::class.java).invoke(null, "GREEN") as Enum<*>).ordinal shouldBe 1

            val statusClass = classes.getValue(paramEnumName.binaryName)
            statusClass.isEnum.shouldBeTrue()
            statusClass.getField("EXTRA").getInt(null) shouldBe 999
            val ok = statusClass.getMethod("valueOf", String::class.java).invoke(null, "OK")
            val notFound = statusClass.getMethod("valueOf", String::class.java).invoke(null, "NOT_FOUND")
            statusClass.getMethod("code").invoke(ok) shouldBe 200
            statusClass.getMethod("code").invoke(notFound) shouldBe 404
        }

        test("emitModule produces valid JPMS module-info.class readable by JDK ModuleDescriptor") {
            val mainCls = InternalName("com/example/app/Main")
            val serviceCls = InternalName("com/example/spi/Plugin")
            val implCls = InternalName("com/example/impl/DefaultPlugin")

            val moduleBytes =
                BytecodeVerifier.verify(
                    emitModule(
                        name = "com.example.app",
                        version = "1.0.0",
                    ) {
                        mainClass(mainCls)
                        packageName("com.example.app")
                        packageName("com/example/internal")
                        packageName("com.example.impl")
                        requires("java.base", ModuleRequireAccess.Mandated)
                        requires("java.logging", ModuleRequireAccess.Transitive)
                        exports("com.example.app", ModulePackageAccess.None, "com.example.consumer")
                        opens("com.example.internal", ModulePackageAccess.None)
                        uses(serviceCls)
                        provides(serviceCls, implCls)
                    },
                )

            val parsed = ModuleDescriptor.read(ByteBuffer.wrap(moduleBytes))
            parsed.name() shouldBe "com.example.app"
            parsed.isOpen.shouldBeFalse()
            parsed.rawVersion().orElse(null) shouldBe "1.0.0"
            parsed.mainClass().orElse(null) shouldBe "com.example.app.Main"
            parsed.packages().shouldContainExactlyInAnyOrder(
                "com.example.app",
                "com.example.internal",
                "com.example.impl",
            )
            parsed.requires().map { it.name() }.shouldContainExactlyInAnyOrder("java.base", "java.logging")
            parsed
                .exports()
                .single()
                .targets()
                .shouldContainExactly("com.example.consumer")
            parsed
                .opens()
                .single()
                .source() shouldBe "com.example.internal"
            parsed.uses().shouldContainExactly("com.example.spi.Plugin")
            parsed
                .provides()
                .single()
                .providers()
                .shouldContainExactly("com.example.impl.DefaultPlugin")

            val openModule =
                ModuleDescriptor.read(
                    ByteBuffer.wrap(
                        BytecodeVerifier.verify(
                            emitModule(name = "com.example.open", access = ModuleAccess.Open) {
                                requires("java.base", ModuleRequireAccess.Mandated)
                            },
                        ),
                    ),
                )
            openModule.isOpen.shouldBeTrue()

            shouldThrow<IllegalArgumentException> {
                emitModule("bad.version", classVersion = ClassVersion.Java8) {}
            }
        }

        test("Java 11 NestHost and NestMembers permit private cross-class invocation at runtime") {
            val hostName = InternalName("dev/gateguardian/opkode/dsl/test/NestHost")
            val memberName = InternalName("dev/gateguardian/opkode/dsl/test/NestHost\$Member")
            val stringDesc = MethodDescriptor.of(TypeDescriptor.String)

            val hostBytes =
                emitClass(hostName, version = ClassVersion.Java11) {
                    nestMember(memberName)
                    defaultConstructor()
                    method("secret", stringDesc, MethodAccess.Private) {
                        push("nest-secret")
                        returnValue(TypeDescriptor.String)
                    }
                }
            val memberBytes =
                emitClass(memberName, version = ClassVersion.Java11) {
                    nestHost(hostName)
                    defaultConstructor()
                    method(
                        name = "readSecret",
                        descriptor = MethodDescriptor.of(TypeDescriptor.String, hostName.toTypeDescriptor()),
                    ) {
                        loadParameter(0)
                        invokeVirtual(hostName, "secret", stringDesc)
                        returnValue(TypeDescriptor.String)
                    }
                }

            val loader = InMemoryClassLoader()
            val classes = loader.loadAll(hostBytes, memberBytes)
            val loaderOptions =
                VerificationOptions(hierarchy = ClassHierarchyResolver.ofClassLoader(loader).cached().toHierarchy())
            BytecodeVerifier.verify(hostBytes, loaderOptions)
            BytecodeVerifier.verify(memberBytes, loaderOptions)

            val hostInstance = classes.getValue(hostName.binaryName).getDeclaredConstructor().newInstance()
            val memberClass = classes.getValue(memberName.binaryName)
            val memberInstance = memberClass.getDeclaredConstructor().newInstance()
            val secret =
                memberClass
                    .getMethod("readSecret", classes.getValue(hostName.binaryName))
                    .invoke(memberInstance, hostInstance)
            secret shouldBe "nest-secret"
        }

        test("Java 17 sealed interface with permittedSubclass loads as sealed with permitted subclasses") {
            val shapeName = InternalName("dev/gateguardian/opkode/dsl/test/Shape")
            val circleName = InternalName("dev/gateguardian/opkode/dsl/test/Circle")
            val rectName = InternalName("dev/gateguardian/opkode/dsl/test/Rect")

            val shapeBytes =
                emitInterface(shapeName, version = ClassVersion.Java17) {
                    permittedSubclass(circleName)
                    permittedSubclass(rectName)
                    abstractMethod("area", MethodDescriptor.of(TypeDescriptor.Int))
                }
            val implAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super
            val circleBytes =
                emitClass(
                    circleName,
                    access = implAccess,
                    version = ClassVersion.Java17,
                    interfaces = listOf(shapeName),
                ) {
                    defaultConstructor()
                    method("area", MethodDescriptor.of(TypeDescriptor.Int)) {
                        push(10)
                        returnValue(TypeDescriptor.Int)
                    }
                }
            val rectBytes =
                emitClass(
                    rectName,
                    access = implAccess,
                    version = ClassVersion.Java17,
                    interfaces = listOf(shapeName),
                ) {
                    defaultConstructor()
                    method("area", MethodDescriptor.of(TypeDescriptor.Int)) {
                        push(20)
                        returnValue(TypeDescriptor.Int)
                    }
                }

            val loader = InMemoryClassLoader()
            val classes = loader.loadAll(shapeBytes, circleBytes, rectBytes)
            val loaderOptions =
                VerificationOptions(hierarchy = ClassHierarchyResolver.ofClassLoader(loader).cached().toHierarchy())
            BytecodeVerifier.verify(shapeBytes, loaderOptions)
            BytecodeVerifier.verify(circleBytes, loaderOptions)
            BytecodeVerifier.verify(rectBytes, loaderOptions)

            val shapeClass = classes.getValue(shapeName.binaryName)
            shapeClass.isSealed.shouldBeTrue()
            shapeClass.permittedSubclasses.map { it.name }.shouldContainExactly(
                circleName.binaryName,
                rectName.binaryName,
            )
            classes.getValue(circleName.binaryName).isSealed.shouldBeFalse()
        }

        test("Java 17 emitRecord generates real JVM record with components, annotations, and ObjectMethods") {
            val annName = InternalName("dev/gateguardian/opkode/dsl/test/Tag")
            val retentionName = InternalName("java/lang/annotation/Retention")
            val pointName = InternalName("dev/gateguardian/opkode/dsl/test/Point")

            val annBytes =
                BytecodeVerifier.verify(
                    emitAnnotation(annName) {
                        annotation(retentionName) {
                            this["value"] = RetentionPolicy.RUNTIME
                        }
                        abstractMethod("value", MethodDescriptor.of(TypeDescriptor.String))
                    },
                )
            val pointBytes =
                BytecodeVerifier.verify(
                    emitRecord(pointName) {
                        annotation(annName) {
                            this["value"] = "point-record"
                        }
                        component("x", TypeDescriptor.Int) {
                            annotation(annName) {
                                this["value"] = "coord-x"
                            }
                        }
                        component("y", TypeDescriptor.Int)
                        method("sumSq", MethodDescriptor.of(TypeDescriptor.Int)) {
                            loadThis()
                            getField(pointName, "x", TypeDescriptor.Int)
                            dup()
                            mul(TypeDescriptor.Int)
                            loadThis()
                            getField(pointName, "y", TypeDescriptor.Int)
                            dup()
                            mul(TypeDescriptor.Int)
                            add(TypeDescriptor.Int)
                            returnValue(TypeDescriptor.Int)
                        }
                    },
                )

            val classes = InMemoryClassLoader().loadAll(annBytes, pointBytes)

            @Suppress("UNCHECKED_CAST")
            val tagClass = classes.getValue(annName.binaryName) as Class<out Annotation>
            val pointClass = classes.getValue(pointName.binaryName)

            pointClass.isRecord.shouldBeTrue()
            val components = pointClass.recordComponents
            components.map { it.name }.shouldContainExactly("x", "y")
            val compAnn = components[0].getAnnotation(tagClass).shouldNotBeNull()
            tagClass.getMethod("value").invoke(compAnn) shouldBe "coord-x"

            val ctor = pointClass.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            val p1 = ctor.newInstance(3, 4)
            val p2 = ctor.newInstance(3, 4)
            val p3 = ctor.newInstance(5, 6)

            (p1 == p2).shouldBeTrue()
            (p1 == p3).shouldBeFalse()
            p1.hashCode() shouldBe p2.hashCode()
            p1.toString() shouldBe "Point[x=3, y=4]"
            pointClass.getMethod("x").invoke(p1) shouldBe 3
            pointClass.getMethod("y").invoke(p1) shouldBe 4
            pointClass.getMethod("sumSq").invoke(p1) shouldBe 25
        }

        test("emitRecord handles V_PREVIEW ClassVersion, rejects Java 8, and validates component names") {
            val previewVersion = ClassVersion.Java21.withPreview()
            val previewBytes =
                BytecodeVerifier.verify(
                    emitRecord(
                        InternalName("dev/gateguardian/opkode/dsl/test/PreviewPoint"),
                        version = previewVersion,
                    ) {
                        component("x", TypeDescriptor.Int)
                    },
                )
            var seenVersion = 0
            ClassReader(previewBytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visit(
                        version: Int,
                        access: Int,
                        name: String?,
                        signature: String?,
                        superName: String?,
                        interfaces: Array<out String>?,
                    ) {
                        seenVersion = version
                    }
                },
                0,
            )
            seenVersion shouldBe previewVersion.raw

            shouldThrow<IllegalArgumentException> {
                emitRecord(
                    InternalName("dev/gateguardian/opkode/dsl/test/OldRecord"),
                    version = ClassVersion.Java8,
                ) {}
            }
            shouldThrow<IllegalArgumentException> { RecordComponent("bad;name", TypeDescriptor.Int) }
            shouldThrow<IllegalArgumentException> { RecordComponent("bad/name", TypeDescriptor.Int) }
            shouldThrow<IllegalArgumentException> {
                emitClass(InternalName("dev/gateguardian/opkode/dsl/test/InvalidRcClass")) {
                    recordComponent("a;b", TypeDescriptor.Int)
                }
            }
        }

        test("AnnotationTarget factories and typePath builder encode the expected JVMS values") {
            AnnotationTarget.superType().typeReference.value shouldBe
                TypeReference.newSuperTypeReference(-1).value
            AnnotationTarget.superType(2).typeReference.value shouldBe
                TypeReference.newSuperTypeReference(2).value
            AnnotationTarget.field().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.FIELD).value
            AnnotationTarget.methodReturn().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.METHOD_RETURN).value
            AnnotationTarget.methodReceiver().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.METHOD_RECEIVER).value
            AnnotationTarget.classTypeParameter(0).typeReference.value shouldBe
                TypeReference.newTypeParameterReference(TypeReference.CLASS_TYPE_PARAMETER, 0).value
            AnnotationTarget.classTypeParameterBound(1, 2).typeReference.value shouldBe
                TypeReference.newTypeParameterBoundReference(TypeReference.CLASS_TYPE_PARAMETER_BOUND, 1, 2).value
            AnnotationTarget.methodTypeParameter(0).typeReference.value shouldBe
                TypeReference.newTypeParameterReference(TypeReference.METHOD_TYPE_PARAMETER, 0).value
            AnnotationTarget.methodTypeParameterBound(0, 1).typeReference.value shouldBe
                TypeReference.newTypeParameterBoundReference(TypeReference.METHOD_TYPE_PARAMETER_BOUND, 0, 1).value
            AnnotationTarget.formalParameter(1).typeReference.value shouldBe
                TypeReference.newFormalParameterReference(1).value
            AnnotationTarget.throws(1).typeReference.value shouldBe
                TypeReference.newExceptionReference(1).value
            AnnotationTarget.exceptionParameter(2).typeReference.value shouldBe
                TypeReference.newTryCatchReference(2).value
            AnnotationTarget.localVariable().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.LOCAL_VARIABLE).value
            AnnotationTarget.resourceVariable().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.RESOURCE_VARIABLE).value
            AnnotationTarget.instanceof().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.INSTANCEOF).value
            AnnotationTarget.newInstance().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.NEW).value
            AnnotationTarget.constructorReference().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.CONSTRUCTOR_REFERENCE).value
            AnnotationTarget.methodReference().typeReference.value shouldBe
                TypeReference.newTypeReference(TypeReference.METHOD_REFERENCE).value
            AnnotationTarget.cast(1).typeReference.value shouldBe
                TypeReference.newTypeArgumentReference(TypeReference.CAST, 1).value
            AnnotationTarget.constructorInvocationArgument(2).typeReference.value shouldBe
                TypeReference.newTypeArgumentReference(TypeReference.CONSTRUCTOR_INVOCATION_TYPE_ARGUMENT, 2).value
            AnnotationTarget.methodInvocationArgument(2).typeReference.value shouldBe
                TypeReference.newTypeArgumentReference(TypeReference.METHOD_INVOCATION_TYPE_ARGUMENT, 2).value
            AnnotationTarget.constructorReferenceArgument(1).typeReference.value shouldBe
                TypeReference.newTypeArgumentReference(TypeReference.CONSTRUCTOR_REFERENCE_TYPE_ARGUMENT, 1).value
            AnnotationTarget.methodReferenceArgument(0).typeReference.value shouldBe
                TypeReference.newTypeArgumentReference(TypeReference.METHOD_REFERENCE_TYPE_ARGUMENT, 0).value

            typePath { argument(1) }!!.toString() shouldBe "1;"
            typePath {
                argument(0)
                innerType()
                arrayElement()
            }!!.toString() shouldBe "0;.["
            typePath { wildcardBound() }!!.toString() shouldBe "*"
            typePath {} shouldBe null
            shouldThrow<IllegalArgumentException> { typePath { argument(-1) } }
            shouldThrow<IllegalArgumentException> { typePath { argument(256) } }
        }

        test("value array overloads and insnAnnotation emit end-to-end") {
            val arrAnn = InternalName("dev/gateguardian/opkode/dsl/test/ArrAnn")
            val holder = InternalName("dev/gateguardian/opkode/dsl/test/ArrHolder")
            val typeUseAnn = InternalName("dev/gateguardian/opkode/dsl/test/InsnMarked")

            val annBytes =
                BytecodeVerifier.verify(
                    emitAnnotation(arrAnn) {
                        annotation(InternalName("java/lang/annotation/Retention")) {
                            this["value"] = RetentionPolicy.RUNTIME
                        }
                        abstractMethod(
                            "classes",
                            MethodDescriptor.of(TypeDescriptor.of(Class::class.java).arrayOf()),
                        ) {}
                        abstractMethod(
                            "policies",
                            MethodDescriptor.of(TypeDescriptor.of(RetentionPolicy::class.java).arrayOf()),
                        ) {}
                        abstractMethod(
                            "tags",
                            MethodDescriptor.of(TypeDescriptor.of(String::class.java).arrayOf()),
                        ) {}
                        abstractMethod(
                            "weights",
                            MethodDescriptor.of(TypeDescriptor.Int.arrayOf()),
                        ) {}
                        abstractMethod(
                            "moreTypes",
                            MethodDescriptor.of(TypeDescriptor.of(Class::class.java).arrayOf()),
                        ) {}
                    },
                )

            val holderBytes =
                BytecodeVerifier.verify(
                    emitClass(holder) {
                        annotation(arrAnn) {
                            this["classes"] = arrayOf(TypeDescriptor.of(String::class.java))
                            this["policies"] = arrayOf(RetentionPolicy.RUNTIME, RetentionPolicy.CLASS)
                            this["tags"] = arrayOf("x", "y")
                            this["weights"] = intArrayOf(7, 8)
                            array("moreTypes") {
                                add(TypeDescriptor.of(String::class.java))
                                add(TypeDescriptor.Int)
                            }
                        }
                        defaultConstructor()
                        method(
                            name = "isStr",
                            descriptor =
                                MethodDescriptor.of(
                                    TypeDescriptor.Boolean,
                                    TypeDescriptor.of(Object::class.java),
                                ),
                        ) {
                            loadParameter(0)
                            instanceOf(InternalName("java/lang/String"))
                            insnAnnotation(AnnotationTarget.instanceof(), type = typeUseAnn)
                            returnValue(TypeDescriptor.Boolean)
                        }
                    },
                )

            var seenInsnDesc: String? = null
            var seenInsnSort = -1
            ClassReader(holderBytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visitMethod(
                        access: Int,
                        name: String?,
                        descriptor: String?,
                        signature: String?,
                        exceptions: Array<out String>?,
                    ): org.objectweb.asm.MethodVisitor? {
                        if (name != "isStr") return null
                        return object : org.objectweb.asm.MethodVisitor(Opcodes.ASM9) {
                            override fun visitInsnAnnotation(
                                typeRef: Int,
                                typePath: org.objectweb.asm.TypePath?,
                                descriptor: String?,
                                visible: Boolean,
                            ): org.objectweb.asm.AnnotationVisitor? {
                                seenInsnSort = typeRef
                                seenInsnDesc = descriptor
                                return null
                            }
                        }
                    }
                },
                0,
            )
            seenInsnSort shouldBe TypeReference.newTypeReference(TypeReference.INSTANCEOF).value
            seenInsnDesc shouldBe typeUseAnn.toTypeDescriptor().value

            val loaded = InMemoryClassLoader().loadAll(annBytes, holderBytes)

            @Suppress("UNCHECKED_CAST")
            val annClass = loaded.getValue(arrAnn.binaryName) as Class<out Annotation>
            val ann = loaded.getValue(holder.binaryName).getAnnotation(annClass).shouldNotBeNull()
            ann.javaClass
                .getMethod("classes")
                .invoke(ann)
                .let { (it as Array<*>).toList() } shouldContainExactly listOf(String::class.java)
            ann.javaClass
                .getMethod("policies")
                .invoke(ann)
                .let { (it as Array<*>).toList() } shouldContainExactly
                listOf(RetentionPolicy.RUNTIME, RetentionPolicy.CLASS)
            ann.javaClass
                .getMethod("tags")
                .invoke(ann)
                .let { (it as Array<*>).toList() } shouldContainExactly listOf("x", "y")
            (ann.javaClass.getMethod("weights").invoke(ann) as IntArray).toList() shouldContainExactly
                listOf(7, 8)
            (ann.javaClass.getMethod("moreTypes").invoke(ann) as Array<*>).toList() shouldContainExactly
                listOf(String::class.java, Int::class.javaPrimitiveType)
        }

        test("buildModule emits valid JPMS module-info directly on ClassWriter") {
            val bytes =
                emitModule("dev.gateguardian.commons.mod", version = "2.0.0") {
                    requires("java.base", ModuleRequireAccess.Mandated)
                }
            val verified = BytecodeVerifier.verify(bytes)
            val desc = ModuleDescriptor.read(ByteBuffer.wrap(verified))
            desc.name() shouldBe "dev.gateguardian.commons.mod"
            desc.rawVersion().orElse(null) shouldBe "2.0.0"
        }
    })
