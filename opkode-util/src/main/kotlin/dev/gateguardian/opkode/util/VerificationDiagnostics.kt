package dev.gateguardian.opkode.util

import dev.gateguardian.opkode.model.InternalName
import dev.gateguardian.opkode.model.MethodDescriptor

/**
 * Pipeline stage at which a [VerificationDiagnostic] was recorded.
 */
public enum class VerificationPhase {
    /** Classfile header parsing or version bounds validation. */
    Header,

    /** Structural [org.objectweb.asm.util.CheckClassAdapter] or frame computation check. */
    Structure,

    /** Method-level ASM [org.objectweb.asm.tree.analysis.Analyzer] data-flow check. */
    DataFlow,
}

/**
 * Diagnostic item collected by [BytecodeVerifier.diagnose] without aborting on the first failure.
 */
public class VerificationDiagnostic(
    public val phase: VerificationPhase,
    public val message: String,
    public val owner: InternalName? = null,
    public val methodName: String? = null,
    public val methodDescriptor: MethodDescriptor? = null,
    public val instructionIndex: Int? = null,
    public val cause: Throwable? = null,
) {
    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is VerificationDiagnostic &&
                    phase == other.phase &&
                    message == other.message &&
                    owner == other.owner &&
                    methodName == other.methodName &&
                    methodDescriptor == other.methodDescriptor &&
                    instructionIndex == other.instructionIndex
            )

    override fun hashCode(): Int {
        var result = phase.hashCode()
        result = 31 * result + message.hashCode()
        result = 31 * result + (owner?.hashCode() ?: 0)
        result = 31 * result + (methodName?.hashCode() ?: 0)
        result = 31 * result + (methodDescriptor?.hashCode() ?: 0)
        result = 31 * result + (instructionIndex?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        buildString {
            append("VerificationDiagnostic(phase=").append(phase)
            owner?.let { append(", owner=").append(it.value) }
            methodName?.let { append(", method=").append(it).append(methodDescriptor?.value.orEmpty()) }
            instructionIndex?.let { append(", insn=").append(it) }
            append(", message=").append(message).append(')')
        }
}
