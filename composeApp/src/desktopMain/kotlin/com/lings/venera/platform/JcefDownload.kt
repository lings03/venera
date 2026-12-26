package com.lings.venera.platform

import com.lings.venera.core.AppLogger
import dev.datlag.kcef.KCEFBuilder
import dev.datlag.kcef.Platform
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Url
import io.ktor.http.isSuccess
import org.jsoup.Jsoup

private const val JBR_RELEASES = "https://github.com/JetBrains/JetBrainsRuntime/releases"

// KCEF invokes the transform only when a runtime actually needs to be downloaded.
internal suspend fun resolveJcefDownload(client: HttpClient, response: HttpResponse): Url {
    if (response.status.isSuccess()) {
        return KCEFBuilder.Download.Transform.GitHub
            .transform(client, response)
    }
    AppLogger.info("WebView", "GitHub API returned HTTP ${response.status.value}, using the runtime release page")
    val page = client.get("$JBR_RELEASES/latest")
    check(page.status.isSuccess()) { "Runtime release page returned HTTP ${page.status.value}" }
    return jcefArchiveFromPage(page.bodyAsText(), Platform.getCurrentPlatform())
}

internal fun jcefArchiveFromPage(html: String, platform: Platform.OSInfo): Url {
    val os =
        when {
            platform.os.isMacOSX -> "osx"
            platform.os.isWindows -> "windows"
            platform.os.isLinux -> "linux"
            else -> error("Unsupported browser platform: ${platform.os}")
        }
    val arch =
        when {
            platform.arch.isAMD64 -> "x64"
            platform.arch.isARM64 -> "aarch64"
            else -> error("Unsupported browser architecture: ${platform.arch}")
        }
    // The release body links SDKs, debug symbols, checksums and other platforms alongside JBR.
    val archive = Regex("""jbr_jcef-[0-9.]+-$os-$arch-b[0-9.]+\.tar\.gz""")
    val link =
        Jsoup
            .parse(html, "$JBR_RELEASES/latest")
            .select("a[href]")
            .asSequence()
            .map { it.absUrl("href") }
            .firstOrNull { url ->
                url.startsWith("https://cache-redirector.jetbrains.com/intellij-jbr/") &&
                    archive.matches(url.substringAfterLast('/'))
            }
    return Url(checkNotNull(link) { "No JCEF runtime for $os-$arch in the latest JetBrains release" })
}
