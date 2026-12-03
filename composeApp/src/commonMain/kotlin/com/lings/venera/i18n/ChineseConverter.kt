package com.lings.venera.i18n

import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object ChineseConverter {
    private val initializeMutex = Mutex()

    @Volatile
    private var dictionaries = Dictionaries.Empty

    @Volatile
    private var initialized = false

    suspend fun initialize() {
        if (initialized) return
        initializeMutex.withLock {
            if (initialized) return@withLock
            runCatching {
                Dictionaries(
                    simplifiedCharacters = loadDictionary("files/opencc/STCharacters.txt"),
                    simplifiedPhrases = loadDictionary("files/opencc/STPhrases.txt"),
                    traditionalCharacters = loadDictionary("files/opencc/TSCharacters.txt"),
                    traditionalPhrases = loadDictionary("files/opencc/TSPhrases.txt"),
                )
            }.onSuccess { loaded ->
                dictionaries = loaded
                initialized = true
            }.onFailure { throwable ->
                AppLogger.warning("ChineseConverter", "Failed to load OpenCC dictionaries", throwable)
            }
        }
    }

    fun simplifiedToTraditional(text: String): String {
        val current = dictionaries
        return convert(text, current.simplifiedCharacters, current.simplifiedPhrases)
    }

    fun traditionalToSimplified(text: String): String {
        val current = dictionaries
        return convert(text, current.traditionalCharacters, current.traditionalPhrases)
    }

    fun searchVariants(text: String): Set<String> =
        buildSet {
            add(text)
            add(simplifiedToTraditional(text))
            add(traditionalToSimplified(text))
        }

    private suspend fun loadDictionary(path: String): Map<String, String> =
        buildMap {
            Res.readBytes(path).decodeToString().lineSequence().forEach { line ->
                if (line.isBlank() || line.startsWith('#')) return@forEach
                val separator = line.indexOf('\t')
                if (separator <= 0) return@forEach
                val key = line.substring(0, separator)
                val value = line.substring(separator + 1).trim().substringBefore(' ')
                if (value.isNotEmpty()) put(key, value)
            }
        }

    private fun convert(
        text: String,
        characters: Map<String, String>,
        phrases: Map<String, String>,
    ): String {
        if (text.isEmpty() || (characters.isEmpty() && phrases.isEmpty())) return text
        return buildString {
            var index = 0
            while (index < text.length) {
                var matched: String? = null
                var matchedLength = 0
                val maximumLength = minOf(MAX_PHRASE_LENGTH, text.length - index)
                for (length in maximumLength downTo 2) {
                    val value = phrases[text.substring(index, index + length)]
                    if (value != null) {
                        matched = value
                        matchedLength = length
                        break
                    }
                }
                if (matched != null) {
                    append(matched)
                    index += matchedLength
                } else {
                    val character = text.fullCharacterAt(index)
                    append(characters[character] ?: character)
                    index += character.length
                }
            }
        }
    }
}

private data class Dictionaries(
    val simplifiedCharacters: Map<String, String>,
    val simplifiedPhrases: Map<String, String>,
    val traditionalCharacters: Map<String, String>,
    val traditionalPhrases: Map<String, String>,
) {
    companion object {
        val Empty = Dictionaries(emptyMap(), emptyMap(), emptyMap(), emptyMap())
    }
}

private fun String.fullCharacterAt(index: Int): String {
    val first = this[index]
    if (first.isHighSurrogate() && index + 1 < length && this[index + 1].isLowSurrogate()) {
        return substring(index, index + 2)
    }
    return first.toString()
}

private const val MAX_PHRASE_LENGTH = 8
