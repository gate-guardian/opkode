package dev.gateguardian.opkode.util

import dev.gateguardian.opkode.emitClass
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.ClassVersion
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.model.internalName
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.function.Supplier
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.tree.ClassNode

class UtilErgonomicsSpec :
    FunSpec({
        test("ByteArray/ClassNode verify extensions and InMemoryClassLoader reified helpers") {
            val supplierName = InternalName("dev/gateguardian/opkode/test/ergonomics/GreetingSupplier")
            val bytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES)
                    .apply {
                        emitClass(
                            supplierName,
                            interfaces = listOf(Supplier::class.internalName),
                        ) {
                            defaultConstructor()
                            method("get", MethodDescriptor.of<Any>()) {
                                push("hello-opkode")
                                returnValue(TypeDescriptor.Object)
                            }
                        }
                    }
                    .toByteArray()
                    .verify()

            val loader = InMemoryClassLoader()
            val supplier = loader.defineAndInstantiate<Supplier<*>>(bytes)
            supplier.get() shouldBe "hello-opkode"
            loader[supplierName] shouldBe supplier::class.java
            loader.loadAs<Supplier<*>>(supplierName) shouldBe supplier::class.java

            val legacyNode =
                ClassNode().apply {
                    emitClass(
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
            legacyNode.verify(VerificationOptions.Legacy)
        }
    })
