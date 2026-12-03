package com.lings.venera.core

import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContains

class AppLoggerTest {
    @Test
    fun persistsSessionLogsImmediately() {
        val directory = Files.createTempDirectory("venera-log-test")
        val file = directory.resolve("logs.txt")
        try {
            AppLogger.closePersistentFile()
            AppLogger.clear()
            AppLogger.configurePersistentFile(file.toString())

            AppLogger.warning("Test", "recoverable failure")

            val content = file.readText()
            assertContains(content, "WARNING [Test] recoverable failure")
        } finally {
            AppLogger.closePersistentFile()
            directory.toFile().deleteRecursively()
        }
    }
}
