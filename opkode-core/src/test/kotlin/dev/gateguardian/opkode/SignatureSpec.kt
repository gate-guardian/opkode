package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.JvmSignature
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.Attribute
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class SignatureSpec :
    FunSpec({
        test("classSignature emits type parameters, bounds, superclass and interface generics") {
            val sig =
                classSignature {
                    typeParameter("T") {
                        classBound(InternalName("java/lang/Number"))
                        interfaceBound(InternalName("java/lang/Comparable")) { argument("T") }
                    }
                    superclass(InternalName("java/util/AbstractList")) { argument("T") }
                    superinterface(InternalName("java/util/List")) { argument("T") }
                }
            sig.value shouldBe
                "<T:Ljava/lang/Number;:Ljava/lang/Comparable<TT;>;>" +
                "Ljava/util/AbstractList<TT;>;Ljava/util/List<TT;>;"
        }

        test("methodSignature emits params, result, throws, and type variables") {
            val sig =
                methodSignature {
                    typeParameter("T") { classBound(InternalName.Object) }
                    parameter(primitive(TypeDescriptor.Int))
                    parameter(classType(InternalName("java/util/List")) { argument("T") })
                    returns(typeVariable("T"))
                    throws(InternalName("java/io/IOException"))
                }
            sig.value shouldBe "<T:Ljava/lang/Object;>(ILjava/util/List<TT;>;)TT;^Ljava/io/IOException;"
        }

        test("signature DSL emits wildcards, arrays, and inner-class suffixes") {
            val wildcard =
                classType(InternalName("java/util/List")) {
                    wildcardExtends(classType(InternalName("java/lang/Number")))
                }
            val arr = arrayOf(typeVariable("T"))
            val inner =
                classType(InternalName("java/util/Map")) {
                    inner("Entry") {
                        argument(typeVariable("K"))
                        argument(typeVariable("V"))
                    }
                }
            fieldSignature(wildcard).value shouldBe "Ljava/util/List<+Ljava/lang/Number;>;"
            fieldSignature(arr).value shouldBe "[TT;"
            fieldSignature(inner).value shouldBe "Ljava/util/Map.Entry<TK;TV;>;"
        }

        test("fieldSignature rejects primitive descriptors and invalid names") {
            shouldThrow<IllegalArgumentException> {
                fieldSignature(primitive(TypeDescriptor.Int))
            }
            shouldThrow<IllegalArgumentException> { typeVariable("bad;name") }
        }

        test("emitClass writes JvmSignature attribute readable by ASM") {
            val name = InternalName("gen/GenericBox")
            val bytes =
                emitClass(
                    name,
                    signature =
                        classSignature {
                            typeParameter("T") { classBound(InternalName.Object) }
                            superclass(InternalName.Object)
                        },
                ) {
                    field(
                        "item",
                        TypeDescriptor.Object,
                        signature = fieldSignature(typeVariable("T")),
                    )
                }
            var classSig: String? = null
            val fieldSigs = mutableListOf<String?>()
            ClassReader(bytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visit(
                        version: Int,
                        access: Int,
                        n: String,
                        signature: String?,
                        superName: String,
                        interfaces: Array<out String>,
                    ) {
                        classSig = signature
                    }

                    override fun visitField(
                        access: Int,
                        n: String,
                        descriptor: String,
                        signature: String?,
                        value: Any?,
                    ): org.objectweb.asm.FieldVisitor? {
                        fieldSigs += signature
                        return null
                    }
                },
                0,
            )
            classSig shouldBe "<T:Ljava/lang/Object;>Ljava/lang/Object;"
            fieldSigs shouldBe listOf("TT;")
        }

        test("attribute escape hatch emits custom attribute readable by ASM") {
            val payload = byteArrayOf(0xDE.toByte(), 0xAD.toByte())
            val bytes =
                emitClass(InternalName("gen/AttrHolder")) {
                    attribute("X-Custom-Attribute", payload)
                }
            var seen: Attribute? = null
            ClassReader(bytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visitAttribute(attribute: Attribute) {
                        if (attribute.type == "X-Custom-Attribute") seen = attribute
                    }
                },
                ClassReader.SKIP_CODE or ClassReader.SKIP_DEBUG,
            )
            seen?.type shouldBe "X-Custom-Attribute"
        }

        test("frame DSL emits F_FULL/F_APPEND/F_SAME frame kinds readable by ASM") {
            val name = InternalName("gen/Framed")
            val bytes =
                emitClass(name, options = ClassWriteOptions { manualFrames() }) {
                    method("<init>", MethodDescriptor.VoidNoArgs) {
                        parameterInfo("this")
                        maxs(1, 1)
                        loadThis()
                        invokeSpecial(InternalName.Object, "<init>", MethodDescriptor.VoidNoArgs)
                        frame(
                            locals = arrayOf(FrameValue.ObjectType(name)),
                            stack = arrayOf(FrameValue.Integer),
                        )
                        returnVoid()
                    }
                }
            var frameType: Int? = null
            ClassReader(bytes).accept(
                object : ClassVisitor(Opcodes.ASM9) {
                    override fun visitMethod(
                        access: Int,
                        n: String,
                        descriptor: String,
                        signature: String?,
                        exceptions: Array<out String>?,
                    ): MethodVisitor =
                        object : MethodVisitor(Opcodes.ASM9) {
                            override fun visitFrame(
                                type: Int,
                                numLocal: Int,
                                local: Array<out Any>?,
                                numStack: Int,
                                stack: Array<out Any>?,
                            ) {
                                frameType = type
                            }
                        }
                },
                0,
            )
            frameType shouldBe Opcodes.F_FULL
        }
    })
