package com.lings.venera.network

import com.lings.venera.core.AppLogger
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.settings.AppSettings
import com.lings.venera.source.SourceUiController
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NetworkRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val textBody: String? = null,
    val timeoutMillis: Long? = null,
    val isWebDav: Boolean = false,
    /** Fails the request when the response headers have not arrived in time. Only [NetworkClient.request] uses it. */
    val responseHeaderTimeoutMillis: Long? = null,
) {
    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is NetworkRequest &&
                    url == other.url &&
                    method == other.method &&
                    headers == other.headers &&
                    body.contentEquals(other.body) &&
                    textBody == other.textBody &&
                    timeoutMillis == other.timeoutMillis &&
                    isWebDav == other.isWebDav &&
                    responseHeaderTimeoutMillis == other.responseHeaderTimeoutMillis
            )

    override fun hashCode(): Int {
        var result = url.hashCode()
        result = 31 * result + method.hashCode()
        result = 31 * result + headers.hashCode()
        result = 31 * result + body.contentHashCode()
        result = 31 * result + textBody.hashCode()
        result = 31 * result + timeoutMillis.hashCode()
        result = 31 * result + isWebDav.hashCode()
        result = 31 * result + responseHeaderTimeoutMillis.hashCode()
        return result
    }
}

data class NetworkResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
    val finalUrl: String? = null,
) {
    override fun equals(other: Any?): Boolean =
        this === other ||
            (
                other is NetworkResponse &&
                    status == other.status &&
                    headers == other.headers &&
                    finalUrl == other.finalUrl &&
                    body.contentEquals(other.body)
            )

    override fun hashCode(): Int {
        var result = status
        result = 31 * result + headers.hashCode()
        result = 31 * result + body.contentHashCode()
        result = 31 * result + finalUrl.hashCode()
        return result
    }
}

data class NetworkStreamResponse(
    val status: Int,
    val headers: Map<String, String>,
    val totalBytes: Long?,
)

