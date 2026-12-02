package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.core.ClassVersion
import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.FieldAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.annotation.EnumConstant
import dev.gateguardian.opkode.core.descriptor.FieldRef
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.MethodRef
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.dsl.ClassWriteOptions
import dev.gateguardian.opkode.core.dsl.emitClass
import dev.gateguardian.opkode.core.emit.Condition
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.ifThenElse
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.plus
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import dev.gateguardian.opkode.tree.annotation.addAnnotation
import dev.gateguardian.opkode.tree.annotation.addParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.allTypeAnnotations
import dev.gateguardian.opkode.tree.annotation.buildAnnotationNode
import dev.gateguardian.opkode.tree.annotation.findAnnotation
import dev.gateguardian.opkode.tree.annotation.findParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.findTypeAnnotation
import dev.gateguardian.opkode.tree.annotation.getAnnotation
import dev.gateguardian.opkode.tree.annotation.getAnnotationList
import dev.gateguardian.opkode.tree.annotation.getBoolean
import dev.gateguardian.opkode.tree.annotation.getBooleanArray
import dev.gateguardian.opkode.tree.annotation.getBooleanList
import dev.gateguardian.opkode.tree.annotation.getByteArray
import dev.gateguardian.opkode.tree.annotation.getByteList
import dev.gateguardian.opkode.tree.annotation.getCharArray
import dev.gateguardian.opkode.tree.annotation.getCharList
import dev.gateguardian.opkode.tree.annotation.getDouble
import dev.gateguardian.opkode.tree.annotation.getDoubleArray
import dev.gateguardian.opkode.tree.annotation.getDoubleList
import dev.gateguardian.opkode.tree.annotation.getEnum
import dev.gateguardian.opkode.tree.annotation.getEnumList
import dev.gateguardian.opkode.tree.annotation.getFloatArray
import dev.gateguardian.opkode.tree.annotation.getFloatList
import dev.gateguardian.opkode.tree.annotation.getInt
import dev.gateguardian.opkode.tree.annotation.getIntArray
import dev.gateguardian.opkode.tree.annotation.getIntList
import dev.gateguardian.opkode.tree.annotation.getLong
import dev.gateguardian.opkode.tree.annotation.getLongArray
import dev.gateguardian.opkode.tree.annotation.getLongList
import dev.gateguardian.opkode.tree.annotation.getShortArray
import dev.gateguardian.opkode.tree.annotation.getShortList
import dev.gateguardian.opkode.tree.annotation.getString
import dev.gateguardian.opkode.tree.annotation.getStringList
import dev.gateguardian.opkode.tree.annotation.getType
import dev.gateguardian.opkode.tree.annotation.getTypeList
import dev.gateguardian.opkode.tree.annotation.hasAnnotation
import dev.gateguardian.opkode.tree.annotation.hasParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.removeAnnotation
import dev.gateguardian.opkode.tree.annotation.removeParameterAnnotation
import dev.gateguardian.opkode.tree.annotation.removeValue
import dev.gateguardian.opkode.tree.annotation.setArrayValue
import dev.gateguardian.opkode.tree.annotation.setValue
import dev.gateguardian.opkode.tree.annotation.valuesMap
import dev.gateguardian.opkode.tree.insn.realInsns
import dev.gateguardian.opkode.tree.node.addMethod
import dev.gateguardian.opkode.tree.node.buildClassNode
import dev.gateguardian.opkode.tree.node.buildRecordNode
import dev.gateguardian.opkode.tree.node.classAccess
import dev.gateguardian.opkode.tree.node.classVersion
import dev.gateguardian.opkode.tree.node.fieldAccess
import dev.gateguardian.opkode.tree.node.fieldRef
import dev.gateguardian.opkode.tree.node.findClinit
import dev.gateguardian.opkode.tree.node.findConstructors
import dev.gateguardian.opkode.tree.node.findField
import dev.gateguardian.opkode.tree.node.findMethod
import dev.gateguardian.opkode.tree.node.findMethods
import dev.gateguardian.opkode.tree.node.internalName
import dev.gateguardian.opkode.tree.node.isClinit
import dev.gateguardian.opkode.tree.node.isConstructor
import dev.gateguardian.opkode.tree.node.methodAccess
import dev.gateguardian.opkode.tree.node.methodRef
import dev.gateguardian.opkode.tree.node.toByteArray
import dev.gateguardian.opkode.tree.node.toClassNode
import dev.gateguardian.opkode.tree.node.toHierarchyResolver
import dev.gateguardian.opkode.tree.node.typeDescriptor
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.TypeReference
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.FieldNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.RecordComponentNode
import org.objectweb.asm.tree.TypeInsnNode

