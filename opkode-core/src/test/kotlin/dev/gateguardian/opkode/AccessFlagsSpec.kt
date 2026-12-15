package dev.gateguardian.opkode

import dev.gateguardian.opkode.model.AccessVisibility
import dev.gateguardian.opkode.model.ClassAccess
import dev.gateguardian.opkode.model.FieldAccess
import dev.gateguardian.opkode.model.InnerClassAccess
import dev.gateguardian.opkode.model.MethodAccess
import dev.gateguardian.opkode.model.ModuleAccess
import dev.gateguardian.opkode.model.ModulePackageAccess
import dev.gateguardian.opkode.model.ModuleRequireAccess
import dev.gateguardian.opkode.model.ParameterAccess
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.objectweb.asm.Opcodes

class AccessFlagsSpec :
    FunSpec({
        test("ClassAccess supports composition, removal, containment, and top-level visibility") {
            val access = ClassAccess.Public + ClassAccess.Super + ClassAccess.Final
            access.raw shouldBe (Opcodes.ACC_PUBLIC or Opcodes.ACC_SUPER or Opcodes.ACC_FINAL)
            (ClassAccess.Public in access).shouldBeTrue()
            (ClassAccess.Abstract in access).shouldBeFalse()
            access.isPublic.shouldBeTrue()
            access.isSuper.shouldBeTrue()
            access.isFinal.shouldBeTrue()
            access.isPackagePrivate.shouldBeFalse()
            access.hasAny(ClassAccess.Interface + ClassAccess.Final).shouldBeTrue()
            access.hasNone(ClassAccess.Interface + ClassAccess.Abstract).shouldBeTrue()
            access
                .toString()
                .shouldContain("0x0031")
                .shouldContain("PUBLIC")
                .shouldContain("SUPER")
                .shouldContain("FINAL")
            ClassAccess.None.toString() shouldBe "ClassAccess(0x0000 = NONE)"
            ClassAccess(0x0002).toString() shouldBe "ClassAccess(0x0002 = 0x0002)"
            ClassAccess(Opcodes.ACC_PUBLIC or 0x0002).toString() shouldBe "ClassAccess(0x0003 = PUBLIC | 0x0002)"

            val packagePrivate = access - ClassAccess.Public
            packagePrivate.isPublic.shouldBeFalse()
            packagePrivate.isPackagePrivate.shouldBeTrue()
        }

        test("ClassAccess exposes modern class flags such as module and record") {
            val recordAccess = ClassAccess.Public + ClassAccess.Final + ClassAccess.Record
            recordAccess.isRecord.shouldBeTrue()
            recordAccess.isModule.shouldBeFalse()

            val moduleAccess = ClassAccess.Module + ClassAccess.Synthetic
            moduleAccess.isModule.shouldBeTrue()
            moduleAccess.isSynthetic.shouldBeTrue()
        }

        test("InnerClassAccess, ParameterAccess, and Module*Access model JVMS locations cleanly") {
            val nested = InnerClassAccess.Protected + InnerClassAccess.Static + InnerClassAccess.Abstract
            nested.isProtected.shouldBeTrue()
            nested.isStatic.shouldBeTrue()
            nested.isAbstract.shouldBeTrue()
            nested.isPackagePrivate.shouldBeFalse()
            (InnerClassAccess.Static in nested).shouldBeTrue()
            nested.toString().shouldContain("PROTECTED").shouldContain("STATIC")

            val pkgNested = InnerClassAccess.Static
            pkgNested.isPackagePrivate.shouldBeTrue()

            val param = ParameterAccess.Final + ParameterAccess.Mandated
            param.isFinal.shouldBeTrue()
            param.isMandated.shouldBeTrue()
            param.isSynthetic.shouldBeFalse()
            param.toString().shouldContain("FINAL").shouldContain("MANDATED")

            val mod = ModuleAccess.Open + ModuleAccess.Synthetic
            mod.isOpen.shouldBeTrue()
            mod.isSynthetic.shouldBeTrue()
            mod.toString().shouldContain("OPEN")

            val req = ModuleRequireAccess.Transitive + ModuleRequireAccess.StaticPhase
            req.isTransitive.shouldBeTrue()
            req.isStaticPhase.shouldBeTrue()

            val pkg = ModulePackageAccess.Synthetic + ModulePackageAccess.Mandated
            pkg.isSynthetic.shouldBeTrue()
            pkg.isMandated.shouldBeTrue()
            pkg.toString().shouldContain("SYNTHETIC").shouldContain("MANDATED")

            val open = ModulePackageAccess { Mandated }
            open.isMandated.shouldBeTrue()
            open.isSynthetic.shouldBeFalse()
        }

        test("overlapping JVM bits are strictly isolated between ClassAccess, FieldAccess, and MethodAccess") {
            val classSuper = ClassAccess(0x0020)
            val methodSync = MethodAccess(0x0020)
            classSuper.isSuper.shouldBeTrue()
            methodSync.isSynchronized.shouldBeTrue()

            val fieldVolatile = FieldAccess(Opcodes.ACC_VOLATILE)
            val methodBridge = MethodAccess(Opcodes.ACC_BRIDGE)
            fieldVolatile.raw shouldBe methodBridge.raw
            fieldVolatile.isVolatile.shouldBeTrue()
            methodBridge.isBridge.shouldBeTrue()

            val fieldTransient = FieldAccess(Opcodes.ACC_TRANSIENT)
            val methodVarargs = MethodAccess(Opcodes.ACC_VARARGS)
            fieldTransient.raw shouldBe methodVarargs.raw
            fieldTransient.isTransient.shouldBeTrue()
            methodVarargs.isVarargs.shouldBeTrue()
        }

        test("FieldAccess and MethodAccess visibility and modifiers work as expected") {
            val field = FieldAccess.Private + FieldAccess.Static + FieldAccess.Final
            field.isPrivate.shouldBeTrue()
            field.isStatic.shouldBeTrue()
            field.isFinal.shouldBeTrue()
            field.isPackagePrivate.shouldBeFalse()
            field
                .toString()
                .shouldContain("PRIVATE")
                .shouldContain("STATIC")
                .shouldContain("FINAL")

            val pkgField = FieldAccess.Static
            pkgField.isPackagePrivate.shouldBeTrue()

            val method = MethodAccess.Protected + MethodAccess.Abstract
            method.isProtected.shouldBeTrue()
            method.isAbstract.shouldBeTrue()
            method.isPackagePrivate.shouldBeFalse()
            method.toString().shouldContain("PROTECTED").shouldContain("ABSTRACT")
        }

        test("visibility derives four states; ClassAccess narrows to public or package-private") {
            ClassAccess.Public.visibility shouldBe AccessVisibility.Public
            ClassAccess.None.visibility shouldBe AccessVisibility.PackagePrivate
            InnerClassAccess.Protected.visibility shouldBe AccessVisibility.Protected
            FieldAccess.Private.visibility shouldBe AccessVisibility.Private
            MethodAccess.Static.visibility shouldBe AccessVisibility.PackagePrivate
        }
    })
