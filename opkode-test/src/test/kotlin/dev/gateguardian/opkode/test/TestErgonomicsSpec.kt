package dev.gateguardian.opkode.test

import dev.gateguardian.opkode.buildClass
import dev.gateguardian.opkode.emitClass
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.internalName
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.tree.ClassNode
import java.util.function.Supplier

class TestErgonomicsSpec :
    FunSpec({
        test("ByteArray/ClassNode verifyBytecode extensions and InMemoryClassLoader reified helpers") {
            val supplierName = InternalName("dev/gateguardian/opkode/test/ergonomics/GreetingSupplier")
            val bytes =
                emitClass(
                    supplierName,
                    interfaces = listOf(Supplier::class.internalName),
                ) {
                    defaultConstructor()
                    method("get", MethodDescriptor.of<Any>()) {
                        push("hello-opkode")
                        returnValue(TypeDescriptor.Object)
                    }
                }.verifyBytecode()

            val loader = InMemoryClassLoader()
            val supplier = loader.defineAndInstantiate<Supplier<*>>(bytes)
            supplier.get() shouldBe "hello-opkode"
            loader[supplierName] shouldBe supplier::class.java
            loader.loadAs<Supplier<*>>(supplierName) shouldBe supplier::class.java

            val legacyNode =
                ClassNode().apply {
                    buildClass(
                        InternalName("dev/gateguardian/opkode/test/ergonomics/NodeClass"),
                        access = ClassAccess.Public + ClassAccess.Super,
                        version = ClassVersion.Java5,
                    ) {
                        defaultConstructor()
                        method("noop", MethodDescriptor.VoidNoArgs) {
                            returnVoid()
                        }
                    }
                }
            legacyNode.verifyBytecode(computeFrames = false).verifyLegacyBytecode()
        }
    })
