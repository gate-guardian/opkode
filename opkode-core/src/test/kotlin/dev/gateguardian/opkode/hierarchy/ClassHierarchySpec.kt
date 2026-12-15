package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.buildClass
import dev.gateguardian.opkode.classpath.ClassFileSource
import dev.gateguardian.opkode.construct
import dev.gateguardian.opkode.emit
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import dev.gateguardian.opkode.testfixtures.InMemoryClassLoader
import dev.gateguardian.opkode.util.BytecodeVerifier
import dev.gateguardian.opkode.util.VerificationOptions
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import java.io.ByteArrayInputStream
import java.io.Serializable
import java.lang.annotation.Retention
import java.lang.annotation.RetentionPolicy
import java.util.concurrent.atomic.AtomicInteger

private class PrivateNestedHelper

private object ClinitSentinel {
    @JvmField
    var initialized: Boolean = false
}

class ClassHierarchySpec :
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

            val hierarchy =
                (
                    ClassHierarchyResolver.ofBytes(ifaceBytes, subIfaceBytes, baseBytes, subABytes, subBBytes) +
                        ClassHierarchyResolver.Default
                ).cached().toHierarchy()

            hierarchy[subA]?.name shouldBe subA
            hierarchy.resolveOrThrow(subA).name shouldBe subA
            hierarchy.isSubTypeOf(subA, iface).shouldBeTrue()
            hierarchy.isSubTypeOf(subB, base).shouldBeTrue()
            hierarchy.isSubTypeOf(subB, subA).shouldBeFalse()
            hierarchy.commonSuperClass(subA, subB) shouldBe base
            hierarchy.commonSuperClass(subA, iface) shouldBe iface

            hierarchy.superClassChain(subA).shouldContainExactly(base, InternalName.Object)
            hierarchy.superClassChain(InternalName.Object) shouldBe emptyList()
            hierarchy.allInterfaces(subA).shouldContainExactlyInAnyOrder(subIface, iface)
            hierarchy.superTypes(subA).shouldContainExactlyInAnyOrder(base, InternalName.Object, subIface, iface)
        }

        test(
            "ClassInfo defaults, ofReader, of(Class<*>), of<T>(), ofClass, and ofInterface " +
                "handle classes, interfaces, enums, annotations, and nested classes",
        ) {
            val defaultInfo = ClassInfo(InternalName("example/Plain"))
            defaultInfo.access shouldBe (ClassAccess.Public + ClassAccess.Super)
            defaultInfo.superName shouldBe InternalName.Object
            defaultInfo.interfaces shouldBe emptyList()

            val lightClass =
                ClassInfo.ofClass(
                    InternalName("example/LightSub"),
                    superName = InternalName("example/LightBase"),
                )
            lightClass.isInterface.shouldBeFalse()
            lightClass.superName shouldBe InternalName("example/LightBase")

            val lightIface = ClassInfo.ofInterface(InternalName("example/LightIface"), listOf(InternalName.Cloneable))
            lightIface.isInterface.shouldBeTrue()
            lightIface.isAbstract.shouldBeTrue()
            lightIface.superName shouldBe InternalName.Object
            lightIface.interfaces.shouldContainExactly(InternalName.Cloneable)

            val readerInfo =
                ClassInfo.ofReader(
                    ClassReader(generateEmptyType(InternalName("example/Read"), ClassAccess.Public)),
                )
            readerInfo.name shouldBe InternalName("example/Read")

            val objectInfo = ClassInfo.of<Any>()
            objectInfo.name shouldBe InternalName.Object
            objectInfo.superName.shouldBeNull()

            val stringInfo = ClassInfo.of<String>()
            stringInfo.isFinal.shouldBeTrue()
            stringInfo.isInterface.shouldBeFalse()
            stringInfo.isAbstract.shouldBeFalse()

            val listInfo = ClassInfo.of<List<*>>()
            listInfo.isInterface.shouldBeTrue()
            listInfo.isAbstract.shouldBeTrue()
            listInfo.superName shouldBe InternalName.Object
            val abstractListInfo = ClassInfo.of<AbstractList<*>>()
            abstractListInfo.isAbstract.shouldBeTrue()
            abstractListInfo.isInterface.shouldBeFalse()
            val arrayListInfo = ClassInfo.of<ArrayList<*>>()
            arrayListInfo.interfaces shouldContain InternalName.of<List<*>>()

            val enumInfo = ClassInfo.of<RetentionPolicy>()
            enumInfo.isEnum.shouldBeTrue()
            enumInfo.access.isEnum.shouldBeTrue()
            enumInfo.superName shouldBe InternalName.Enum

            val annInfo = ClassInfo.of<Retention>()
            annInfo.isInterface.shouldBeTrue()
            annInfo.isAnnotation.shouldBeTrue()
            annInfo.access.isAnnotation.shouldBeTrue()
            annInfo.superName shouldBe InternalName.Object
            annInfo.interfaces shouldContain InternalName.Annotation

            val nestedInfo = ClassInfo.of<PrivateNestedHelper>()
            (nestedInfo.access.raw and (Opcodes.ACC_PRIVATE or Opcodes.ACC_PROTECTED or Opcodes.ACC_STATIC)) shouldBe 0
            nestedInfo.access.isSuper.shouldBeTrue()

            shouldThrow<IllegalArgumentException> {
                ClassInfo.of(Int::class.javaPrimitiveType!!)
            }
            shouldThrow<IllegalArgumentException> {
                ClassInfo.of(IntArray::class.java)
            }
        }

        test("ClassHierarchyResolver factories, declarative of(interfaces, superClasses), and caches") {
            val validName = InternalName("example/LazyOk")
            val brokenName = InternalName("example/BrokenUnrequested")
            val validBytes = generateEmptyType(validName, ClassAccess.Public + ClassAccess.Super)
            val validInfo = ClassInfo.ofBytes(validBytes)

            ClassHierarchyResolver.Empty[validName].shouldBeNull()
            ClassHierarchyResolver.Empty.cached() shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.Empty.cached(4) shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.Empty.cached { _, _ -> null } shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            (ClassHierarchyResolver.Empty + ClassHierarchyResolver.Default) shouldBeSameInstanceAs
                ClassHierarchyResolver.Default
            (ClassHierarchyResolver.Default + ClassHierarchyResolver.Empty) shouldBeSameInstanceAs
                ClassHierarchyResolver.Default
            ClassHierarchyResolver.of(emptyList()) shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.of() shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.of(emptyMap()) shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.of(emptyList(), emptyMap()) shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.ofBytes(emptyList()) shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.ofBytes() shouldBeSameInstanceAs ClassHierarchyResolver.Empty
            ClassHierarchyResolver.ofBytes(emptyMap()) shouldBeSameInstanceAs ClassHierarchyResolver.Empty

            ClassHierarchy.of(ClassHierarchyResolver.Empty) shouldBeSameInstanceAs ClassHierarchy.Empty
            ClassHierarchy.of(ClassFileSource.Empty) shouldBeSameInstanceAs ClassHierarchy.Empty
            (ClassHierarchy.Empty + ClassHierarchy.Default) shouldBeSameInstanceAs ClassHierarchy.Default
            (ClassHierarchy.Default + ClassHierarchy.Empty) shouldBeSameInstanceAs ClassHierarchy.Default

            val cachedDefault = ClassHierarchyResolver.Default.cached()
            cachedDefault shouldBeSameInstanceAs ClassHierarchyResolver.Default

            val single = ClassHierarchyResolver.of(validInfo)
            single.resolve<ClassHierarchySpec>()
            single[validName] shouldBe validInfo
            single[brokenName].shouldBeNull()

            val fromSingleMap = ClassHierarchyResolver.of(mapOf(validName to validInfo))
            fromSingleMap[validName] shouldBe validInfo
            fromSingleMap[InternalName("[I")].shouldBeNull()

            val secondName = InternalName("example/SecondOk")
            val secondInfo = ClassInfo(secondName)
            val fromMultiMap = ClassHierarchyResolver.of(mapOf(validName to validInfo, secondName to secondInfo))
            fromMultiMap[validName] shouldBe validInfo
            fromMultiMap[secondName] shouldBe secondInfo
            fromMultiMap[InternalName("[I")].shouldBeNull()

            shouldThrow<IllegalArgumentException> {
                ClassHierarchyResolver.of(mapOf(secondName to validInfo))
            }
            shouldThrow<IllegalArgumentException> {
                ClassHierarchyResolver.of(mapOf(InternalName("[I") to validInfo))
            }

            // Declarative Class-File API style of(interfaces, superClasses)
            val ifaceA = InternalName("example/DeclIface")
            val baseA = InternalName("example/DeclBase")
            val subA = InternalName("example/DeclSub")
            val declHierarchy =
                (
                    ClassHierarchyResolver.of(
                        interfaces = listOf(ifaceA),
                        superClasses = mapOf(baseA to InternalName.Object, subA to baseA),
                    ) + ClassHierarchyResolver.Default
                ).toHierarchy()
            declHierarchy[ifaceA]?.isInterface shouldBe true
            declHierarchy.isSubTypeOf(subA, baseA).shouldBeTrue()
            declHierarchy.superClassChain(subA).shouldContainExactly(baseA, InternalName.Object)
            shouldThrow<IllegalArgumentException> {
                ClassHierarchyResolver.of(
                    interfaces = listOf(ifaceA),
                    superClasses = mapOf(ifaceA to InternalName.Object),
                )
            }

            // Bounded LRU cache evicts least recently used entry while preserving hot entries
            val loads = AtomicInteger()
            val c1 = InternalName("example/Lru1")
            val c2 = InternalName("example/Lru2")
            val c3 = InternalName("example/Lru3")
            val lruResolver =
                ClassHierarchyResolver { name ->
                    loads.incrementAndGet()
                    ClassInfo.ofClass(name)
                }.cached(maxEntries = 2)
            lruResolver[c1]
            lruResolver[c2]
            lruResolver[c1] // touch c1 so c2 becomes LRU
            lruResolver[c3] // evicts c2
            loads.get() shouldBe 3
            lruResolver[c1] // hit
            lruResolver[c3] // hit
            loads.get() shouldBe 3
            lruResolver[c2] // miss -> reloaded
            loads.get() shouldBe 4

            shouldThrow<IllegalArgumentException> { HierarchyCache.lru(0) }

            // Malformed class bytes for an unrequested class must NOT fail construction
            val lazyMapResolver =
                ClassHierarchyResolver.ofBytes(
                    mapOf(
                        validName to validBytes,
                        brokenName to byteArrayOf(1, 2, 3),
                    ),
                )
            lazyMapResolver[validName]?.name shouldBe validName
            lazyMapResolver[InternalName("example/Absent")].shouldBeNull()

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

        test("fun-interface resolver adapts Class.forName for dynamically defined classes without <clinit>") {
            val sentinelName = InternalName.of<ClinitSentinel>()
            val dynBase = InternalName("example/dyn/DynBase")
            val dynSub = InternalName("example/dyn/DynSub")

            val dynBaseBytes = generateEmptyType(dynBase, ClassAccess.Public + ClassAccess.Super)
            val dynSubBytes =
                ClassWriter(ClassWriter.COMPUTE_FRAMES).run {
                    buildClass(dynSub, superName = dynBase) {
                        defaultConstructor()
                        clinit {
                            push(true)
                            putStatic(sentinelName, "initialized", TypeDescriptor.Boolean)
                            returnVoid()
                        }
                    }
                    toByteArray()
                }

            val loader = InMemoryClassLoader()
            loader.loadAll(dynBaseBytes, dynSubBytes)

            // Resource-based resolver cannot see InMemoryClassLoader dynamically defined classes
            ClassHierarchyResolver.ofClassLoader(loader)[dynSub].shouldBeNull()

            // Hand-written replacement for the removed reflective ofClassLoading resolver.
            val classLoadingResolver =
                ClassHierarchyResolver { name ->
                    if (name.isArray) {
                        null
                    } else {
                        try {
                            val loaded = Class.forName(name.binaryName, false, loader)
                            if (loaded.isPrimitive || loaded.isArray) null else ClassInfo.of(loaded)
                        } catch (_: ClassNotFoundException) {
                            null
                        }
                    }
                }
            val classLoadingHierarchy = (classLoadingResolver + ClassHierarchyResolver.Default).toHierarchy()
            classLoadingHierarchy[dynSub]?.superName shouldBe dynBase
            classLoadingHierarchy.isSubTypeOf(dynSub, dynBase).shouldBeTrue()
            ClinitSentinel.initialized.shouldBeFalse()
        }

        test("supports covariant reference arrays, primitive arrays, Cloneable, Serializable, and reified queries") {
            val hierarchy = ClassHierarchy.Default

            val intArray = InternalName("[I")
            val longArray = InternalName("[J")
            val intObjArray = InternalName("[Ljava/lang/Integer;")
            val longObjArray = InternalName("[Ljava/lang/Long;")
            val numObjArray = InternalName("[Ljava/lang/Number;")
            val objArray = InternalName("[Ljava/lang/Object;")
            val obj2dArray = InternalName("[[Ljava/lang/Object;")
            val str2dArray = InternalName("[[Ljava/lang/String;")
            val int2dArray = InternalName("[[I")

            val cloneableName = InternalName.Cloneable
            val serializableName = InternalName.Serializable
            cloneableName shouldBe InternalName.of<Cloneable>()
            serializableName shouldBe InternalName.of<Serializable>()

            ClassHierarchy.Empty.allInterfaces(intArray).shouldContainExactlyInAnyOrder(cloneableName, serializableName)

            hierarchy.isSubTypeOf(intArray, cloneableName).shouldBeTrue()
            hierarchy.isSubTypeOf(intArray, serializableName).shouldBeTrue()
            hierarchy.isSubTypeOf(intObjArray, numObjArray).shouldBeTrue()
            hierarchy.isSubTypeOf(int2dArray, objArray).shouldBeTrue()
            hierarchy.isSubTypeOf(int2dArray, obj2dArray).shouldBeFalse()
            hierarchy.isSubTypeOf(str2dArray, obj2dArray).shouldBeTrue()

            hierarchy.isSubTypeOf<ArrayList<*>, List<*>>().shouldBeTrue()
            hierarchy.isSubTypeOf<String, Integer>().shouldBeFalse()
            hierarchy.commonSuperClass<Integer, Double>() shouldBe InternalName.of<Number>()
            hierarchy.resolveOrThrow<String>().name shouldBe InternalName.String

            hierarchy.commonSuperClass(intObjArray, longObjArray) shouldBe numObjArray
            hierarchy.commonSuperClass(intArray, longArray) shouldBe InternalName.Object
            hierarchy.commonSuperClass(intArray, serializableName) shouldBe serializableName
        }

        test("HierarchyClassWriter computes stack frames across branches using in-memory ClassInfos") {
            val base = InternalName("dev/gateguardian/opkode/h/Animal")
            val dog = InternalName("dev/gateguardian/opkode/h/Dog")
            val cat = InternalName("dev/gateguardian/opkode/h/Cat")
            val caller = InternalName("dev/gateguardian/opkode/h/Caller")

            val baseBytes = generateAnimalBase(base)
            val dogBytes = generateAnimalSub(dog, base, "woof")
            val catBytes = generateAnimalSub(cat, base, "meow")

            val hierarchy =
                (
                    ClassHierarchyResolver.of(
                        ClassInfo.ofBytes(baseBytes),
                        ClassInfo.ofBytes(dogBytes),
                        ClassInfo.ofBytes(catBytes),
                    ) + ClassHierarchyResolver.Default
                ).cached().toHierarchy()

            val cw = HierarchyClassWriter(hierarchy)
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

            val verifiedCaller =
                BytecodeVerifier.verify(callerBytes, VerificationOptions(hierarchy = hierarchy))
            val loader = InMemoryClassLoader()
            val loaded = loader.loadAll(baseBytes, dogBytes, catBytes, verifiedCaller)

            val callerClass = loaded.getValue(caller.binaryName)
            val speak = callerClass.getMethod("speak", Boolean::class.javaPrimitiveType)
            speak.invoke(null, true) shouldBe "woof"
            speak.invoke(null, false) shouldBe "meow"
        }

        test("strict mode skips interface graph for class targets and caches negative lookups") {
            val base = InternalName("dev/gateguardian/opkode/h/StrictAnimal")
            val dog = InternalName("dev/gateguardian/opkode/h/StrictDog")
            val cat = InternalName("dev/gateguardian/opkode/h/StrictCat")
            val missingOptionalIface = InternalName("dev/gateguardian/opkode/h/OptionalMissing")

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
            val infos =
                mapOf(
                    base to ClassInfo.ofBytes(baseBytes),
                    dog to ClassInfo.ofBytes(dogBytes),
                    cat to ClassInfo.ofBytes(catBytes),
                )
            val baseResolver =
                ClassHierarchyResolver { name ->
                    lookupCalls++
                    infos[name]
                } + ClassHierarchyResolver.Default
            val hierarchy = baseResolver.cached().toHierarchy()

            hierarchy.isSubTypeOf(cat, base).shouldBeTrue()
            hierarchy.isSubTypeOf(cat, missingOptionalIface).shouldBeTrue()
            hierarchy.isSubTypeOf(dog, cat).shouldBeFalse()
            hierarchy.commonSuperClass(dog, cat) shouldBe base

            val beforeMissing = lookupCalls
            hierarchy.resolve(missingOptionalIface).shouldBeNull()
            lookupCalls shouldBe beforeMissing

            val uncachedMissing = InternalName("dev/gateguardian/opkode/h/NeverSeenMissing")
            hierarchy.resolve(uncachedMissing).shouldBeNull()
            hierarchy.resolve(uncachedMissing).shouldBeNull()
            lookupCalls shouldBe beforeMissing + 1
        }

        test("ClassInfo.copy, withSelf, map, and multi-way + compose cleanly") {
            val recName = InternalName("example/MyRecord")
            val hiddenName = InternalName("example/Hidden")
            val selfName = InternalName("example/SelfOnly")
            val recInfo =
                ClassInfo(
                    name = recName,
                    access = ClassAccess.Public + ClassAccess.Final + ClassAccess.Record,
                    superName = InternalName.Record,
                    interfaces = listOf(InternalName.of<Serializable>()),
                )
            val hiddenInfo = ClassInfo(name = hiddenName)
            val selfInfo = ClassInfo(name = selfName)

            val copied = recInfo.copy(superName = InternalName.Object)
            copied.name shouldBe recName
            copied.superName shouldBe InternalName.Object
            copied.interfaces shouldContainExactly recInfo.interfaces

            val base = ClassHierarchyResolver.of(recInfo, hiddenInfo)
            val normalized =
                (
                    base.map { info ->
                        when (info.name) {
                            hiddenName -> {
                                null
                            }

                            else -> {
                                if (info.superName == InternalName.Record) {
                                    info.copy(superName = InternalName.Object)
                                } else {
                                    info
                                }
                            }
                        }
                    } + ClassHierarchyResolver.Default + ClassHierarchyResolver.Empty
                ).withSelf(selfInfo).cached().toHierarchy()

            normalized[selfName] shouldBe selfInfo
            normalized[recName]?.superName shouldBe InternalName.Object
            normalized[hiddenName].shouldBeNull()
            normalized.superClassChain(recName).shouldContainExactly(InternalName.Object)
            ClassHierarchy.Empty.withSelf(selfInfo)[selfName] shouldBe selfInfo

            val arrName = InternalName("[I")
            shouldThrow<IllegalArgumentException> {
                ClassInfo(arrName, ClassAccess.Public, InternalName.Object, emptyList())
            }
            shouldThrow<IllegalArgumentException> {
                ClassInfo(InternalName("example/Ok"), ClassAccess.Public, arrName, emptyList())
            }
            shouldThrow<IllegalArgumentException> {
                ClassInfo(InternalName("example/Ok"), ClassAccess.Public, InternalName.Object, listOf(arrName))
            }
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
