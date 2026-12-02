package dev.gateguardian.opkode.core

import dev.gateguardian.opkode.core.access.ClassAccess
import dev.gateguardian.opkode.core.access.MethodAccess
import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import dev.gateguardian.opkode.core.descriptor.TypeDescriptor
import dev.gateguardian.opkode.core.emit.construct
import dev.gateguardian.opkode.core.emit.emit
import dev.gateguardian.opkode.core.hierarchy.ClassHeader
import dev.gateguardian.opkode.core.hierarchy.ClassHierarchyResolver
import dev.gateguardian.opkode.core.hierarchy.HierarchyClassWriter
import dev.gateguardian.opkode.core.hierarchy.UnresolvedClassException
import dev.gateguardian.opkode.core.hierarchy.allInterfaces
import dev.gateguardian.opkode.core.hierarchy.cached
import dev.gateguardian.opkode.core.hierarchy.commonSuperClass
import dev.gateguardian.opkode.core.hierarchy.isAssignableFrom
import dev.gateguardian.opkode.core.hierarchy.plus
import dev.gateguardian.opkode.core.hierarchy.superClassChain
import dev.gateguardian.opkode.core.hierarchy.superTypes
import dev.gateguardian.opkode.test.BytecodeVerifier
import dev.gateguardian.opkode.test.InMemoryClassLoader
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import java.io.ByteArrayInputStream

