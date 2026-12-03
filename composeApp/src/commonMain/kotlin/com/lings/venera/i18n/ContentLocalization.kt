package com.lings.venera.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import com.lings.venera.model.ComicSourceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class ContentLocalization(
    systemLocale: String,
) {
    private val systemLocale = normalizeLocale(systemLocale)
    private val prepareMutex = Mutex()

    @Volatile
    private var generation = 0L

    @Volatile
    private var tagTranslations: Map<String, Map<String, String>> = emptyMap()

    @Volatile
    private var tagNamespaceTranslations: Map<String, String> = emptyMap()

    private val mutableState =
        MutableStateFlow(
            ContentLocalizationState(
                locale = this.systemLocale,
                tagsReady = !this.systemLocale.startsWith("zh"),
            ),
        )
    val state: StateFlow<ContentLocalizationState> = mutableState.asStateFlow()

    fun setLanguage(language: String) {
        val locale = resolveLocale(language)
        if (locale == mutableState.value.locale) return
        generation++
        tagTranslations = emptyMap()
        tagNamespaceTranslations = emptyMap()
        mutableState.value =
            ContentLocalizationState(
                locale = locale,
                tagsReady = !locale.startsWith("zh"),
                revision = mutableState.value.revision + 1,
            )
    }

    suspend fun prepare() {
        prepareMutex.withLock {
            val initialState = mutableState.value
            if (initialState.tagsReady) return@withLock
            val targetGeneration = generation
            val targetLocale = initialState.locale
            val loaded =
                try {
                    ChineseConverter.initialize()
                    loadTagTranslations(targetLocale)
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    AppLogger.warning("ContentLocalization", "Failed to load tag translations", throwable)
                    TagTranslations.Empty
                }
            if (generation != targetGeneration || mutableState.value.locale != targetLocale) return@withLock
            tagTranslations = loaded.tags
            tagNamespaceTranslations = loaded.namespaces
            mutableState.value =
                mutableState.value.copy(
                    tagsReady = true,
                    revision = mutableState.value.revision + 1,
                )
        }
    }

    fun sourceText(
        value: String,
        source: ComicSourceInfo?,
    ): String? {
        if (source == null) return null
        val locale = mutableState.value.locale
        return source.translation[locale]?.get(value)
            ?: source.translation[locale.substringBefore('_')]?.get(value)
    }

    fun tagText(
        namespace: String,
        tag: String,
    ): String {
        if (!mutableState.value.locale.startsWith("zh")) return tag
        val candidates = tag.split('|').map(String::trim).filter(String::isNotEmpty)
        val namespaceMap = tagTranslations[namespace.lowercase()].orEmpty()
        return candidates.firstNotNullOfOrNull { candidate -> namespaceMap[candidate.lowercase()] }
            ?: candidates.firstNotNullOfOrNull { candidate ->
                TAG_FALLBACK_NAMESPACES.firstNotNullOfOrNull { key ->
                    tagTranslations[key]?.get(candidate.lowercase())
                }
            } ?: tag
    }

    fun tagNamespaceText(namespace: String): String? =
        if (mutableState.value.locale.startsWith("zh")) {
            tagNamespaceTranslations[namespace.lowercase()]
        } else {
            null
        }

    fun authorNamespaces(): Set<String> = AUTHOR_NAMESPACES

    fun tagSuggestions(
        query: String,
        limit: Int = 100,
    ): List<TagSuggestion> {
        val variants =
            ChineseConverter
                .searchVariants(query.trim().lowercase())
                .filter(String::isNotBlank)
        if (variants.isEmpty()) return emptyList()
        return buildList {
            for ((namespace, tags) in tagTranslations) {
                for ((tag, translation) in tags) {
                    val matches =
                        variants.any { candidate ->
                            tag.startsWith(candidate) ||
                                tag.substringAfterLast(' ').startsWith(candidate) ||
                                translation.contains(candidate, ignoreCase = true)
                        }
                    if (matches) {
                        add(TagSuggestion(namespace = namespace, tag = tag, translation = translation))
                        if (size >= limit.coerceAtLeast(1)) return@buildList
                    }
                }
            }
        }
    }

    private suspend fun loadTagTranslations(locale: String): TagTranslations {
        val fileName = if (locale == "zh_TW") "files/tags_tw.json" else "files/tags.json"
        val root = AppJson.parseToJsonElement(Res.readBytes(fileName).decodeToString()) as JsonObject
        return TagTranslations(
            namespaces = root.stringMap("rows"),
            tags =
                root
                    .filterKeys { key -> key != "rows" }
                    .mapValues { (_, value) ->
                        (value as? JsonObject)
                            ?.mapNotNull { (key, translation) ->
                                (translation as? JsonPrimitive)?.contentOrNull?.let { key.lowercase() to it }
                            }?.toMap()
                            .orEmpty()
                    },
        )
    }

    private fun resolveLocale(language: String): String =
        if (language.equals("system", ignoreCase = true)) {
            systemLocale
        } else {
            normalizeLocale(language)
        }
}

