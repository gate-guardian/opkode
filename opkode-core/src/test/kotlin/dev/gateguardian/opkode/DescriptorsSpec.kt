package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.EnumConstant
import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.TypeKind
import dev.gateguardian.opkode.model.parseJavaRelease
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.lang.annotation.RetentionPolicy
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

class DescriptorsSpec :
    FunSpec({
        test("InternalName validates class and array internal names and maps KClass consistently") {
            val str = InternalName("java/lang/String")
            str.isArray.shouldBeFalse()
            str.binaryName shouldBe "java.lang.String"
            str.packageName shouldBe "java.lang"
            str.simpleName shouldBe "String"
            str.toTypeDescriptor() shouldBe TypeDescriptor.String
            str.toAsmType() shouldBe Type.getObjectType("java/lang/String")

            val defaultPkg = InternalName("Main")
            defaultPkg.packageName shouldBe ""
            defaultPkg.simpleName shouldBe "Main"

            val arr = InternalName("[[Ljava/lang/String;")
            arr.isArray.shouldBeTrue()
            arr.packageName shouldBe ""
            arr.simpleName shouldBe "[[Ljava/lang/String;"
            arr.toTypeDescriptor() shouldBe TypeDescriptor("[[Ljava/lang/String;")

            InternalName.fromBinaryName("dev.gateguardian.Foo") shouldBe InternalName("dev/gateguardian/Foo")
            InternalName.of<Int>() shouldBe InternalName("java/lang/Integer")
            InternalName.of(Int::class) shouldBe InternalName("java/lang/Integer")
            InternalName.of(IntArray::class) shouldBe InternalName("[I")
        }

        test("InternalName rejects invalid formats and primitive Java Class instances") {
            shouldThrow<IllegalArgumentException> { InternalName("") }
            shouldThrow<IllegalArgumentException> { InternalName("java.lang.String") }
            shouldThrow<IllegalArgumentException> { InternalName("Ljava/lang/String;") }
            shouldThrow<IllegalArgumentException> { InternalName("/java/lang/String") }
            shouldThrow<IllegalArgumentException> { InternalName("java/lang/String/") }
            shouldThrow<IllegalArgumentException> { InternalName("java//String") }
            shouldThrow<IllegalArgumentException> { InternalName("[V") }
            shouldThrow<IllegalArgumentException> { InternalName.of(Int::class.javaPrimitiveType!!) }
            shouldThrow<IllegalArgumentException> { InternalName.of(Type.INT_TYPE) }
        }

        test("TypeDescriptor and TypeKind model primitives, references, arrays, and Unit vs Void") {
            TypeDescriptor.of<Int>() shouldBe TypeDescriptor.Int
            TypeDescriptor.of<Int?>() shouldBe TypeDescriptor("Ljava/lang/Integer;")
            TypeDescriptor.of(Int::class.javaObjectType) shouldBe TypeDescriptor("Ljava/lang/Integer;")
            TypeDescriptor.of(Int::class.javaPrimitiveType!!) shouldBe TypeDescriptor.Int
            TypeDescriptor.of<String>() shouldBe TypeDescriptor.String
            TypeDescriptor.of<IntArray>() shouldBe TypeDescriptor("[I")
            TypeDescriptor.of<Unit>() shouldBe TypeDescriptor("Lkotlin/Unit;")

            TypeDescriptor.Void.kind shouldBe TypeKind.Void
            TypeDescriptor.Void.slotSize shouldBe 0
            TypeDescriptor.Void.isVoid.shouldBeTrue()
            TypeDescriptor.Void.isPrimitive.shouldBeFalse()

            TypeDescriptor.Boolean.kind shouldBe TypeKind.Boolean
            TypeKind.Boolean.isSubword.shouldBeTrue()
            TypeKind.Boolean.isNumeric.shouldBeFalse()
            TypeKind.Byte.isSubword.shouldBeTrue()
            TypeKind.Char.isSubword.shouldBeTrue()
            TypeKind.Short.isSubword.shouldBeTrue()
            TypeKind.Int.isSubword.shouldBeFalse()
            TypeKind.Byte.isIntegral.shouldBeTrue()
            TypeKind.Float.isFloatingPoint.shouldBeTrue()
            TypeKind.Double.slotSize shouldBe 2
            TypeKind.Int.toTypeDescriptorOrNull() shouldBe TypeDescriptor.Int
            TypeKind.Reference.toTypeDescriptorOrNull().shouldBeNull()

            // Bidirectional primitive <-> wrapper mappings (strictly 8 primitives; Void excluded)
            val primitiveWrapperPairs =
                listOf(
                    TypeKind.Boolean to "java/lang/Boolean",
                    TypeKind.Byte to "java/lang/Byte",
                    TypeKind.Char to "java/lang/Character",
                    TypeKind.Short to "java/lang/Short",
                    TypeKind.Int to "java/lang/Integer",
                    TypeKind.Long to "java/lang/Long",
                    TypeKind.Float to "java/lang/Float",
                    TypeKind.Double to "java/lang/Double",
                )
            for ((kind, wrapperPath) in primitiveWrapperPairs) {
                val primDesc = kind.toTypeDescriptorOrNull()!!
                val wrapperName = InternalName(wrapperPath)
                kind.wrapperInternalName shouldBe wrapperName
                primDesc.boxedInternalNameOrNull() shouldBe wrapperName
                primDesc.boxedTypeOrNull() shouldBe wrapperName.toTypeDescriptor()
                wrapperName.unboxedTypeOrNull() shouldBe primDesc
                wrapperName.toTypeDescriptor().unboxedTypeOrNull() shouldBe primDesc
            }
            TypeKind.Void.wrapperInternalName.shouldBeNull()
            TypeKind.Reference.wrapperInternalName.shouldBeNull()
            TypeDescriptor.Void.boxedInternalNameOrNull().shouldBeNull()
            TypeDescriptor.Void.boxedTypeOrNull().shouldBeNull()
            TypeDescriptor.String.boxedInternalNameOrNull().shouldBeNull()
            InternalName("java/lang/Void").unboxedTypeOrNull().shouldBeNull()
            InternalName.String.unboxedTypeOrNull().shouldBeNull()
            TypeDescriptor("Ljava/lang/Void;").unboxedTypeOrNull().shouldBeNull()

            // Cached ClassValue lookups remain consistent across repeated calls
            InternalName.of(String::class.java) shouldBe InternalName.String
            InternalName.of(String::class.java) shouldBe InternalName.String
            TypeDescriptor.of(Void.TYPE) shouldBe TypeDescriptor.Void
            TypeDescriptor.of(String::class.java) shouldBe TypeDescriptor.String
            TypeDescriptor.of<IntArray>() shouldBe TypeDescriptor("[I")

            TypeDescriptor.Long.slotSize shouldBe 2
            TypeDescriptor.Double.slotSize shouldBe 2
            TypeDescriptor.Int.slotSize shouldBe 1
            TypeDescriptor.Int.isPrimitive.shouldBeTrue()

            val matrix = TypeDescriptor.String.arrayOf(2)
            matrix.kind shouldBe TypeKind.Reference
            matrix.value shouldBe "[[Ljava/lang/String;"
            matrix.isArray.shouldBeTrue()
            matrix.isReference.shouldBeTrue()
            matrix.arrayDimensions shouldBe 2
            matrix.componentType() shouldBe TypeDescriptor("[Ljava/lang/String;")
            matrix.elementType() shouldBe TypeDescriptor.String
            matrix.toInternalName() shouldBe InternalName("[[Ljava/lang/String;")
            TypeDescriptor.String.toInternalName() shouldBe InternalName.String

            shouldThrow<IllegalArgumentException> { TypeDescriptor.Void.arrayOf() }
            shouldThrow<IllegalArgumentException> { TypeDescriptor.Int.toInternalName() }
            shouldThrow<IllegalArgumentException> { TypeDescriptor("[V") }
            shouldThrow<IllegalArgumentException> { TypeDescriptor("Ljava.lang.String;") }
        }

        test("MethodDescriptor validates signatures, void factories, and computes parameter slots") {
            MethodDescriptor.VoidNoArgs shouldBe MethodDescriptor("()V")
            MethodDescriptor.void(listOf(TypeDescriptor.Int)) shouldBe MethodDescriptor("(I)V")
            MethodDescriptor.void(listOf(TypeDescriptor.Int, TypeDescriptor.String)) shouldBe
                MethodDescriptor("(ILjava/lang/String;)V")

            val md =
                MethodDescriptor.of(
                    returnType = TypeDescriptor.Double,
                    TypeDescriptor.Int,
                    TypeDescriptor.Long,
                    TypeDescriptor.String,
                    TypeDescriptor.Double,
                )
            md.value shouldBe "(IJLjava/lang/String;D)D"
            md.parameterPrefix shouldBe "(IJLjava/lang/String;D)"
            md.returnType shouldBe TypeDescriptor.Double
            md.parameterCount shouldBe 4
            md.parameterSlots shouldBe 6
            md.parameterTypes.shouldContainExactly(
                TypeDescriptor.Int,
                TypeDescriptor.Long,
                TypeDescriptor.String,
                TypeDescriptor.Double,
            )

            md.totalParameterSlots(isStatic = true) shouldBe 6
            md.totalParameterSlots(isStatic = false) shouldBe 7

            md.parameterSlotOffset(0, isStatic = true) shouldBe 0
            md.parameterSlotOffset(1, isStatic = true) shouldBe 1
            md.parameterSlotOffset(2, isStatic = true) shouldBe 3
            md.parameterSlotOffset(3, isStatic = true) shouldBe 4

            md.parameterSlotOffset(0, isStatic = false) shouldBe 1
            md.parameterSlotOffset(1, isStatic = false) shouldBe 2
            md.parameterSlotOffset(2, isStatic = false) shouldBe 4
            md.parameterSlotOffset(3, isStatic = false) shouldBe 5

            shouldThrow<IndexOutOfBoundsException> { md.parameterSlotOffset(-1, isStatic = true) }
            shouldThrow<IndexOutOfBoundsException> { md.parameterSlotOffset(4, isStatic = true) }
            shouldThrow<IllegalArgumentException> { MethodDescriptor("(V)V") }
            shouldThrow<IllegalArgumentException> { MethodDescriptor("()X") }
        }

        test("ClassVersion compares major/minor safely including preview flags") {
            ClassVersion.Java8.raw shouldBe Opcodes.V1_8
            ClassVersion.Java8.major shouldBe Opcodes.V1_8
            ClassVersion.Java8.minor shouldBe 0
            ClassVersion.Java8.isPreview.shouldBeFalse()

            val preview21 = ClassVersion.Java21.withPreview()
            preview21.major shouldBe Opcodes.V21
            preview21.minor shouldBe 0xFFFF
            preview21.isPreview.shouldBeTrue()
            preview21.withoutPreview() shouldBe ClassVersion.Java21
            (preview21 > ClassVersion.Java17).shouldBeTrue()
            (preview21 > ClassVersion.Java21).shouldBeTrue()
            (ClassVersion.Java22 > preview21).shouldBeTrue()
            (ClassVersion.of(65, 0) == ClassVersion.Java21).shouldBeTrue()

            ClassVersion.Java21.javaRelease shouldBe 21
            ClassVersion.ofJava(21) shouldBe ClassVersion.Java21
            ClassVersion.ofJava(4).major shouldBe Opcodes.V1_4
            ClassVersion.Java26.major shouldBe Opcodes.V26
            ClassVersion.Java21.toString() shouldBe "Java 21 (v65.0)"
            ClassVersion.of(Opcodes.V1_2).toString() shouldBe "Java 1.2 (v46.0)"
            preview21.toString().startsWith("Java 21 (preview").shouldBeTrue()

            shouldThrow<IllegalArgumentException> { ClassVersion(44) }
            shouldThrow<IllegalArgumentException> { ClassVersion.ofJava(0) }
        }

        test("FieldRef, MethodRef, and EnumConstant support reflection factories and structural equality") {
            val outRef = FieldRef.of(System::class.java.getField("out"))
            outRef.owner shouldBe InternalName("java/lang/System")
            outRef.name shouldBe "out"
            outRef.type shouldBe TypeDescriptor("Ljava/io/PrintStream;")
            outRef shouldBe FieldRef(InternalName("java/lang/System"), "out", TypeDescriptor("Ljava/io/PrintStream;"))

            val lenRef = MethodRef.of(String::class.java.getMethod("length"))
            lenRef.owner shouldBe InternalName.String
            lenRef.name shouldBe "length"
            lenRef.descriptor shouldBe MethodDescriptor.of(TypeDescriptor.Int)
            lenRef.isInterface.shouldBeFalse()

            val ctorRef = MethodRef.of(StringBuilder::class.java.getConstructor(String::class.java))
            ctorRef.name shouldBe "<init>"
            ctorRef.descriptor shouldBe MethodDescriptor.void(listOf(TypeDescriptor.String))

            val ec = EnumConstant.of(RetentionPolicy.RUNTIME)
            ec shouldBe EnumConstant.of(InternalName("java/lang/annotation/RetentionPolicy"), "RUNTIME")

            shouldThrow<IllegalArgumentException> {
                FieldRef(InternalName("[I"), "bad", TypeDescriptor.Int)
            }
            shouldThrow<IllegalArgumentException> {
                MethodRef(InternalName.String, "<init>", MethodDescriptor.of(TypeDescriptor.Int))
            }
        }

        test("TypeDescriptor and MethodDescriptor enforce JVMS 255-dimension array limit") {
            TypeDescriptor.Int.arrayOf(255).arrayDimensions shouldBe 255
            shouldThrow<IllegalArgumentException> { TypeDescriptor.Int.arrayOf(0) }
            shouldThrow<IllegalArgumentException> { TypeDescriptor.Int.arrayOf(256) }
            shouldThrow<IllegalArgumentException> { TypeDescriptor.Int.arrayOf(200).arrayOf(56) }

            TypeDescriptor("[".repeat(255) + "I").arrayDimensions shouldBe 255
            shouldThrow<IllegalArgumentException> { TypeDescriptor("[".repeat(256) + "I") }
            shouldThrow<IllegalArgumentException> { MethodDescriptor("(" + "[".repeat(256) + "I)V") }
        }

        test("InternalName.arrayOf, TypeDescriptor.fromInternalName/fromBinaryName, and MethodRef array rules") {
            InternalName.String.arrayOf() shouldBe InternalName("[Ljava/lang/String;")
            InternalName.String.arrayOf(2) shouldBe InternalName("[[Ljava/lang/String;")
            InternalName("[I").arrayOf() shouldBe InternalName("[[I")
            InternalName.String.arrayOf(255) shouldBe InternalName("[".repeat(255) + "Ljava/lang/String;")
            shouldThrow<IllegalArgumentException> { InternalName.String.arrayOf(0) }
            shouldThrow<IllegalArgumentException> { InternalName.String.arrayOf(256) }
            shouldThrow<IllegalArgumentException> { InternalName("[I").arrayOf(255) }

            TypeDescriptor.fromInternalName("java/lang/String") shouldBe TypeDescriptor.String
            TypeDescriptor.fromInternalName("[I") shouldBe TypeDescriptor("[I")
            TypeDescriptor.fromBinaryName("dev.gateguardian.Foo") shouldBe TypeDescriptor("Ldev/gateguardian/Foo;")
            shouldThrow<IllegalArgumentException> { TypeDescriptor.fromInternalName("") }
            shouldThrow<IllegalArgumentException> { TypeDescriptor.fromInternalName("java.lang.String") }
            shouldThrow<IllegalArgumentException> { TypeDescriptor.fromBinaryName("") }
            shouldThrow<IllegalArgumentException> { TypeDescriptor.fromBinaryName("dev/gateguardian/Foo") }

            val arrayClone = MethodRef(InternalName("[I"), "clone", MethodDescriptor.of(TypeDescriptor.Object))
            arrayClone.owner shouldBe InternalName("[I")
            shouldThrow<IllegalArgumentException> {
                MethodRef(InternalName("[I"), "clone", MethodDescriptor.of(TypeDescriptor.Object), isInterface = true)
            }
        }

        test("ClassVersion.currentRuntime and parseJavaRelease handle legacy and modern version strings") {
            parseJavaRelease("1.8") shouldBe 8
            parseJavaRelease("1.8.0_412") shouldBe 8
            parseJavaRelease("9") shouldBe 9
            parseJavaRelease("17.0.10") shouldBe 17
            parseJavaRelease("25.0.4-ea") shouldBe 25
            parseJavaRelease(null) shouldBe 8
            parseJavaRelease("invalid") shouldBe 8

            (ClassVersion.currentRuntime() >= ClassVersion.Java8).shouldBeTrue()
        }
    })