class NetworkClient(
    private val cookieStorage: DatabaseCookieStorage,
    initialSettings: AppSettings,
    private val sourceUiController: SourceUiController? = null,
    initialWebViewUserAgent: String? = null,
) : AutoCloseable {
    private val mutex = Mutex()
    private var settings = initialSettings
    private var clients: ClientGeneration? = null

    @Volatile
    private var closed = false

    @Volatile
    private var webViewUserAgent = initialWebViewUserAgent?.takeIf(String::isNotBlank)

    suspend fun updateSettings(value: AppSettings) {
        mutex.withLock {
            if (
                settings.proxy == value.proxy &&
                settings.ignoreBadCertificate == value.ignoreBadCertificate &&
                settings.sni == value.sni &&
                settings.enableDnsOverrides == value.enableDnsOverrides &&
                settings.dnsOverrides == value.dnsOverrides
            ) {
                settings = value
                return@withLock
            }
            val oldClients = clients
            if (oldClients == null) {
                settings = value
                return@withLock
            }
            val newClients = createClients(value)
            settings = value
            clients = newClients
            oldClients.retired = true
            if (oldClients.activeRequests == 0) oldClients.close()
        }
    }

    suspend fun request(request: NetworkRequest): NetworkResponse = request(request, allowWebVerification = true)

    fun setWebViewUserAgent(value: String?) {
        webViewUserAgent = value?.takeIf(String::isNotBlank)
    }

    private suspend fun request(
        request: NetworkRequest,
        allowWebVerification: Boolean,
    ): NetworkResponse {
        val result =
            withClient(request) { currentClient ->
                val headerTimeout = request.responseHeaderTimeoutMillis
                if (headerTimeout == null) {
                    execute(currentClient, request).toNetworkResponse()
                } else {
                    withResponseHeaderTimeout(request.url, headerTimeout) { onHeaders ->
                        currentClient.prepareRequest(request.url) { configure(request) }.execute { response ->
                            onHeaders()
                            response.toNetworkResponse()
                        }
                    }
                }
            }
        if (result.isCloudflareChallenge()) {
            val verified =
                allowWebVerification && sourceUiController?.verifyWeb(request.url) == true
            if (verified) return request(request, allowWebVerification = false)
            throw CloudflareChallengeException(request.url)
        }
        return result
    }

    suspend fun stream(
        request: NetworkRequest,
        onResponse: suspend (NetworkStreamResponse) -> Unit,
        onBytes: suspend (buffer: ByteArray, byteCount: Int) -> Unit,
    ): NetworkStreamResponse = stream(request, allowWebVerification = true, onResponse, onBytes)

    private suspend fun stream(
        request: NetworkRequest,
        allowWebVerification: Boolean,
        onResponse: suspend (NetworkStreamResponse) -> Unit,
        onBytes: suspend (buffer: ByteArray, byteCount: Int) -> Unit,
    ): NetworkStreamResponse {
        var cloudflareChallenge = false
        val result =
            withClient(request) { currentClient ->
                val response = execute(currentClient, request)
                val headers =
                    response.headers.entries().associate { (name, values) ->
                        name to values.joinToString(",")
                    }
                val current =
                    NetworkStreamResponse(
                        status = response.status.value,
                        headers = headers,
                        totalBytes = headers.contentLength(),
                    )
                if (current.isCloudflareChallenge()) {
                    response.bodyAsBytes()
                    cloudflareChallenge = true
                } else {
                    onResponse(current)
                    val channel = response.bodyAsChannel()
                    val buffer = ByteArray(NETWORK_BUFFER_SIZE)
                    while (!channel.isClosedForRead) {
                        val count = channel.readAvailable(buffer, 0, buffer.size)
                        if (count < 0) break
                        if (count > 0) onBytes(buffer, count)
                    }
                }
                current
            }
        if (cloudflareChallenge) {
            val verified =
                allowWebVerification && sourceUiController?.verifyWeb(request.url) == true
            if (verified) return stream(request, false, onResponse, onBytes)
            throw CloudflareChallengeException(request.url)
        }
        return result
    }

    private suspend fun <T> withClient(
        request: NetworkRequest,
        block: suspend (HttpClient) -> T,
    ): T {
        val (generation, currentClient) =
            mutex.withLock {
                check(!closed) { "Network client is closed" }
                val generation = clients ?: createClients(settings).also { clients = it }
                generation.activeRequests++
                val currentClient =
                    if (request.isWebDav && !settings.webdavProxyEnabled) {
                        generation.direct
                    } else {
                        generation.configured
                    }
                generation to currentClient
            }
        return try {
            block(currentClient)
        } finally {
            mutex.withLock {
                generation.activeRequests--
                check(generation.activeRequests >= 0)
                if (generation.retired && generation.activeRequests == 0) generation.close()
            }
        }
    }

    private suspend fun execute(
        currentClient: HttpClient,
        request: NetworkRequest,
    ): HttpResponse = currentClient.request(request.url) { configure(request) }

    private fun HttpRequestBuilder.configure(request: NetworkRequest) {
        method = HttpMethod.parse(request.method.uppercase())
        request.headers.forEach { (name, value) ->
            if (name.equals("Accept-Encoding", ignoreCase = true)) {
                supportedAcceptEncoding(value)?.let { encoding -> header(name, encoding) }
            } else {
                header(name, value)
            }
        }
        if (request.headers.keys.none { name -> name.equals("User-Agent", ignoreCase = true) }) {
            webViewUserAgent?.let { value -> header("User-Agent", value) }
        }
        request.timeoutMillis?.let { timeoutMillis ->
            timeout {
                requestTimeoutMillis = timeoutMillis
                socketTimeoutMillis = timeoutMillis
            }
        }
        when {
            request.body != null -> setBody(request.body)
            request.textBody != null -> setBody(request.textBody)
        }
    }

    private fun createClients(settings: AppSettings): ClientGeneration {
        val configured = createPlatformHttpClient(settings, cookieStorage)
        val direct =
            try {
                createPlatformHttpClient(settings.copy(proxy = "direct"), cookieStorage)
            } catch (throwable: Throwable) {
                configured.close()
                throw throwable
            }
        return ClientGeneration(configured, direct)
    }

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String = request(NetworkRequest(url = url, headers = headers)).body.decodeToString().removePrefix("\uFEFF")

    suspend fun setCookies(
        url: String,
        cookies: List<io.ktor.http.Cookie>,
    ) {
        val parsedUrl = Url(url)
        cookies.forEach { cookie -> cookieStorage.addCookie(parsedUrl, cookie) }
    }

    suspend fun getCookies(url: String): List<io.ktor.http.Cookie> = cookieStorage.get(Url(url))

    fun deleteCookies(url: String) {
        runCatching { cookieStorage.deleteForUrl(Url(url)) }
            .onFailure { throwable ->
                AppLogger.warning("Network", "Failed to delete cookies for $url", throwable)
            }
    }

    override fun close() {
        if (closed) return
        closed = true
        clients?.close()
        clients = null
    }
}

