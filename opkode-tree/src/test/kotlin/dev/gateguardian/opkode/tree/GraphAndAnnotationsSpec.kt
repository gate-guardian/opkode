package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.Condition
import dev.gateguardian.opkode.buildRecord
import dev.gateguardian.opkode.classpath.ClassFileSource
import dev.gateguardian.opkode.classpath.ClassPath
import dev.gateguardian.opkode.construct
import dev.gateguardian.opkode.hierarchy.ClassHierarchy
import dev.gateguardian.opkode.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.ifThenElse
import dev.gateguardian.opkode.model.AnnotationTarget
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import dev.gateguardian.opkode.util.VerificationOptions
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.AnnotationNode
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.RecordComponentNode
import org.objectweb.asm.tree.TypeInsnNode

class GraphAndAnnotationsSpec :
    FunSpec({
        test("ClassNode I/O, buildClassNode, and addMethod integrate seamlessly") {
            val baseName = InternalName("dev/gateguardian/opkode/tree/test/TreeAnimal")
            val dogName = InternalName("dev/gateguardian/opkode/tree/test/TreeDog")
            val catName = InternalName("dev/gateguardian/opkode/tree/test/TreeCat")
            val hostName = InternalName("dev/gateguardian/opkode/tree/test/TreeCaller")

            val baseNode =
                buildClassNode(baseName, ClassAccess.Public + ClassAccess.Abstract) {
                    defaultConstructor()
                    abstractMethod("speak", MethodDescriptor.of(TypeDescriptor.String))
                }
            val dogNode =
                buildClassNode(dogName, superName = baseName) {
                    defaultConstructor()
                    method("speak", MethodDescriptor.of(TypeDescriptor.String)) {
                        push("woof")
                        returnValue(TypeDescriptor.String)
                    }
                }
            val catNode =
                buildClassNode(catName, superName = baseName) {
                    defaultConstructor()
                    method("speak", MethodDescriptor.of(TypeDescriptor.String)) {
                        push("meow")
                        returnValue(TypeDescriptor.String)
                    }
                }

            val nodes = listOf(baseNode, dogNode, catNode)
            val hierarchy = nodes.toClassHierarchy() + ClassHierarchy.Default
            val resolver = nodes.toClassHierarchyResolver()
            resolver[dogName] shouldBe dogNode.toClassInfo()
            val mapHierarchy = nodes.associateBy { it.internalName }.toClassHierarchy()
            mapHierarchy[dogName] shouldBe dogNode.toClassInfo()
            emptyList<ClassNode>().toClassHierarchyResolver() shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            emptyMap<InternalName, ClassNode>().toClassHierarchyResolver() shouldBeSameInstanceAs
                ClassHierarchyResolver.Empty
            emptyList<ClassNode>().toClassHierarchy() shouldBeSameInstanceAs ClassHierarchy.Empty
            emptyMap<InternalName, ClassNode>().toClassHierarchy() shouldBeSameInstanceAs ClassHierarchy.Empty

            val baseBytes = baseNode.toByteArray(ClassWriter(0))
            val dogBytes = dogNode.toByteArray(hierarchy)
            val source = ClassFileSource.ofBytes(mapOf(baseName to baseBytes))
            source.readClassNode(baseName)?.internalName shouldBe baseName
            source.readClassNode(dogName).shouldBeNull()

            val tempDir =
                java.nio.file.Files
                    .createTempDirectory("opkode-tree-cp")
            try {
                val basePath = tempDir.resolve("${baseName.value}.class")
                val dogPath = tempDir.resolve("${dogName.value}.class")
                java.nio.file.Files
                    .createDirectories(basePath.parent)
                java.nio.file.Files
                    .write(basePath, baseBytes)
                java.nio.file.Files
                    .write(dogPath, dogBytes)
                ClassPath.ofDirectory(tempDir).use { cp ->
                    val walked = ArrayList<InternalName>()
                    cp.forEachClassNode { walked.add(it.internalName) }
                    walked.size shouldBe 2
                    walked.toSet() shouldBe setOf(baseName, dogName)
                }
            } finally {
                tempDir.toFile().deleteRecursively()
            }

            val hostNode =
                buildClassNode(hostName) {
                    defaultConstructor()
                    clinit { returnVoid() }
                }
            val pickMethod =
                hostNode.addMethod(
                    name = "pick",
                    descriptor = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Boolean),
                    access = MethodAccess.Public + MethodAccess.Static,
                ) {
                    loadParameter(0)
                    ifThenElse(
                        Condition.IsTrue,
                        thenBlock = { construct(dogName) },
                        elseBlock = { construct(catName) },
                    )
                    invokeVirtual(baseName, "speak", MethodDescriptor.of(TypeDescriptor.String))
                    returnValue(TypeDescriptor.String)
                }
            pickMethod.isConstructor.shouldBeFalse()
            hostNode
                .findConstructors()
                .single()
                .isConstructor
                .shouldBeTrue()
            hostNode
                .findClinit()
                .shouldNotBeNull()
                .isClinit
                .shouldBeTrue()
            hostNode.findMethods("pick") shouldHaveSize 1

            val newNode =
                pickMethod.instructions
                    .realInsns()
                    .filterIsInstance<TypeInsnNode>()
                    .first()
            newNode.internalName shouldBe dogName
            val callNode =
                pickMethod.instructions
                    .realInsns()
                    .filterIsInstance<MethodInsnNode>()
                    .last()
            callNode.methodRef shouldBe
                MethodRef(baseName, "speak", MethodDescriptor.of(TypeDescriptor.String), isInterface = false)

            val hostBytes = hostNode.toByteArray(hierarchy)
            BytecodeVerifier.verify(hostBytes, VerificationOptions(hierarchy = hierarchy))
            BytecodeVerifier.verify(baseNode.toByteArray())

            val loaded =
                InMemoryClassLoader().loadAll(
                    baseNode.toByteArray(hierarchy),
                    dogNode.toByteArray(hierarchy),
                    catNode.toByteArray(hierarchy),
                    hostBytes,
                )
            val hostCls = loaded.getValue(hostName.binaryName)
            hostCls.getMethod("pick", Boolean::class.javaPrimitiveType).invoke(null, true) shouldBe "woof"
            hostCls.getMethod("pick", Boolean::class.javaPrimitiveType).invoke(null, false) shouldBe "meow"
        }

        test("AnnotationNodes reads, writes, removes, and handles parameter and type annotations") {
            val markerAnn = InternalName("example/Marker")
            val nestedAnn = InternalName("example/Nested")
            val enumType = TypeDescriptor("Lexample/Mode;")
            val typeAnn = InternalName("example/TypeUse")

            val cn =
                buildClassNode(InternalName("dev/gateguardian/opkode/tree/test/AnnotatedSample")) {
                    annotation(markerAnn) {
                        this["enabled"] = true
                        this["count"] = 42
                        this["big"] = 999L
                        this["ratio"] = 2.5
                        this["label"] = "opkode"
                        this["target"] = TypeDescriptor.String
                        this["mode"] = EnumConstant(enumType, "FAST")
                        annotation("nested", nestedAnn) {
                            this["value"] = "inner"
                        }
                        this["nums"] = intArrayOf(1, 2, 3)
                        array("tags") {
                            add("a")
                            add("b")
                        }
                        array("types") {
                            add(TypeDescriptor.Int)
                            add(TypeDescriptor.String)
                        }
                        array("modes") {
                            add(EnumConstant(enumType, "SAFE"))
                            add(EnumConstant(enumType, "FAST"))
                        }
                        array("items") {
                            addAnnotation(nestedAnn) {
                                this["value"] = "item1"
                            }
                        }
                    }
                    typeAnnotation(AnnotationTarget.superType(), type = typeAnn, visible = false)
                    method(
                        "run",
                        MethodDescriptor.void(listOf(TypeDescriptor.String)),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        annotation(InternalName("example/InvisibleTag"), visible = false) {
                            this["value"] = "hidden"
                        }
                        parameterAnnotation(0, InternalName("example/ParamAnn")) {
                            this["value"] = "p0"
                        }
                        returnVoid()
                    }
                }

            val parsed = cn.toByteArray(ClassWriter(ClassWriter.COMPUTE_MAXS)).toClassNode()
            parsed.hasAnnotation(markerAnn).shouldBeTrue()
            parsed.allTypeAnnotations().toList() shouldHaveSize 1
            parsed.findTypeAnnotation(typeAnn).shouldNotBeNull()

            val ann = parsed.findAnnotation(InternalName("example/Marker")).shouldNotBeNull()
            ann.internalName shouldBe markerAnn
            ann
                .valuesMap()
                .keys
                .contains("enabled")
                .shouldBeTrue()
            ann.getTyped<Boolean>("enabled") shouldBe true
            ann.getTyped<Int>("count") shouldBe 42
            ann.getTyped<Long>("big") shouldBe 999L
            ann.getTyped<Double>("ratio") shouldBe 2.5
            ann.getTyped<String>("label") shouldBe "opkode"
            ann.getTyped<TypeDescriptor>("target") shouldBe TypeDescriptor.String
            ann.getTyped<EnumConstant>("mode") shouldBe EnumConstant(enumType, "FAST")
            ann.getTyped<AnnotationNode>("nested")?.getTyped<String>() shouldBe "inner"
            ann.getTypedList<Int>("nums").shouldContainExactly(1, 2, 3)
            ann.getTyped<IntArray>("nums")!!.toList().shouldContainExactly(1, 2, 3)
            ann.getTypedList<String>("tags").shouldContainExactly("a", "b")
            ann.getTypedList<TypeDescriptor>("types").shouldContainExactly(TypeDescriptor.Int, TypeDescriptor.String)
            ann.getTypedList<EnumConstant>("modes").shouldContainExactly(
                EnumConstant(enumType, "SAFE"),
                EnumConstant(enumType, "FAST"),
            )
            ann.getTypedList<AnnotationNode>("items")?.map { it.getTyped<String>() }.shouldContainExactly("item1")

            // Mutate and remove attributes
            ann["count"] = 100
            ann.getTyped<Int>("count") shouldBe 100
            ann.setArrayValue("tags") { add("updated") }
            ann.getTypedList<String>("tags").shouldContainExactly("updated")
            ann.removeValue("enabled").shouldBeTrue()
            ann.removeValue("missing").shouldBeFalse()
            ann.getTyped<Boolean>("enabled").shouldBeNull()

            val runMethod = parsed.findMethod("run").shouldNotBeNull()
            runMethod.findAnnotation(InternalName("example/InvisibleTag"))?.getTyped<String>() shouldBe "hidden"
            runMethod.hasParameterAnnotation(0, InternalName("example/ParamAnn")).shouldBeTrue()
            runMethod.findParameterAnnotation(0, InternalName("example/ParamAnn"))?.getTyped<String>() shouldBe "p0"
            runMethod.addParameterAnnotation(0, InternalName("example/SecondParamAnn"), visible = false) {
                this["value"] = "extra"
            }
            runMethod.removeParameterAnnotation(0, InternalName("example/ParamAnn")).shouldBeTrue()
            runMethod.hasParameterAnnotation(0, InternalName("example/ParamAnn")).shouldBeFalse()
            runMethod.hasParameterAnnotation(0, InternalName("example/SecondParamAnn")).shouldBeTrue()

            parsed.removeAnnotation(markerAnn).shouldBeTrue()
            parsed.hasAnnotation(markerAnn).shouldBeFalse()
        }

        test("buildAnnotationNode, buildRecordNode, mutable accessors, and unboxed primitive arrays round-trip") {
            val tagAnn = InternalName("example/TreeTag")
            val enumType = TypeDescriptor("Lexample/Phase;")

            val cn =
                ClassNode().apply {
                    buildRecord(InternalName("dev/gateguardian/opkode/tree/test/AnnotatedRecordNode")) {
                        annotation(tagAnn) {
                            this["name"] = "root"
                        }
                        component("id", TypeDescriptor.Int) {
                            annotation(tagAnn) {
                                this["value"] = "component-tag"
                            }
                        }
                    }
                }
            cn.classVersion = ClassVersion.Java17
            cn.classVersion shouldBe ClassVersion.Java17
            cn.classAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record
            cn.classAccess.isRecord.shouldBeTrue()

            val field = cn.findField("id").shouldNotBeNull()
            field.fieldAccess = FieldAccess.Private + FieldAccess.Final
            field.addAnnotation(tagAnn, visible = false) { this["value"] = "field-tag" }

            val accessor = cn.findMethod("id").shouldNotBeNull()
            accessor.methodAccess = MethodAccess.Public
            val getFieldInsn =
                accessor.instructions
                    .realInsns()
                    .filterIsInstance<FieldInsnNode>()
                    .single()
            getFieldInsn.fieldRef shouldBe FieldRef(cn.internalName, "id", TypeDescriptor.Int)

            val rc: RecordComponentNode = cn.recordComponents.single()
            rc.typeDescriptor shouldBe TypeDescriptor.Int

            val serialized = BytecodeVerifier.verify(cn)
            val parsed = serialized.toClassNode()
            parsed.findField("id")?.findAnnotation(tagAnn)?.getTyped<String>() shouldBe "field-tag"
            parsed.recordComponents
                .single()
                .findAnnotation(tagAnn)
                ?.getTyped<String>() shouldBe "component-tag"

            val annNode =
                buildAnnotationNode(InternalName("example/SafeLists")) {
                    this["singleEnum"] = EnumConstant(enumType, "FAST")
                    this["z"] = booleanArrayOf(true, false)
                    this["b"] = byteArrayOf(1, 2)
                    this["c"] = charArrayOf('a', 'b')
                    this["s"] = shortArrayOf(3, 4)
                    this["i"] = intArrayOf(5, 6)
                    this["j"] = longArrayOf(7L, 8L)
                    this["f"] = floatArrayOf(1.5f, 2.5f)
                    this["d"] = doubleArrayOf(3.5, 4.5)
                    array("strs") {
                        add("x")
                        add("y")
                    }
                    array("mixed") {
                        add("ok")
                        add(42)
                    }
                }

            annNode.getTypedList<String>("singleEnum").shouldBeNull()
            annNode.internalName shouldBe InternalName("example/SafeLists")
            annNode.getTyped<EnumConstant>("singleEnum") shouldBe EnumConstant(enumType, "FAST")
            annNode.getTypedList<String>("mixed").shouldBeNull()
            annNode.getTyped<IntArray>("strs").shouldBeNull()

            annNode.getTyped<BooleanArray>("z")!!.toList().shouldContainExactly(true, false)
            annNode.getTyped<ByteArray>("b")!!.toList().shouldContainExactly(1.toByte(), 2.toByte())
            annNode.getTyped<CharArray>("c")!!.toList().shouldContainExactly('a', 'b')
            annNode.getTyped<ShortArray>("s")!!.toList().shouldContainExactly(3.toShort(), 4.toShort())
            annNode.getTyped<IntArray>("i")!!.toList().shouldContainExactly(5, 6)
            annNode.getTyped<LongArray>("j")!!.toList().shouldContainExactly(7L, 8L)
            annNode.getTyped<FloatArray>("f")!!.toList().shouldContainExactly(1.5f, 2.5f)
            annNode.getTyped<DoubleArray>("d")!!.toList().shouldContainExactly(3.5, 4.5)

            annNode.getTypedList<Boolean>("z").shouldContainExactly(true, false)
            annNode.getTypedList<Byte>("b").shouldContainExactly(1.toByte(), 2.toByte())
            annNode.getTypedList<Char>("c").shouldContainExactly('a', 'b')
            annNode.getTypedList<Short>("s").shouldContainExactly(3.toShort(), 4.toShort())
            annNode.getTypedList<Int>("i").shouldContainExactly(5, 6)
            annNode.getTypedList<Long>("j").shouldContainExactly(7L, 8L)
            annNode.getTypedList<Float>("f").shouldContainExactly(1.5f, 2.5f)
            annNode.getTypedList<Double>("d").shouldContainExactly(3.5, 4.5)
        }
    })
