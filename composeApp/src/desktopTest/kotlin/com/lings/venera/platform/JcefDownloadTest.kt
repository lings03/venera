package com.lings.venera.platform

import dev.datlag.kcef.Platform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JcefDownloadTest {
    @Test
    fun selectsTrustedRuntimeForTheHostOnly() {
        val windows = "jbr_jcef-21.0.13.1-windows-x64-b1163.136.tar.gz"
        val mac = "jbr_jcef-21.0.13.1-osx-aarch64-b1163.136.tar.gz"
        val base = "https://cache-redirector.jetbrains.com/intellij-jbr/"
        val html =
            """
            <a href="https://other.example/$windows">untrusted</a>
            <a href="$base${windows.replace("jbr_", "jbrsdk_")}">SDK</a>
            <a href="$base$mac.checksum">checksum</a>
            <a href="$base$windows">Windows</a>
            <a href="$base$mac">macOS</a>
            """.trimIndent()
        val win64 = Platform.OSInfo(Platform.OS.WINDOWS("Windows"), Platform.ARCH.AMD64("amd64"))
        val armMac = Platform.OSInfo(Platform.OS.MACOSX("Mac OS X"), Platform.ARCH.ARM64("aarch64"))
        assertEquals(base + windows, jcefArchiveFromPage(html, win64).toString())
        assertEquals(base + mac, jcefArchiveFromPage(html, armMac).toString())
        assertFailsWith<IllegalStateException> { jcefArchiveFromPage(html.substringBefore("Windows"), armMac) }
    }
}
