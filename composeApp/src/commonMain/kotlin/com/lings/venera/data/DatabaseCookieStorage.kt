package com.lings.venera.data

import com.lings.venera.data.db.VeneraDatabase
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.matches
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.Url
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import com.lings.venera.data.db.Cookie as DatabaseCookie

class DatabaseCookieStorage(
    private val database: VeneraDatabase,
) : CookiesStorage {
    private val mutableChanges = MutableStateFlow(0L)
    val changes: StateFlow<Long> = mutableChanges.asStateFlow()

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
        if (cookie.name.isBlank()) return
        val requestHost = requestUrl.host.lowercase()
        val hostOnly = cookie.domain.isNullOrBlank()
        val domain =
            if (hostOnly) {
                requestHost
            } else {
                cookie.domain
                    .orEmpty()
                    .trim()
                    .trimStart('.')
                    .lowercase()
            }
        if (domain.isBlank() || (!hostOnly && !domainMatches(requestHost, domain))) return
        val value =
            cookie.copy(
                domain = domain,
                path = cookie.path?.takeIf { path -> path.startsWith('/') } ?: defaultCookiePath(requestUrl),
            )
        val now = Clock.System.now().toEpochMilliseconds()
        val expiresAt = value.expires?.timestamp ?: value.maxAge?.let { now + it * 1_000L }

        if (value.value.isEmpty() || (expiresAt != null && expiresAt <= now)) {
            database.cookiesQueries.deleteCookie(
                name = value.name,
                domain = domain,
                path = value.path.orEmpty(),
            )
            mutableChanges.value += 1
            return
        }

        database.cookiesQueries.upsertCookie(
            name = value.name,
            value_ = value.value,
            encoding = value.encoding.name,
            domain = domain,
            path = value.path.orEmpty(),
            expires_at = expiresAt,
            secure = value.secure.toLong(),
            http_only = value.httpOnly.toLong(),
            host_only = hostOnly.toLong(),
        )
        mutableChanges.value += 1
    }

    override suspend fun get(requestUrl: Url): List<Cookie> {
        val now = Clock.System.now().toEpochMilliseconds()
        database.cookiesQueries.deleteExpiredCookies(now)
        return database.cookiesQueries
            .selectCookies()
            .executeAsList()
            .mapNotNull { stored ->
                if (stored.host_only != 0L && !stored.domain.equals(requestUrl.host, ignoreCase = true)) {
                    return@mapNotNull null
                }
                stored.toKtorCookie().takeIf { cookie -> cookie.matches(requestUrl) }
            }
    }

    fun deleteForUrl(url: Url) {
        val host = url.host.lowercase()
        database.cookiesQueries
            .selectCookies()
            .executeAsList()
            .filter { stored ->
                if (stored.host_only != 0L) {
                    stored.domain.equals(host, ignoreCase = true)
                } else {
                    domainMatches(host, stored.domain)
                }
            }.forEach { stored ->
                database.cookiesQueries.deleteCookie(stored.name, stored.domain, stored.path)
            }
        mutableChanges.value += 1
    }

    fun clear() {
        database.cookiesQueries.clearCookies()
        mutableChanges.value += 1
    }

    fun allNow(): List<StoredCookie> =
        database.cookiesQueries.selectCookies().executeAsList().map { cookie ->
            StoredCookie(
                name = cookie.name,
                value = cookie.value_,
                encoding = cookie.encoding,
                domain = cookie.domain,
                path = cookie.path,
                expiresAt = cookie.expires_at,
                secure = cookie.secure != 0L,
                httpOnly = cookie.http_only != 0L,
                hostOnly = cookie.host_only != 0L,
            )
        }

    fun replaceAll(cookies: List<StoredCookie>) {
        database.transaction {
            database.cookiesQueries.clearCookies()
            cookies.forEach { cookie ->
                database.cookiesQueries.upsertCookie(
                    name = cookie.name,
                    value_ = cookie.value,
                    encoding = cookie.encoding,
                    domain = cookie.domain,
                    path = cookie.path,
                    expires_at = cookie.expiresAt,
                    secure = cookie.secure.toLong(),
                    http_only = cookie.httpOnly.toLong(),
                    host_only = cookie.hostOnly.toLong(),
                )
            }
        }
        mutableChanges.value += 1
    }

    override fun close() = Unit
}

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val encoding: String,
    val domain: String,
    val path: String,
    val expiresAt: Long? = null,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false,
)

private fun DatabaseCookie.toKtorCookie(): Cookie =
    Cookie(
        name = name,
        value = value_,
        encoding = runCatching { CookieEncoding.valueOf(encoding) }.getOrDefault(CookieEncoding.URI_ENCODING),
        expires = expires_at?.let(::GMTDate),
        domain = domain,
        path = path,
        secure = secure != 0L,
        httpOnly = http_only != 0L,
    )

private fun Boolean.toLong(): Long = if (this) 1L else 0L

private fun defaultCookiePath(url: Url): String {
    val path = url.encodedPath
    if (!path.startsWith('/') || path.count { character -> character == '/' } <= 1) return "/"
    return path.substringBeforeLast('/').ifBlank { "/" }
}

private fun domainMatches(
    host: String,
    domain: String,
): Boolean {
    val normalizedHost = host.trimEnd('.').lowercase()
    val normalizedDomain =
        domain
            .trim()
            .trimStart('.')
            .trimEnd('.')
            .lowercase()
    return normalizedHost == normalizedDomain ||
        (!normalizedHost.isIpLiteral() && normalizedHost.endsWith(".$normalizedDomain"))
}

private fun String.isIpLiteral(): Boolean {
    if (':' in this) return true
    val parts = split('.')
    return parts.size == 4 && parts.all { part -> part.toIntOrNull() in 0..255 }
}
