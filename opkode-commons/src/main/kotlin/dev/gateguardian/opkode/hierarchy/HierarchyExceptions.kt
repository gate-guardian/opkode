package dev.gateguardian.opkode.hierarchy

import dev.gateguardian.opkode.model.InternalName

/**
 * Base exception for failures encountered while resolving JVM class hierarchy metadata.
 */
public open class ClassResolutionException(
    public val className: InternalName,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/**
 * Thrown when strict hierarchy resolution encounters a class missing from the [ClassHierarchy].
 */
public class UnresolvedClassException(
    className: InternalName,
    resolutionChain: List<InternalName> = emptyList(),
    message: String = formatUnresolvedMessage(className, resolutionChain),
) : ClassResolutionException(className, message) {
    /**
     * Traversal chain leading to [className] (empty for direct [ClassHierarchy.resolveOrThrow] lookups).
     */
    public val resolutionChain: List<InternalName> = resolutionChain.toList()

    public constructor(
        className: InternalName,
        message: String,
    ) : this(className = className, resolutionChain = emptyList(), message = message)
}

/**
 * Thrown when class metadata exists at a backing source but is malformed, unreadable, or fails linkage.
 */
public class BadClassFileException(
    className: InternalName,
    public val sourceDescription: String? = null,
    cause: Throwable? = null,
    message: String = formatBadClassFileMessage(className, sourceDescription, cause),
) : ClassResolutionException(className, message, cause)

private fun formatUnresolvedMessage(
    className: InternalName,
    resolutionChain: List<InternalName>,
): String =
    if (resolutionChain.size <= 1) {
        "Unable to resolve class info for '${className.value}'"
    } else {
        val formattedChain = resolutionChain.joinToString(" -> ") { it.value }
        "Unable to resolve class info for '${className.value}' (chain: $formattedChain)"
    }

private fun formatBadClassFileMessage(
    className: InternalName,
    sourceDescription: String?,
    cause: Throwable?,
): String =
    buildString {
        append("Failed to read class info for '${className.value}'")
        if (!sourceDescription.isNullOrEmpty()) {
            append(" from ").append(sourceDescription)
        }
        val detail = cause?.message
        if (!detail.isNullOrEmpty()) {
            append(": ").append(detail)
        }
    }
