package dev.gateguardian.opkode.tree

import dev.gateguardian.opkode.testfixtures.AccessFlagFixtures
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.nulls.shouldNotBeNull

class NodePredicatesSpec :
    FunSpec({
        test("FieldNode.isCompileTimeConstant distinguishes ConstantValue fields from dynamic/volatile fields") {
            val cn = AccessFlagFixtures.fieldFlagsClass().toClassNode()

            cn
                .findField("PUBLIC_CONST_INT")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeTrue()
            cn
                .findField("PUBLIC_CONST_STR")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeTrue()
            cn
                .findField("PRIVATE_CONST_INT")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeTrue()
            cn
                .findField("NON_COMPILE_CONST")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeFalse()
            cn
                .findField("volatileCounter")
                .shouldNotBeNull()
                .isCompileTimeConstant
                .shouldBeFalse()
        }
    })
