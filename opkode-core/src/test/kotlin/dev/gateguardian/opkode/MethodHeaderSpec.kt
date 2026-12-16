package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.lang.annotation.RetentionPolicy

class MethodHeaderSpec :
    FunSpec({
        val annName = InternalName("dev/gateguardian/opkode/dsl/test/HeaderMarker")
        val retentionName = InternalName("java/lang/annotation/Retention")

        fun markerAnnBytes(): ByteArray =
            BytecodeVerifier.verify(
                emitAnnotation(annName) {
                    annotation(retentionName) {
                        this["value"] = RetentionPolicy.RUNTIME
                    }
                    abstractMethod("tag", MethodDescriptor.of(TypeDescriptor.String)) {
                        defaultValue { value("default-tag") }
                    }
                },
            )

        test("annotations, parameter metadata, and attributes can be declared after instructions") {
            val lateName = InternalName("dev/gateguardian/opkode/dsl/test/LateHeaderOrder")
            val lateBytes =
                BytecodeVerifier.verify(
                    emitClass(lateName) {
                        method(
                            "late",
                            MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                            MethodAccess.Public + MethodAccess.Static,
                        ) {
                            loadParam(0)
                            returnValue(TypeDescriptor.Int)
                            annotation(annName) {
                                this["tag"] = "declared-after-code"
                            }
                            paramInfo("input")
                            paramAnnotation(0, annName)
                            attribute("com.example.Custom", byteArrayOf(1, 2, 3))
                        }
                    },
                )

            val loaded = InMemoryClassLoader().loadAll(markerAnnBytes(), lateBytes)

            @Suppress("UNCHECKED_CAST")
            val annClass = loaded.getValue(annName.binaryName) as Class<out Annotation>
            val method =
                loaded
                    .getValue(lateName.binaryName)
                    .getMethod("late", Int::class.javaPrimitiveType)

            val ann = method.getAnnotation(annClass).shouldNotBeNull()
            annClass.getMethod("tag").invoke(ann) shouldBe "declared-after-code"
            method.parameterAnnotations[0].any { annClass.isInstance(it) } shouldBe true
            method.parameters[0].name shouldBe "input"
        }

        test("header events declared before instructions keep working") {
            val earlyName = InternalName("dev/gateguardian/opkode/dsl/test/EarlyHeaderOrder")
            val earlyBytes =
                BytecodeVerifier.verify(
                    emitClass(earlyName) {
                        method(
                            "early",
                            MethodDescriptor.of(TypeDescriptor.Int, TypeDescriptor.Int),
                            MethodAccess.Public + MethodAccess.Static,
                        ) {
                            annotation(annName)
                            paramInfo("input")
                            loadParam(0)
                            returnValue(TypeDescriptor.Int)
                        }
                    },
                )

            val loaded = InMemoryClassLoader().loadAll(markerAnnBytes(), earlyBytes)

            @Suppress("UNCHECKED_CAST")
            val annClass = loaded.getValue(annName.binaryName) as Class<out Annotation>
            val method =
                loaded
                    .getValue(earlyName.binaryName)
                    .getMethod("early", Int::class.javaPrimitiveType)

            method.getAnnotation(annClass).shouldNotBeNull()
            method.parameters[0].name shouldBe "input"
        }
    })
