package com.lings.venera.network

import com.lings.venera.core.AppLogger
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.settings.AppSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.http.HttpHeaders
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URI
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

internal fun createPlatformHttpClient(
    settings: AppSettings,
    cookieStorage: DatabaseCookieStorage,
): HttpClient =
    HttpClient(OkHttp) {
        expectSuccess = false
        followRedirects = true
        engine {
            config {
                configureProxy(settings.proxy)
                configureDns(settings)
                configureTls(settings)
            }
        }
        install(ContentEncoding) {
            gzip()
            deflate()
        }
        install(HttpCookies) { storage = cookieStorage }
        install(HttpTimeout) {
            connectTimeoutMillis = 30_000
            requestTimeoutMillis = 60_000
            socketTimeoutMillis = 60_000
        }
        install(UserAgent) {
            agent = DEFAULT_USER_AGENT
        }
        install(Logging) {
            level = LogLevel.HEADERS
            sanitizeHeader { header ->
                header.equals(HttpHeaders.Authorization, ignoreCase = true) ||
                    header.equals(HttpHeaders.Cookie, ignoreCase = true) ||
                    header.equals(HttpHeaders.SetCookie, ignoreCase = true) ||
                    header.equals(HttpHeaders.ProxyAuthorization, ignoreCase = true)
            }
            logger =
                object : Logger {
                    override fun log(message: String) {
                        AppLogger.info("Network", message)
                    }
                }
        }
    }

private fun OkHttpClient.Builder.configureProxy(value: String) {
    val normalized = value.trim()
    if (normalized.isEmpty() || normalized.equals("system", ignoreCase = true)) return
    if (normalized.equals("direct", ignoreCase = true) || normalized.equals("none", ignoreCase = true)) {
        proxy(Proxy.NO_PROXY)
        return
    }
    val uri = runCatching { URI(if (normalized.contains("://")) normalized else "http://$normalized") }.getOrNull()
    val host = uri?.host
    val type = if (uri?.scheme.equals("socks", ignoreCase = true)) Proxy.Type.SOCKS else Proxy.Type.HTTP
    val port = uri?.port?.takeIf { it > 0 } ?: if (type == Proxy.Type.SOCKS) 1_080 else 8080
    if (!host.isNullOrBlank()) {
        proxy(Proxy(type, InetSocketAddress(host, port)))
        uri.userInfo?.takeIf(String::isNotBlank)?.let { userInfo ->
            val username = userInfo.substringBefore(':')
            val password = userInfo.substringAfter(':', "")
            proxyAuthenticator { _, response ->
                response.request
                    .newBuilder()
                    .header(HttpHeaders.ProxyAuthorization, Credentials.basic(username, password))
                    .build()
            }
        }
    } else {
        AppLogger.warning("Network", "Ignored invalid proxy setting: $value")
    }
}

private fun OkHttpClient.Builder.configureDns(settings: AppSettings) {
    if (!settings.enableDnsOverrides || settings.dnsOverrides.isEmpty()) return
    dns(
        object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val override = settings.dnsOverrides[hostname] ?: return Dns.SYSTEM.lookup(hostname)
                return runCatching { listOf(InetAddress.getByName(override)) }
                    .onFailure { throwable ->
                        AppLogger.warning("Network", "Failed to resolve DNS override: $hostname=$override", throwable)
                    }.getOrElse { Dns.SYSTEM.lookup(hostname) }
            }
        },
    )
}

private fun OkHttpClient.Builder.configureTls(settings: AppSettings) {
    if (!settings.ignoreBadCertificate && settings.sni) return
    val trustManager = if (settings.ignoreBadCertificate) unsafeTrustManager() else systemTrustManager()
    val sslContext = SSLContext.getInstance("TLS")
    sslContext.init(null, arrayOf(trustManager), SecureRandom())
    val socketFactory =
        if (settings.sni) {
            sslContext.socketFactory
        } else {
            NoSniSocketFactory(sslContext.socketFactory)
        }
    sslSocketFactory(socketFactory, trustManager)
    if (settings.ignoreBadCertificate) hostnameVerifier { _, _ -> true }
}

private fun unsafeTrustManager(): X509TrustManager =
    object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            require(!chain.isNullOrEmpty()) { "The client certificate chain is empty" }
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            require(!chain.isNullOrEmpty()) { "The server certificate chain is empty" }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

private fun systemTrustManager(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().single()
}

private class NoSniSocketFactory(
    private val delegate: SSLSocketFactory,
) : SSLSocketFactory() {
    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket =
        delegate.createSocket(socket, host, port, autoClose).withoutSni()

    override fun createSocket(host: String, port: Int): Socket = delegate.createSocket(host, port).withoutSni()

    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        delegate.createSocket(host, port, localHost, localPort).withoutSni()

    override fun createSocket(host: InetAddress, port: Int): Socket = delegate.createSocket(host, port).withoutSni()

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = delegate.createSocket(address, port, localAddress, localPort).withoutSni()

    private fun Socket.withoutSni(): Socket =
        apply {
            if (this is SSLSocket) {
                sslParameters = sslParameters.apply { serverNames = emptyList() }
            }
        }
}

private const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