class GraphAndAnnotationsSpec :
    FunSpec({
        test("ClassNode I/O, toHierarchyResolver, buildClassNode, and addMethod integrate seamlessly") {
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

            val resolver =
                listOf(baseNode, dogNode, catNode).toHierarchyResolver() + ClassHierarchyResolver.ofClassLoader()
            val options = ClassWriteOptions { this.resolver = resolver }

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

            val hostBytes = hostNode.toByteArray(options)
            BytecodeVerifier.verifyBytecode(hostBytes, resolver = resolver)

            val loaded =
                InMemoryClassLoader().loadAll(
                    baseNode.toByteArray(options),
                    dogNode.toByteArray(options),
                    catNode.toByteArray(options),
                    hostBytes,
                )
            val hostCls = loaded.getValue(hostName.binaryName)
            hostCls.getMethod("pick", Boolean::class.javaPrimitiveType).invoke(null, true) shouldBe "woof"
            hostCls.getMethod("pick", Boolean::class.javaPrimitiveType).invoke(null, false) shouldBe "meow"
        }

        test("AnnotationNodes reads, writes, removes, and handles parameter and type annotations") {
            val markerAnn = TypeDescriptor("Lexample/Marker;")
            val nestedAnn = TypeDescriptor("Lexample/Nested;")
            val enumType = TypeDescriptor("Lexample/Mode;")
            val typeAnn = TypeDescriptor("Lexample/TypeUse;")

            val cn =
                buildClassNode(InternalName("dev/gateguardian/opkode/tree/test/AnnotatedSample")) {
                    annotation(markerAnn) {
                        value("enabled", true)
                        value("count", 42)
                        value("big", 999L)
                        value("ratio", 2.5)
                        value("label", "opkode")
                        typeValue("target", TypeDescriptor.String)
                        enumValue("mode", enumType, "FAST")
                        annotation("nested", nestedAnn) {
                            value("value", "inner")
                        }
                        value("nums", intArrayOf(1, 2, 3))
                        array("tags") {
                            add("a")
                            add("b")
                        }
                        array("types") {
                            addType(TypeDescriptor.Int)
                            addType(TypeDescriptor.String)
                        }
                        array("modes") {
                            addEnum(enumType, "SAFE")
                            addEnum(enumType, "FAST")
                        }
                        array("items") {
                            addAnnotation(nestedAnn) {
                                value("value", "item1")
                            }
                        }
                    }
                    typeAnnotation(TypeReference.newSuperTypeReference(-1), type = typeAnn, visible = false)
                    method(
                        "run",
                        MethodDescriptor.void(TypeDescriptor.String),
                        MethodAccess.Public + MethodAccess.Static,
                    ) {
                        annotation(InternalName("example/InvisibleTag"), visible = false) {
                            value("value", "hidden")
                        }
                        parameterAnnotation(0, InternalName("example/ParamAnn")) {
                            value("value", "p0")
                        }
                        returnVoid()
                    }
                }

            val parsed = cn.toByteArray().toClassNode()
            parsed.hasAnnotation(markerAnn).shouldBeTrue()
            parsed.allTypeAnnotations().toList() shouldHaveSize 1
            parsed.findTypeAnnotation(typeAnn).shouldNotBeNull()

            val ann = parsed.findAnnotation(InternalName("example/Marker")).shouldNotBeNull()
            ann
                .valuesMap()
                .keys
                .contains("enabled")
                .shouldBeTrue()
            ann.getBoolean("enabled") shouldBe true
            ann.getInt("count") shouldBe 42
            ann.getLong("big") shouldBe 999L
            ann.getDouble("ratio") shouldBe 2.5
            ann.getString("label") shouldBe "opkode"
            ann.getType("target") shouldBe TypeDescriptor.String
            ann.getEnum("mode") shouldBe EnumConstant(enumType, "FAST")
            ann.getAnnotation("nested")?.getString() shouldBe "inner"
            ann.getIntList("nums").shouldContainExactly(1, 2, 3)
            ann.getIntArray("nums")!!.toList().shouldContainExactly(1, 2, 3)
            ann.getStringList("tags").shouldContainExactly("a", "b")
            ann.getTypeList("types").shouldContainExactly(TypeDescriptor.Int, TypeDescriptor.String)
            ann.getEnumList("modes").shouldContainExactly(
                EnumConstant(enumType, "SAFE"),
                EnumConstant(enumType, "FAST"),
            )
            ann.getAnnotationList("items")?.map { it.getString() }.shouldContainExactly("item1")

            // Mutate and remove attributes
            ann.setValue("count", 100)
            ann.getInt("count") shouldBe 100
            ann.setArrayValue("tags") { add("updated") }
            ann.getStringList("tags").shouldContainExactly("updated")
            ann.removeValue("enabled").shouldBeTrue()
            ann.removeValue("missing").shouldBeFalse()
            ann.getBoolean("enabled").shouldBeNull()

            val runMethod = parsed.findMethod("run").shouldNotBeNull()
            runMethod.findAnnotation(InternalName("example/InvisibleTag"))?.getString() shouldBe "hidden"
            runMethod.hasParameterAnnotation(0, InternalName("example/ParamAnn")).shouldBeTrue()
            runMethod.findParameterAnnotation(0, InternalName("example/ParamAnn"))?.getString() shouldBe "p0"
            runMethod.addParameterAnnotation(0, InternalName("example/SecondParamAnn"), visible = false) {
                value("value", "extra")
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
                buildRecordNode(InternalName("dev/gateguardian/opkode/tree/test/AnnotatedRecordNode")) {
                    annotation(tagAnn) {
                        value("name", "root")
                    }
                    component("id", TypeDescriptor.Int) {
                        annotation(tagAnn) {
                            value("value", "component-tag")
                        }
                    }
                }
            cn.classVersion = ClassVersion.Java17
            cn.classVersion shouldBe ClassVersion.Java17
            cn.classAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Super + ClassAccess.Record
            cn.classAccess.isRecord.shouldBeTrue()

            val field = cn.findField("id").shouldNotBeNull()
            field.fieldAccess = FieldAccess.Private + FieldAccess.Final
            field.addAnnotation(tagAnn, visible = false) { value("value", "field-tag") }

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

            val serialized = BytecodeVerifier.verifyClassNode(cn)
            val parsed = serialized.toClassNode()
            parsed.findField("id")?.findAnnotation(tagAnn)?.getString() shouldBe "field-tag"
            parsed.recordComponents
                .single()
                .findAnnotation(tagAnn)
                ?.getString() shouldBe "component-tag"

            val annNode =
                buildAnnotationNode(InternalName("example/SafeLists")) {
                    enumValue("singleEnum", enumType, "FAST")
                    value("z", booleanArrayOf(true, false))
                    value("b", byteArrayOf(1, 2))
                    value("c", charArrayOf('a', 'b'))
                    value("s", shortArrayOf(3, 4))
                    value("i", intArrayOf(5, 6))
                    value("j", longArrayOf(7L, 8L))
                    value("f", floatArrayOf(1.5f, 2.5f))
                    value("d", doubleArrayOf(3.5, 4.5))
                    array("strs") {
                        add("x")
                        add("y")
                    }
                    array("mixed") {
                        add("ok")
                        add(42)
                    }
                }

            annNode.getStringList("singleEnum").shouldBeNull()
            annNode.getEnum("singleEnum") shouldBe EnumConstant(enumType, "FAST")
            annNode.getStringList("mixed").shouldBeNull()
            annNode.getIntArray("strs").shouldBeNull()

            annNode.getBooleanArray("z")!!.toList().shouldContainExactly(true, false)
            annNode.getByteArray("b")!!.toList().shouldContainExactly(1.toByte(), 2.toByte())
            annNode.getCharArray("c")!!.toList().shouldContainExactly('a', 'b')
            annNode.getShortArray("s")!!.toList().shouldContainExactly(3.toShort(), 4.toShort())
            annNode.getIntArray("i")!!.toList().shouldContainExactly(5, 6)
            annNode.getLongArray("j")!!.toList().shouldContainExactly(7L, 8L)
            annNode.getFloatArray("f")!!.toList().shouldContainExactly(1.5f, 2.5f)
            annNode.getDoubleArray("d")!!.toList().shouldContainExactly(3.5, 4.5)

            annNode.getBooleanList("z").shouldContainExactly(true, false)
            annNode.getByteList("b").shouldContainExactly(1.toByte(), 2.toByte())
            annNode.getCharList("c").shouldContainExactly('a', 'b')
            annNode.getShortList("s").shouldContainExactly(3.toShort(), 4.toShort())
            annNode.getIntList("i").shouldContainExactly(5, 6)
            annNode.getLongList("j").shouldContainExactly(7L, 8L)
            annNode.getFloatList("f").shouldContainExactly(1.5f, 2.5f)
            annNode.getDoubleList("d").shouldContainExactly(3.5, 4.5)
        }
    })
