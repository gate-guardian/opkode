package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.FieldRef
import dev.gateguardian.opkode.model.Handles
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.MethodRef
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.constantDynamic
import dev.gateguardian.opkode.model.remap
import dev.gateguardian.opkode.model.remapConstant
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.objectweb.asm.Type

class TypeRemappingSpec :
    FunSpec({
        val oldFoo = InternalName("old/pkg/Foo")
        val newFoo = InternalName("new/pkg/Foo")
        val oldBar = InternalName("old/pkg/Bar")
        val newBar = InternalName("new/pkg/Bar")

        val mapper: (InternalName) -> InternalName = { name ->
            when (name) {
                oldFoo -> newFoo
                oldBar -> newBar
                else -> name
            }
        }

        test("InternalName, TypeDescriptor, MethodDescriptor, FieldRef, and MethodRef remap selectively") {
            oldFoo.remap(mapper) shouldBe newFoo
            InternalName.String.remap(mapper) shouldBe InternalName.String
            InternalName("[I").remap(mapper) shouldBe InternalName("[I")
            InternalName("[[Lold/pkg/Foo;").remap(mapper) shouldBe InternalName("[[Lnew/pkg/Foo;")

            TypeDescriptor.Int.remap(mapper) shouldBe TypeDescriptor.Int
            oldFoo.toTypeDescriptor().remap(mapper) shouldBe newFoo.toTypeDescriptor()
            oldFoo.toTypeDescriptor().arrayOf(2).remap(mapper) shouldBe newFoo.toTypeDescriptor().arrayOf(2)
            TypeDescriptor("[J").remap(mapper) shouldBe TypeDescriptor("[J")

            val methodDesc =
                MethodDescriptor.of(
                    newFoo.toTypeDescriptor(),
                    TypeDescriptor.Int,
                    newBar.toTypeDescriptor(),
                )
            val unchangedDesc = MethodDescriptor.of(TypeDescriptor.String, TypeDescriptor.Int)
            unchangedDesc.remap(mapper) shouldBe unchangedDesc
            MethodDescriptor
                .of(
                    oldFoo.toTypeDescriptor(),
                    TypeDescriptor.Int,
                    oldBar.toTypeDescriptor(),
                ).remap(mapper) shouldBe methodDesc

            val fieldRef = FieldRef(oldFoo, "bar", oldBar.toTypeDescriptor())
            fieldRef.remap(mapper) shouldBe FieldRef(newFoo, "bar", newBar.toTypeDescriptor())
            val unchangedField = FieldRef(InternalName.String, "x", TypeDescriptor.Int)
            unchangedField.remap(mapper) shouldBeSameInstanceAs unchangedField

            val methodRef =
                MethodRef(
                    oldFoo,
                    "convert",
                    MethodDescriptor.of(oldBar.toTypeDescriptor(), oldFoo.toTypeDescriptor()),
                    isInterface = true,
                )
            methodRef.remap(mapper) shouldBe
                MethodRef(
                    newFoo,
                    "convert",
                    MethodDescriptor.of(newBar.toTypeDescriptor(), newFoo.toTypeDescriptor()),
                    isInterface = true,
                )
        }

        test("ASM Type, Handle, ConstantDynamic, and remapConstant recursively rewrite nested descriptors") {
            Type.INT_TYPE.remap(mapper) shouldBeSameInstanceAs Type.INT_TYPE
            oldFoo.toAsmType().remap(mapper) shouldBe newFoo.toAsmType()
            Type.getType("[Lold/pkg/Bar;").remap(mapper) shouldBe Type.getType("[Lnew/pkg/Bar;")
            Type.getMethodType("(Lold/pkg/Foo;)Lold/pkg/Bar;").remap(mapper) shouldBe
                Type.getMethodType("(Lnew/pkg/Foo;)Lnew/pkg/Bar;")

            val fieldHandle = Handles.getField(oldFoo, "f", oldBar.toTypeDescriptor())
            fieldHandle.remap(mapper) shouldBe Handles.getField(newFoo, "f", newBar.toTypeDescriptor())

            val unchangedHandle = Handles.invokeStatic(InternalName.String, "valueOf", MethodDescriptor.of<String>())
            unchangedHandle.remap(mapper) shouldBeSameInstanceAs unchangedHandle

            val nestedCondy =
                constantDynamic(
                    name = "inner",
                    type = oldBar.toTypeDescriptor(),
                    bootstrapMethod =
                        Handles.invokeStatic(
                            oldFoo,
                            "innerBsm",
                            MethodDescriptor.of(oldBar.toTypeDescriptor(), TypeDescriptor.Object),
                        ),
                    oldFoo,
                    42,
                )
            val outerCondy =
                constantDynamic(
                    name = "outer",
                    type = oldFoo.toTypeDescriptor(),
                    bootstrapMethod =
                        Handles.invokeStatic(
                            oldFoo,
                            "outerBsm",
                            MethodDescriptor.of(oldFoo.toTypeDescriptor(), oldBar.toTypeDescriptor()),
                        ),
                    nestedCondy,
                    "tag",
                )

            val remappedOuter = outerCondy.remap(mapper)
            remappedOuter.descriptor shouldBe newFoo.toTypeDescriptor().value
            remappedOuter.bootstrapMethod.owner shouldBe newFoo.value
            val remappedInner = remappedOuter.getBootstrapMethodArgument(0) as org.objectweb.asm.ConstantDynamic
            remappedInner.descriptor shouldBe newBar.toTypeDescriptor().value
            remappedInner.bootstrapMethod.owner shouldBe newFoo.value
            remappedInner.getBootstrapMethodArgument(0) shouldBe newFoo.toAsmType()
            remappedInner.getBootstrapMethodArgument(1) shouldBe 42
            remappedOuter.getBootstrapMethodArgument(1) shouldBe "tag"

            remapConstant("plain", mapper) shouldBe "plain"
            remapConstant(oldFoo, mapper) shouldBe newFoo
            remapConstant(oldBar.toTypeDescriptor(), mapper) shouldBe newBar.toTypeDescriptor()
            remapConstant(outerCondy, mapper) shouldBe remappedOuter
        }
    })
