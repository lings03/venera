package com.lings.venera.core

internal fun compareVersionStrings(
    left: String,
    right: String,
): Int {
    val leftVersion = ParsedVersion(left)
    val rightVersion = ParsedVersion(right)
    repeat(maxOf(leftVersion.core.size, rightVersion.core.size)) { index ->
        val comparison =
            compareVersionIdentifier(
                leftVersion.core.getOrNull(index) ?: "0",
                rightVersion.core.getOrNull(index) ?: "0",
                numericBeforeText = false,
            )
        if (comparison != 0) return comparison
    }
    val leftPreRelease = leftVersion.preRelease
    val rightPreRelease = rightVersion.preRelease
    when {
        leftPreRelease == null && rightPreRelease != null -> return 1
        leftPreRelease != null && rightPreRelease == null -> return -1
        leftPreRelease == null -> return 0
    }
    repeat(maxOf(leftPreRelease.size, rightPreRelease.orEmpty().size)) { index ->
        val leftIdentifier = leftPreRelease.getOrNull(index) ?: return -1
        val rightIdentifier = rightPreRelease?.getOrNull(index) ?: return 1
        val comparison = compareVersionIdentifier(leftIdentifier, rightIdentifier, numericBeforeText = true)
        if (comparison != 0) return comparison
    }
    return 0
}

private data class ParsedVersion(
    val core: List<String>,
    val preRelease: List<String>?,
) {
    constructor(value: String) : this(
        core =
            value
                .trim()
                .removeVersionPrefix()
                .substringBefore('+')
                .substringBefore('-')
                .split('.')
                .filter(String::isNotEmpty),
        preRelease =
            value
                .trim()
                .removeVersionPrefix()
                .substringBefore('+')
                .substringAfter('-', missingDelimiterValue = "")
                .takeIf(String::isNotEmpty)
                ?.split('.')
                ?.filter(String::isNotEmpty),
    )
}

private fun compareVersionIdentifier(
    left: String,
    right: String,
    numericBeforeText: Boolean,
): Int {
    val leftIsNumeric = left.isNotEmpty() && left.all(Char::isDigit)
    val rightIsNumeric = right.isNotEmpty() && right.all(Char::isDigit)
    if (leftIsNumeric && rightIsNumeric) return compareNumericStrings(left, right)
    if (numericBeforeText && leftIsNumeric != rightIsNumeric) return if (leftIsNumeric) -1 else 1
    return left.compareTo(right, ignoreCase = true)
}

private fun compareNumericStrings(
    left: String,
    right: String,
): Int {
    val normalizedLeft = left.trimStart('0').ifEmpty { "0" }
    val normalizedRight = right.trimStart('0').ifEmpty { "0" }
    return normalizedLeft.length.compareTo(normalizedRight.length).takeIf { it != 0 }
        ?: normalizedLeft.compareTo(normalizedRight)
}

private fun String.removeVersionPrefix(): String =
    if (startsWith('v', ignoreCase = true)) drop(1) else this
