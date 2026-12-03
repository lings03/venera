package com.lings.venera.settings

import com.lings.venera.model.Comic
import com.lings.venera.model.ComicDetails

/**
 * Tag blocking rules. A rule is a plain tag (`bl`) or `namespace:tag`; matching is exact and
 * case-insensitive on the whole tag. A trailing `*` turns the rule into a prefix match.
 * Titles are deliberately not matched here: keyword blocking already covers them.
 */
internal object BlockedTags {
    fun normalize(rule: String): String = rule.trim().replace(Regex("[ \\t]+"), " ")

    /** The rule that blocks [tags] (plain `tag` or `namespace:tag` entries), or null. */
    fun matchedRule(
        tags: Iterable<String>,
        rules: List<String>,
    ): String? {
        if (rules.isEmpty()) return null
        val candidates = tags.map { tag -> tag.trim() }.filter(String::isNotEmpty)
        return rules.firstOrNull { rule -> candidates.any { tag -> matches(rule, tag) } }
    }

    /** [tag] is `namespace:tag` or a bare tag. */
    fun matches(
        rule: String,
        tag: String,
    ): Boolean {
        val normalized = normalize(rule)
        if (normalized.isEmpty() || normalized == "*") return false
        val prefix = normalized.endsWith('*')
        val pattern = if (prefix) normalized.dropLast(1) else normalized
        if (pattern.isEmpty() || pattern.endsWith(':')) return false
        val candidates =
            if (pattern.contains(':')) {
                listOf(tag)
            } else {
                // A bare rule matches the tag under any namespace.
                listOf(tag.substringAfter(':', tag))
            }
        return candidates.any { candidate ->
            if (prefix) {
                candidate.startsWith(pattern, ignoreCase = true)
            } else {
                candidate.equals(pattern, ignoreCase = true)
            }
        }
    }
}

internal fun Comic.blockedTagRule(rules: List<String>): String? = BlockedTags.matchedRule(tags, rules)

internal fun ComicDetails.blockedTagRule(rules: List<String>): String? =
    BlockedTags.matchedRule(plainTags.ifEmpty { emptyList() }, rules)

internal fun List<Comic>.withoutBlockedTags(rules: List<String>): List<Comic> =
    if (rules.isEmpty()) this else filter { comic -> comic.blockedTagRule(rules) == null }