class HierarchyResolverSpec :
    FunSpec({
        test("resolves in-memory unloaded hierarchy without Class.forName and queries chains") {
            val iface = InternalName("example/Iface")
            val subIface = InternalName("example/SubIface")
            val base = InternalName("example/Base")
            val subA = InternalName("example/SubA")
            val subB = InternalName("example/SubB")

            val ifaceBytes = generateEmptyType(iface, ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract)
            val subIfaceBytes =
                generateEmptyType(
                    subIface,
                    ClassAccess.Public + ClassAccess.Interface + ClassAccess.Abstract,
                    interfaces = listOf(iface),
                )
            val baseBytes =
                generateEmptyType(base, ClassAccess.Public + ClassAccess.Abstract, interfaces = listOf(subIface))
            val subABytes = generateEmptyType(subA, ClassAccess.Public + ClassAccess.Super, superName = base)
            val subBBytes = generateEmptyType(subB, ClassAccess.Public + ClassAccess.Super, superName = base)

            val resolver =
                (
                    ClassHierarchyResolver.fromBytes(
                        listOf(ifaceBytes, subIfaceBytes, baseBytes, subABytes, subBBytes),
                    ) +
                        ClassHierarchyResolver.ofClassLoader()
                ).cached()

            resolver[subA]?.name shouldBe subA
            resolver.isAssignableFrom(iface, subA).shouldBeTrue()
            resolver.isAssignableFrom(base, subB).shouldBeTrue()
            resolver.isAssignableFrom(subA, subB).shouldBeFalse()
            resolver.commonSuperClass(subA, subB) shouldBe base
            resolver.commonSuperClass(subA, iface) shouldBe iface

            resolver.superClassChain(subA).shouldContainExactly(base, InternalName.Object)
            resolver.superClassChain(InternalName.Object) shouldBe emptyList()
            resolver.allInterfaces(subA).shouldContainExactlyInAnyOrder(subIface, iface)
            resolver.superTypes(subA).shouldContainExactlyInAnyOrder(base, InternalName.Object, subIface, iface)
        }

        test("fromBytes(Map) parses lazily and ofBytes / ofStream work on demand") {
            val validName = InternalName("example/LazyOk")
            val brokenName = InternalName("example/BrokenUnrequested")
            val validBytes = generateEmptyType(validName, ClassAccess.Public + ClassAccess.Super)

            // Malformed class bytes for an unrequested class must NOT fail construction
            val lazyMapResolver =
                ClassHierarchyResolver.fromBytes(
                    mapOf(
                        validName to validBytes,
                        brokenName to byteArrayOf(1, 2, 3),
                    ),
                )
            lazyMapResolver[validName]?.name shouldBe validName
            lazyMapResolver[InternalName("example/Absent")].shouldBeNull()

            val bytesResolver =
                ClassHierarchyResolver.ofBytes { name ->
                    if (name == validName) validBytes else null
                }
            bytesResolver[validName]?.name shouldBe validName
            bytesResolver[brokenName].shouldBeNull()

            var closed = false
            val streamResolver =
                ClassHierarchyResolver.ofStream { name ->
                    if (name == validName) {
                        object : ByteArrayInputStream(validBytes) {
                            override fun close() {
                                closed = true
                                super.close()
                            }
                        }
                    } else {
                        null
                    }
                }
            streamResolver[validName]?.name shouldBe validName
            closed.shouldBeTrue()
        }

        test("supports covariant reference arrays, primitive arrays, Cloneable, and Serializable") {
            val resolver = ClassHierarchyResolver.ofClassLoader().cached()

            val intArray = InternalName("[I")
            val longArray = InternalName("[J")
            val intObjArray = InternalName("[Ljava/lang/Integer;")
            val longObjArray = InternalName("[Ljava/lang/Long;")
            val numObjArray = InternalName("[Ljava/lang/Number;")
            val objArray = InternalName("[Ljava/lang/Object;")
            val obj2dArray = InternalName("[[Ljava/lang/Object;")
            val str2dArray = InternalName("[[Ljava/lang/String;")
            val int2dArray = InternalName("[[I")

            resolver.isAssignableFrom(InternalName.Cloneable, intArray).shouldBeTrue()
            resolver.isAssignableFrom(InternalName.Serializable, intArray).shouldBeTrue()
            resolver.isAssignableFrom(numObjArray, intObjArray).shouldBeTrue()
            resolver.isAssignableFrom(objArray, int2dArray).shouldBeTrue()
            resolver.isAssignableFrom(obj2dArray, int2dArray).shouldBeFalse()
            resolver.isAssignableFrom(obj2dArray, str2dArray).shouldBeTrue()

            resolver.commonSuperClass(intObjArray, longObjArray) shouldBe numObjArray
            resolver.commonSuperClass(intArray, longArray) shouldBe InternalName.Object
            resolver.commonSuperClass(intArray, InternalName.Serializable) shouldBe InternalName.Serializable
        }

        test("strict vs lenient mode on unresolved classes") {
            val resolver = ClassHierarchyResolver.ofClassLoader()
            val missing = InternalName("does/not/Exist")

            shouldThrow<UnresolvedClassException> {
                resolver.commonSuperClass(missing, InternalName.String, lenient = false)
            }
            resolver.commonSuperClass(missing, InternalName.String, lenient = true) shouldBe InternalName.Object
        }

        test("HierarchyClassWriter computes stack frames across branches using in-memory headers") {
            val base = InternalName("dev/gateguardian/opkode/core/h/Animal")
            val dog = InternalName("dev/gateguardian/opkode/core/h/Dog")
            val cat = InternalName("dev/gateguardian/opkode/core/h/Cat")
            val caller = InternalName("dev/gateguardian/opkode/core/h/Caller")

            val baseBytes = generateAnimalBase(base)
            val dogBytes = generateAnimalSub(dog, base, "woof")
            val catBytes = generateAnimalSub(cat, base, "meow")

            val resolver =
                (
                    ClassHierarchyResolver.fromHeaders(
                        ClassHeader.fromBytes(baseBytes),
                        ClassHeader.fromBytes(dogBytes),
                        ClassHeader.fromBytes(catBytes),
                    ) + ClassHierarchyResolver.ofClassLoader()
                ).cached()

            val cw = HierarchyClassWriter(ClassWriter.COMPUTE_FRAMES, resolver)
            cw.visit(
                Opcodes.V1_8,
                Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER,
                caller.value,
                null,
                "java/lang/Object",
                null,
            )
            val mv =
                cw.visitMethod(
                    (MethodAccess.Public + MethodAccess.Static).raw,
                    "speak",
                    "(Z)Ljava/lang/String;",
                    null,
                    null,
                )
            mv.visitCode()
            val elseLabel = Label()
            val joinLabel = Label()
            mv.emit {
                load(0, TypeDescriptor.Boolean)
                mv.visitJumpInsn(Opcodes.IFEQ, elseLabel)
                construct(dog)
                mv.visitJumpInsn(Opcodes.GOTO, joinLabel)
                mv.visitLabel(elseLabel)
                construct(cat)
                mv.visitLabel(joinLabel)
                invokeVirtual(base, "sound", MethodDescriptor.of(TypeDescriptor.String))
                returnValue(TypeDescriptor.String)
            }
            mv.visitMaxs(0, 0)
            mv.visitEnd()
            cw.visitEnd()
            val callerBytes = cw.toByteArray()

            val verifiedCaller = BytecodeVerifier.verifyBytecode(callerBytes, resolver = resolver)
            val loader = InMemoryClassLoader()
            val loaded = loader.loadAll(baseBytes, dogBytes, catBytes, verifiedCaller)

            val callerClass = loaded.getValue(caller.binaryName)
            val speak = callerClass.getMethod("speak", Boolean::class.javaPrimitiveType)
            speak.invoke(null, true) shouldBe "woof"
            speak.invoke(null, false) shouldBe "meow"
        }

        test("strict mode skips interface graph for class targets and caches negative lookups") {
            val base = InternalName("dev/gateguardian/opkode/core/h/StrictAnimal")
            val dog = InternalName("dev/gateguardian/opkode/core/h/StrictDog")
            val cat = InternalName("dev/gateguardian/opkode/core/h/StrictCat")
            val missingOptionalIface = InternalName("dev/gateguardian/opkode/core/h/OptionalMissing")

            val baseBytes = generateEmptyType(base, ClassAccess.Public + ClassAccess.Abstract)
            val dogBytes = generateEmptyType(dog, ClassAccess.Public + ClassAccess.Super, superName = base)
            val catBytes =
                generateEmptyType(
                    cat,
                    ClassAccess.Public + ClassAccess.Super,
                    superName = base,
                    interfaces = listOf(missingOptionalIface),
                )

            var lookupCalls = 0
            val headers =
                mapOf(
                    base to ClassHeader.fromBytes(baseBytes),
                    dog to ClassHeader.fromBytes(dogBytes),
                    cat to ClassHeader.fromBytes(catBytes),
                )
            val baseResolver =
                ClassHierarchyResolver { name ->
                    lookupCalls++
                    headers[name]
                } + ClassHierarchyResolver.ofClassLoader()
            val resolver = baseResolver.cached()

            resolver.isAssignableFrom(base, cat, lenient = false).shouldBeTrue()
            resolver.isAssignableFrom(missingOptionalIface, cat, lenient = false).shouldBeTrue()
            resolver.isAssignableFrom(cat, dog, lenient = false).shouldBeFalse()
            resolver.commonSuperClass(dog, cat, lenient = false) shouldBe base

            val beforeMissing = lookupCalls
            resolver.resolve(missingOptionalIface) shouldBe null
            lookupCalls shouldBe beforeMissing

            val uncachedMissing = InternalName("dev/gateguardian/opkode/core/h/NeverSeenMissing")
            resolver.resolve(uncachedMissing) shouldBe null
            resolver.resolve(uncachedMissing) shouldBe null
            lookupCalls shouldBe beforeMissing + 1
        }
    })

