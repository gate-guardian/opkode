package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.buildClass
import dev.gateguardian.opkode.classpath.ClassFileSource
import dev.gateguardian.opkode.construct
import dev.gateguardian.opkode.emit
import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor
import dev.gateguardian.opkode.model.TypeDescriptor
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.objectweb.asm.ClassReader
import org.objectweb.asm.Label
import org.objectweb.asm.Opcodes
import java.io.IOException

class ClassHierarchyDiagnosticsSpec :
    FunSpec({
        test("strict vs lenient mode, resolutionChain diagnostics, and BadClassFileException handling") {
            val hierarchy = ClassHierarchyResolver.ofClassLoader().toHierarchy()
            val lenientHierarchy = hierarchy.lenient()
            val missing = InternalName("does/not/Exist")
            val brokenBase = InternalName("example/BrokenBase")
            val brokenChild = InternalName("example/BrokenChild")
            val brokenSibling = InternalName("example/BrokenSibling")
            val brokenIface = InternalName("example/BrokenIface")
            val partialHierarchy =
                ClassHierarchyResolver
                    .of(
                        ClassInfo(brokenBase, superName = missing, interfaces = listOf(brokenIface)),
                        ClassInfo(brokenChild, superName = brokenBase),
                        ClassInfo(brokenSibling, superName = InternalName.Object),
                    ).toHierarchy()

            hierarchy.isLenient.shouldBeFalse()
            lenientHierarchy.isLenient.shouldBeTrue()
            lenientHierarchy.lenient() shouldBeSameInstanceAs lenientHierarchy
            lenientHierarchy.strict().isLenient.shouldBeFalse()

            val directMissingEx =
                shouldThrow<UnresolvedClassException> {
                    hierarchy.resolveOrThrow(missing)
                }
            directMissingEx.resolutionChain shouldBe emptyList()
            shouldThrow<UnresolvedClassException> {
                lenientHierarchy.resolveOrThrow(missing)
            }
            shouldThrow<UnresolvedClassException> {
                hierarchy.commonSuperClass(missing, InternalName.String)
            }
            lenientHierarchy.commonSuperClass(missing, InternalName.String) shouldBe InternalName.Object

            val subTypeEx =
                shouldThrow<UnresolvedClassException> {
                    partialHierarchy.isSubTypeOf(brokenChild, InternalName.Cloneable)
                }
            subTypeEx.className shouldBe missing
            subTypeEx.resolutionChain.shouldContainExactly(brokenChild, brokenBase, missing)

            val chainEx =
                shouldThrow<UnresolvedClassException> {
                    partialHierarchy.superClassChain(brokenChild)
                }
            chainEx.className shouldBe missing
            chainEx.resolutionChain.shouldContainExactly(brokenChild, brokenBase, missing)

            val ifaceEx =
                shouldThrow<UnresolvedClassException> {
                    partialHierarchy.allInterfaces(brokenChild)
                }
            ifaceEx.className shouldBe missing
            ifaceEx.resolutionChain.shouldContainExactly(brokenChild, brokenBase, missing)

            val ifaceOnlyChild = InternalName("example/IfaceOnlyChild")
            val ifaceOnlyHierarchy =
                ClassHierarchyResolver
                    .of(ClassInfo(ifaceOnlyChild, superName = InternalName.Object, interfaces = listOf(brokenIface)))
                    .toHierarchy()
            val ifaceOnlyEx =
                shouldThrow<UnresolvedClassException> {
                    ifaceOnlyHierarchy.allInterfaces(ifaceOnlyChild)
                }
            ifaceOnlyEx.className shouldBe brokenIface
            ifaceOnlyEx.resolutionChain.shouldContainExactly(ifaceOnlyChild, brokenIface)

            val commonEx =
                shouldThrow<UnresolvedClassException> {
                    partialHierarchy.commonSuperClass(brokenChild, brokenSibling)
                }
            commonEx.className shouldBe missing
            commonEx.resolutionChain.shouldContainExactly(brokenChild, brokenBase, missing)

            val lenientPartial = partialHierarchy.lenient()
            lenientPartial.isSubTypeOf(brokenChild, missing).shouldBeTrue()
            lenientPartial.isSubTypeOf(brokenChild, InternalName.Cloneable).shouldBeFalse()
            lenientPartial.superClassChain(brokenChild).shouldContainExactly(brokenBase, missing)
            lenientPartial.allInterfaces(brokenChild).shouldContainExactly(brokenIface)
            lenientPartial.superTypes(brokenChild).shouldContainExactlyInAnyOrder(brokenBase, missing, brokenIface)

            val emptyStrict = ClassHierarchy.Empty
            val emptyLenient = emptyStrict.lenient()
            shouldThrow<UnresolvedClassException> { emptyStrict.isSubTypeOf<String, CharSequence>() }
            shouldThrow<UnresolvedClassException> { emptyStrict.commonSuperClass<String, StringBuilder>() }
            shouldThrow<UnresolvedClassException> { emptyStrict.superClassChain<String>() }
            shouldThrow<UnresolvedClassException> { emptyStrict.allInterfaces<String>() }
            shouldThrow<UnresolvedClassException> { emptyStrict.superTypes<String>() }

            emptyLenient.isSubTypeOf<String, CharSequence>().shouldBeFalse()
            emptyLenient.commonSuperClass<String, StringBuilder>() shouldBe InternalName.Object
            emptyLenient.superClassChain<String>() shouldBe emptyList()
            emptyLenient.allInterfaces<String>() shouldBe emptySet()
            emptyLenient.superTypes<String>() shouldBe emptySet()

            // BadClassFileException fails fast even under lenient() unless skipBadClassFiles() is enabled
            val corruptName = InternalName("example/CorruptClass")
            val ioFailName = InternalName("example/IoFailClass")
            val corruptSource =
                ClassFileSource { name ->
                    when (name) {
                        corruptName -> byteArrayOf(1, 2, 3)
                        ioFailName -> throw IOException("disk read error")
                        else -> null
                    }
                }
            val lenientCorrupt =
                ClassHierarchyResolver.ofSource(corruptSource, "test.jar").toHierarchy(lenient = true)

            val badCorrupt = shouldThrow<BadClassFileException> { lenientCorrupt.resolve(corruptName) }
            val resolutionEx: ClassResolutionException = badCorrupt
            resolutionEx.className shouldBe corruptName
            badCorrupt.sourceDescription shouldBe "test.jar"
            shouldThrow<BadClassFileException> { lenientCorrupt.commonSuperClass(ioFailName, InternalName.String) }

            val seenBad = ArrayList<BadClassFileException>()
            val tolerant = lenientCorrupt.skipBadClassFiles { seenBad.add(it) }
            tolerant.skipBadClassFiles.shouldBeTrue()
            tolerant.resolve(corruptName).shouldBeNull()
            tolerant.commonSuperClass(ioFailName, InternalName.String) shouldBe InternalName.Object
            seenBad.map { it.className }.distinct().shouldContainExactly(corruptName, ioFailName)
        }

        test(
            "lenient() and skipBadClassFiles propagate across resolver cache, withSelf, +, " +
                "and HierarchyClassWriter self registration",
        ) {
            val missing = InternalName("does/not/Exist")
            val selfInfo = ClassInfo(InternalName("example/SelfBranch"))
            val baseResolver = ClassHierarchyResolver.of(ClassInfo(InternalName("example/Present")))
            val base = ClassHierarchy.of(baseResolver)

            val cachedLenient = baseResolver.cached().toHierarchy().lenient()
            cachedLenient.isLenient.shouldBeTrue()
            baseResolver
                .cached(4)
                .toHierarchy()
                .lenient()
                .isLenient
                .shouldBeTrue()

            val emptyCachedLenient =
                ClassHierarchyResolver.Empty
                    .cached()
                    .toHierarchy()
                    .lenient()
            emptyCachedLenient.isLenient.shouldBeTrue()
            emptyCachedLenient[missing].shouldBeNull()
            emptyCachedLenient.commonSuperClass(missing, InternalName.String) shouldBe InternalName.Object

            base
                .lenient()
                .withSelf(selfInfo)
                .isLenient
                .shouldBeTrue()
            ClassHierarchy.Empty
                .lenient()
                .withSelf(selfInfo)
                .isLenient
                .shouldBeTrue()

            (base + ClassHierarchy.Empty.lenient()).isLenient.shouldBeTrue()
            (base.lenient() + ClassHierarchy.Default).isLenient.shouldBeTrue()
            (base + ClassHierarchy.Default.lenient()).isLenient.shouldBeTrue()
            ((base + ClassHierarchy.Default).lenient() + ClassHierarchy.of(ClassHierarchyResolver.of(selfInfo)))
                .isLenient
                .shouldBeTrue()
            (ClassHierarchy.Empty.lenient() + ClassHierarchy.Default).isLenient.shouldBeTrue()
            (ClassHierarchy.Default + ClassHierarchy.Empty.lenient()).isLenient.shouldBeTrue()

            val missingA = InternalName("example/MissingA")
            val missingB = InternalName("example/MissingB")
            val caller = InternalName("example/LenientCaller")
            val cw = HierarchyClassWriter(ClassHierarchy.Empty.lenient())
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
                    Opcodes.ACC_PUBLIC or Opcodes.ACC_STATIC,
                    "pick",
                    "(Z)Ljava/lang/Object;",
                    null,
                    null,
                )
            mv.visitCode()
            val elseLabel = Label()
            val joinLabel = Label()
            mv.emit {
                load(0, TypeDescriptor.Boolean)
                mv.visitJumpInsn(Opcodes.IFEQ, elseLabel)
                construct(missingA)
                mv.visitJumpInsn(Opcodes.GOTO, joinLabel)
                mv.visitLabel(elseLabel)
                construct(missingB)
                mv.visitLabel(joinLabel)
                returnValue(TypeDescriptor.Object)
            }
            mv.visitMaxs(0, 0)
            mv.visitEnd()
            cw.visitEnd()

            // HierarchyClassWriter.write automatically registers selfChild for strict self-referential frames
            val selfBase = InternalName("example/SelfBase")
            val selfChild = InternalName("example/SelfChild")
            val strictHierarchy =
                ClassHierarchy.of(
                    ClassHierarchyResolver.of(
                        ClassInfo(selfBase),
                        ClassInfo(InternalName.Object),
                    ),
                )
            val selfBytes =
                HierarchyClassWriter(strictHierarchy).write {
                    buildClass(selfChild, superName = selfBase) {
                        method("selfOrBase", MethodDescriptor.of(TypeDescriptor.Object, TypeDescriptor.Boolean)) {
                            load(1, TypeDescriptor.Boolean)
                            val elseLbl = Label()
                            val joinLbl = Label()
                            mv.visitJumpInsn(Opcodes.IFEQ, elseLbl)
                            construct(selfChild)
                            mv.visitJumpInsn(Opcodes.GOTO, joinLbl)
                            mv.visitLabel(elseLbl)
                            construct(selfBase)
                            mv.visitLabel(joinLbl)
                            returnValue(TypeDescriptor.Object)
                        }
                    }
                }
            val readerWriter = HierarchyClassWriter(ClassReader(selfBytes), strictHierarchy)
            ClassReader(selfBytes).accept(readerWriter, 0)
        }
    })