private class ClientGeneration(
    val configured: HttpClient,
    val direct: HttpClient,
) {
    var activeRequests: Int = 0
    var retired: Boolean = false
    private var closed: Boolean = false

    fun close() {
        if (closed) return
        closed = true
        configured.close()
        direct.close()
    }
}

class ResponseHeaderTimeoutException(
    val url: String,
    val timeoutMillis: Long,
) : IllegalStateException("No response headers within ${timeoutMillis / 1_000L} s: $url")

/**
 * Runs [block] and fails with [ResponseHeaderTimeoutException] unless it calls `onHeaders` within
 * [timeoutMillis]. The failure cancels the in-flight call. It is not a [kotlinx.coroutines.CancellationException],
 * so callers treat it as an ordinary, retryable request failure.
 */
internal suspend fun <T> withResponseHeaderTimeout(
    url: String,
    timeoutMillis: Long,
    block: suspend (onHeaders: () -> Unit) -> T,
): T =
    coroutineScope {
        val headersArrived = CompletableDeferred<Unit>()
        val watchdog =
            launch {
                delay(timeoutMillis)
                if (!headersArrived.isCompleted) throw ResponseHeaderTimeoutException(url, timeoutMillis)
            }
        try {
            block {
                headersArrived.complete(Unit)
                watchdog.cancel()
            }
        } finally {
            watchdog.cancel()
        }
    }

private suspend fun HttpResponse.toNetworkResponse(): NetworkResponse =
    NetworkResponse(
        status = status.value,
        headers = headers.entries().associate { (name, values) -> name to values.joinToString(",") },
        body = bodyAsBytes(),
        finalUrl = call.request.url.toString(),
    )

class CloudflareChallengeException(
    val url: String,
) : IllegalStateException("Cloudflare verification required: $url")

private fun NetworkResponse.isCloudflareChallenge(): Boolean =
    status == 403 &&
        headers.entries.any { (name, value) ->
            name.equals("cf-mitigated", ignoreCase = true) && value.contains("challenge", ignoreCase = true)
        }

private fun NetworkStreamResponse.isCloudflareChallenge(): Boolean =
    status == 403 &&
        headers.entries.any { (name, value) ->
            name.equals("cf-mitigated", ignoreCase = true) && value.contains("challenge", ignoreCase = true)
        }

private fun Map<String, String>.contentLength(): Long? {
    entries
        .firstOrNull { (name, _) -> name.equals("content-range", ignoreCase = true) }
        ?.value
        ?.substringAfterLast('/')
        ?.trim()
        ?.toLongOrNull()
        ?.let { return it }
    return entries
        .firstOrNull { (name, _) -> name.equals("content-length", ignoreCase = true) }
        ?.value
        ?.trim()
        ?.toLongOrNull()
}

private fun supportedAcceptEncoding(value: String): String? =
    value
        .split(',')
        .map(String::trim)
        .filter { encoding ->
            encoding.substringBefore(';').trim().lowercase() in SUPPORTED_CONTENT_ENCODINGS
        }.joinToString(", ")
        .takeIf(String::isNotBlank)

private const val NETWORK_BUFFER_SIZE = 64 * 1024
private val SUPPORTED_CONTENT_ENCODINGS = setOf("gzip", "deflate", "identity")
