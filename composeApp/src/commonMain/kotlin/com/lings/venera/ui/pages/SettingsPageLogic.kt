package com.lings.venera.ui.pages

internal fun requiresHistoryRetentionConfirmation(previousDays: Int, selectedDays: Int): Boolean =
    selectedDays > 0 && (previousDays == 0 || selectedDays < previousDays)

internal data class DnsOverridesDraft(
    val values: Map<String, String>,
    val invalidLine: Int? = null,
)

/** Reject an invalid draft as a whole rather than silently deleting existing overrides. */
internal fun parseDnsOverridesDraft(text: String): DnsOverridesDraft {
    val values = linkedMapOf<String, String>()
    text.lineSequence().forEachIndexed { index, line ->
        if (line.isBlank()) return@forEachIndexed
        val parts = line.split('=')
        val host = parts.first().trim().lowercase()
        val address = parts.getOrNull(1)?.trim().orEmpty()
        if (
            parts.size != 2 || host.isBlank() || address.isBlank() ||
            host.any(Char::isWhitespace) || address.any(Char::isWhitespace) ||
            host in values
        ) {
            return DnsOverridesDraft(emptyMap(), index + 1)
        }
        values[host] = address
    }
    return DnsOverridesDraft(values)
}