private fun generateEmptyType(
    name: InternalName,
    access: ClassAccess,
    superName: InternalName = InternalName.Object,
    interfaces: List<InternalName> = emptyList(),
): ByteArray {
    val cw = ClassWriter(0)
    cw.visit(
        Opcodes.V1_8,
        access.raw,
        name.value,
        null,
        superName.value,
        interfaces.map { it.value }.toTypedArray(),
    )
    cw.visitEnd()
    return cw.toByteArray()
}

private fun generateAnimalBase(name: InternalName): ByteArray {
    val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
    cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_ABSTRACT, name.value, null, "java/lang/Object", null)
    val ctor = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
    ctor.visitCode()
    ctor.emit {
        load(0, name.toTypeDescriptor())
        invokeSpecial(InternalName.Object, "<init>", MethodDescriptor.VoidNoArgs)
        returnVoid()
    }
    ctor.visitMaxs(0, 0)
    ctor.visitEnd()

    val sound = cw.visitMethod(Opcodes.ACC_PUBLIC or Opcodes.ACC_ABSTRACT, "sound", "()Ljava/lang/String;", null, null)
    sound.visitEnd()
    cw.visitEnd()
    return cw.toByteArray()
}

private fun generateAnimalSub(
    name: InternalName,
    superName: InternalName,
    soundText: String,
): ByteArray {
    val cw = ClassWriter(ClassWriter.COMPUTE_FRAMES)
    cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER, name.value, null, superName.value, null)
    val ctor = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null)
    ctor.visitCode()
    ctor.emit {
        load(0, name.toTypeDescriptor())
        invokeSpecial(superName, "<init>", MethodDescriptor.VoidNoArgs)
        returnVoid()
    }
    ctor.visitMaxs(0, 0)
    ctor.visitEnd()

    val sound = cw.visitMethod(Opcodes.ACC_PUBLIC, "sound", "()Ljava/lang/String;", null, null)
    sound.visitCode()
    sound.emit {
        push(soundText)
        returnValue(TypeDescriptor.String)
    }
    sound.visitMaxs(0, 0)
    sound.visitEnd()
    cw.visitEnd()
    return cw.toByteArray()
}