data class ContentLocalizationState(
    val locale: String,
    val tagsReady: Boolean,
    val revision: Long = 0,
)

data class TagSuggestion(
    val namespace: String,
    val tag: String,
    val translation: String,
)

private data class TagTranslations(
    val tags: Map<String, Map<String, String>>,
    val namespaces: Map<String, String>,
) {
    companion object {
        val Empty = TagTranslations(emptyMap(), emptyMap())
    }
}

private fun normalizeLocale(language: String): String {
    val normalized = language.replace('-', '_')
    return when {
        normalized.startsWith("zh_TW", ignoreCase = true) ||
            normalized.startsWith("zh_HK", ignoreCase = true) ||
            normalized.startsWith("zh_MO", ignoreCase = true) ||
            normalized.startsWith("zh_Hant", ignoreCase = true) -> {
            "zh_TW"
        }

        normalized.startsWith("zh", ignoreCase = true) -> {
            "zh_CN"
        }

        else -> {
            "en_US"
        }
    }
}

private fun JsonObject.stringMap(key: String): Map<String, String> =
    (this[key] as? JsonObject)
        ?.mapNotNull { (name, value) ->
            (value as? JsonPrimitive)?.contentOrNull?.let { name.lowercase() to it }
        }?.toMap()
        .orEmpty()

private val AUTHOR_NAMESPACES =
    setOf(
        "author",
        "authors",
        "artist",
        "artists",
        "\u4f5c\u8005",
        "\u753b\u5e08",
        "\u756b\u5e2b",
    )

private val TAG_FALLBACK_NAMESPACES =
    listOf("male", "female", "mixed", "language", "parody", "character", "other", "reclass")

val LocalContentLocalization =
    compositionLocalOf<ContentLocalization> {
        error("Content localization is not available")
    }

@Composable
fun sourceTr(
    value: String,
    source: ComicSourceInfo?,
): String {
    val localization = LocalContentLocalization.current
    val state by localization.state.collectAsState()
    @Suppress("UNUSED_EXPRESSION")
    state.revision
    return localization.sourceText(value, source) ?: localizedString(value)
}

@Composable
fun tagTr(
    namespace: String,
    tag: String,
): String {
    val localization = LocalContentLocalization.current
    val state by localization.state.collectAsState()
    @Suppress("UNUSED_EXPRESSION")
    state.revision
    return localization.tagText(namespace, tag)
}

@Composable
fun tagNamespaceTr(namespace: String): String {
    val localization = LocalContentLocalization.current
    val state by localization.state.collectAsState()
    @Suppress("UNUSED_EXPRESSION")
    state.revision
    return localization.tagNamespaceText(namespace) ?: localizedString(namespace)
}
