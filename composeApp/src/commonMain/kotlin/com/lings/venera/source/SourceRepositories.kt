package com.lings.venera.source

import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.settings.SettingsStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.security.MessageDigest

@Serializable
data class SourceRepository(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
)

data class SourceCatalogEntry(
    val repository: SourceRepository,
    val entry: SourceIndexEntry,
    val scriptUrl: String,
) {
    val id: String get() = "${repository.id}:${entry.key}:$scriptUrl"
}

data class RepositoryCatalog(
    val repository: SourceRepository,
    val entries: List<SourceCatalogEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = false,
)

/** A selected maintainer and exact script, never recomputed from a matching source key. */
@Serializable
data class SourceBinding(
    val repositoryId: String,
    val indexUrl: String,
    val scriptUrl: String,
    val formatVersion: Int = 1,
)

sealed interface SourceBindingState {
    data object Unbound : SourceBindingState

    data class Bound(
        val binding: SourceBinding,
    ) : SourceBindingState

    data object Invalid : SourceBindingState
}

internal const val SOURCE_BINDING_KEY = "__venera_internal_source_binding_v1"

internal fun isReservedSourceDataKey(key: String): Boolean = key.startsWith("__venera_internal_")

private val bindingJson = Json { encodeDefaults = true }

internal fun parseSourceBinding(raw: String?): SourceBindingState {
    if (raw == null) return SourceBindingState.Unbound
    return runCatching {
        val binding = bindingJson.decodeFromString<SourceBinding>(raw)
        require(binding.formatVersion == 1 && binding.repositoryId.isNotBlank())
        require(binding.indexUrl == canonicalSourceUrl(binding.indexUrl))
        require(binding.scriptUrl == canonicalSourceUrl(binding.scriptUrl))
        SourceBindingState.Bound(binding)
    }.getOrDefault(SourceBindingState.Invalid)
}

internal fun SourceBinding.encoded(): String = bindingJson.encodeToString(SourceBinding.serializer(), this)

/** Preserve resource-sensitive path/query bytes; reject credentials, fragments and non-HTTP URLs. */
fun canonicalSourceUrl(value: String): String? =
    runCatching {
        val uri = URI(value.trim()).normalize()
        val scheme = uri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https")
        val host = requireNotNull(uri.host).lowercase()
        require(host.isNotBlank() && uri.rawUserInfo == null && uri.rawFragment == null)
        require(uri.port in -1..65535 && uri.port != 0)
        val port =
            uri.port.takeUnless {
                it == -1 || (scheme == "https" && it == 443) || (scheme == "http" && it == 80)
            }
        buildString {
            append(scheme)
            append("://")
            append(host)
            if (port != null) append(":$port")
            append(uri.rawPath.ifEmpty { "/" })
            uri.rawQuery?.let { append("?$it") }
        }
    }.getOrNull()

internal fun sourceRepositoryId(url: String): String =
    MessageDigest.getInstance("SHA-256").digest(url.encodeToByteArray()).joinToString("") { "%02x".format(it) }

internal fun defaultSourceRepositoryName(url: String): String = URI(url).host

internal fun resolveSourceDownloadUrl(indexUrl: String, entry: SourceIndexEntry): String? {
    val base = canonicalSourceUrl(indexUrl) ?: return null
    // A fragment is never sent to the server, so `script.js#v2` downloads the same file as `script.js`.
    val candidate =
        (entry.url?.trim()?.takeIf(String::isNotEmpty) ?: entry.fileName?.trim()?.takeIf(String::isNotEmpty))
            ?.substringBefore('#')
            ?.takeIf(String::isNotEmpty)
    return candidate?.let { runCatching { canonicalSourceUrl(URI(base).resolve(it).toString()) }.getOrNull() }
}

/** Empty migrated lists remain empty. Existing scripts are deliberately not assigned an origin. */
suspend fun SettingsStore.migrateSourceRepositories() {
    if (settings.value.comicSourceRepositoriesMigrated) return
    update { current ->
        if (current.comicSourceRepositoriesMigrated) {
            current
        } else {
            val legacy = canonicalSourceUrl(current.comicSourceListUrl)
            val repositories =
                if (current.comicSourceRepositories.isNotEmpty() || legacy == null) {
                    current.comicSourceRepositories
                } else {
                    listOf(SourceRepository(sourceRepositoryId(legacy), defaultSourceRepositoryName(legacy), legacy))
                }
            current.copy(comicSourceRepositories = repositories, comicSourceRepositoriesMigrated = true)
        }
    }
}
