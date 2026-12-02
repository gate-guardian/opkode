package dev.gateguardian.opkode.core.dynamic

import dev.gateguardian.opkode.core.descriptor.InternalName
import dev.gateguardian.opkode.core.descriptor.MethodDescriptor
import org.objectweb.asm.Handle

/**
 * Standard JDK bootstrap method [Handle] constants for `INVOKEDYNAMIC` and `CONSTANT_Dynamic_info`.
 */
public object BootstrapMethods {
    private val LambdaMetafactoryOwner: InternalName = InternalName("java/lang/invoke/LambdaMetafactory")
    private val ObjectMethodsOwner: InternalName = InternalName("java/lang/runtime/ObjectMethods")
    private val StringConcatFactoryOwner: InternalName = InternalName("java/lang/invoke/StringConcatFactory")
    private val ConstantBootstrapsOwner: InternalName = InternalName("java/lang/invoke/ConstantBootstraps")

    private const val LOOKUP_DESC: String = "Ljava/lang/invoke/MethodHandles\$Lookup;"
    private const val STRING_DESC: String = "Ljava/lang/String;"
    private const val CLASS_DESC: String = "Ljava/lang/Class;"
    private const val METHOD_TYPE_DESC: String = "Ljava/lang/invoke/MethodType;"
    private const val METHOD_HANDLE_DESC: String = "Ljava/lang/invoke/MethodHandle;"
    private const val CALL_SITE_DESC: String = "Ljava/lang/invoke/CallSite;"

    /**
     * `java.lang.invoke.LambdaMetafactory.metafactory`.
     */
    public val LambdaMetafactory: Handle =
        Handles.invokeStatic(
            owner = LambdaMetafactoryOwner,
            name = "metafactory",
            descriptor =
                MethodDescriptor(
                    "($LOOKUP_DESC$STRING_DESC$METHOD_TYPE_DESC$METHOD_TYPE_DESC$METHOD_HANDLE_DESC$METHOD_TYPE_DESC)" +
                        CALL_SITE_DESC,
                ),
        )

    /**
     * `java.lang.invoke.LambdaMetafactory.altMetafactory`.
     */
    public val LambdaAltMetafactory: Handle =
        Handles.invokeStatic(
            owner = LambdaMetafactoryOwner,
            name = "altMetafactory",
            descriptor =
                MethodDescriptor("($LOOKUP_DESC$STRING_DESC$METHOD_TYPE_DESC[Ljava/lang/Object;)$CALL_SITE_DESC"),
        )

    /**
     * Java 16+ `java.lang.runtime.ObjectMethods.bootstrap` for `record` `equals`/`hashCode`/`toString`.
     */
    public val ObjectMethods: Handle =
        Handles.invokeStatic(
            owner = ObjectMethodsOwner,
            name = "bootstrap",
            descriptor =
                MethodDescriptor(
                    "($LOOKUP_DESC${STRING_DESC}Ljava/lang/invoke/TypeDescriptor;$CLASS_DESC$STRING_DESC" +
                        "[$METHOD_HANDLE_DESC)Ljava/lang/Object;",
                ),
        )

    /**
     * Java 9+ `java.lang.invoke.StringConcatFactory.makeConcat`.
     */
    public val StringConcat: Handle =
        Handles.invokeStatic(
            owner = StringConcatFactoryOwner,
            name = "makeConcat",
            descriptor = MethodDescriptor("($LOOKUP_DESC$STRING_DESC$METHOD_TYPE_DESC)$CALL_SITE_DESC"),
        )

    /**
     * Java 9+ `java.lang.invoke.StringConcatFactory.makeConcatWithConstants`.
     */
    public val StringConcatWithConstants: Handle =
        Handles.invokeStatic(
            owner = StringConcatFactoryOwner,
            name = "makeConcatWithConstants",
            descriptor =
                MethodDescriptor(
                    "($LOOKUP_DESC$STRING_DESC$METHOD_TYPE_DESC$STRING_DESC[Ljava/lang/Object;)$CALL_SITE_DESC",
                ),
        )

    /**
     * Java 11+ `java.lang.invoke.ConstantBootstraps` dynamic constant bootstrap handles.
     */
    public object ConstantBootstraps {
        private const val VAR_HANDLE_DESC: String = "Ljava/lang/invoke/VarHandle;"

        public val NullConstant: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "nullConstant",
                descriptor = MethodDescriptor("($LOOKUP_DESC$STRING_DESC$CLASS_DESC)Ljava/lang/Object;"),
            )

        public val PrimitiveClass: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "primitiveClass",
                descriptor = MethodDescriptor("($LOOKUP_DESC$STRING_DESC$CLASS_DESC)$CLASS_DESC"),
            )

        public val EnumConstant: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "enumConstant",
                descriptor = MethodDescriptor("($LOOKUP_DESC$STRING_DESC$CLASS_DESC)Ljava/lang/Enum;"),
            )

        public val GetStaticFinal: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "getStaticFinal",
                descriptor =
                    MethodDescriptor("($LOOKUP_DESC$STRING_DESC$CLASS_DESC$CLASS_DESC)Ljava/lang/Object;"),
            )

        public val Invoke: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "invoke",
                descriptor =
                    MethodDescriptor(
                        "($LOOKUP_DESC$STRING_DESC$CLASS_DESC$METHOD_HANDLE_DESC[Ljava/lang/Object;)Ljava/lang/Object;",
                    ),
            )

        public val FieldVarHandle: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "fieldVarHandle",
                descriptor =
                    MethodDescriptor(
                        "($LOOKUP_DESC$STRING_DESC$CLASS_DESC$CLASS_DESC$CLASS_DESC)$VAR_HANDLE_DESC",
                    ),
            )

        public val StaticFieldVarHandle: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "staticFieldVarHandle",
                descriptor =
                    MethodDescriptor(
                        "($LOOKUP_DESC$STRING_DESC$CLASS_DESC$CLASS_DESC$CLASS_DESC)$VAR_HANDLE_DESC",
                    ),
            )

        public val ArrayVarHandle: Handle =
            Handles.invokeStatic(
                owner = ConstantBootstrapsOwner,
                name = "arrayVarHandle",
                descriptor =
                    MethodDescriptor("($LOOKUP_DESC$STRING_DESC$CLASS_DESC$CLASS_DESC)$VAR_HANDLE_DESC"),
            )
    }
}
