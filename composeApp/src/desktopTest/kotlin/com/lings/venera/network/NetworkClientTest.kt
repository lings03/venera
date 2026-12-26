package com.lings.venera.network

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.data.db.VeneraDatabase
import com.lings.venera.settings.AppSettings
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class NetworkClientTest {
    @Test
    fun responseExposesTheDestinationOfALatestReleaseRedirect() =
        runBlocking {
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val client = NetworkClient(DatabaseCookieStorage(database.database), AppSettings())
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val base = "http://127.0.0.1:${server.address.port}"
            server.createContext("/latest") { exchange ->
                exchange.responseHeaders.add("Location", "/tag/v2.0.3")
                exchange.sendResponseHeaders(302, -1)
                exchange.close()
            }
            server.createContext("/tag/v2.0.3") { exchange ->
                exchange.sendResponseHeaders(200, -1)
                exchange.close()
            }
            server.start()
            try {
                val response = client.request(NetworkRequest("$base/latest"))
                assertEquals("$base/tag/v2.0.3", response.finalUrl)
            } finally {
                server.stop(0)
                client.close()
                database.close()
            }
        }

    @Test
    fun keepsInFlightStreamsAliveWhenTransportSettingsChange() =
        runBlocking {
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val client = NetworkClient(DatabaseCookieStorage(database.database), AppSettings())
            val firstChunkWritten = CountDownLatch(1)
            val releaseFinalChunk = CountDownLatch(1)
            val executor = Executors.newSingleThreadExecutor()
            val expected = ByteArray(256 * 1_024) { index -> (index * 17).toByte() }
            val server =
                HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                    createContext("/stream") { exchange ->
                        exchange.sendResponseHeaders(200, expected.size.toLong())
                        exchange.responseBody.use { body ->
                            body.write(expected, 0, expected.size / 2)
                            body.flush()
                            firstChunkWritten.countDown()
                            releaseFinalChunk.await(10, TimeUnit.SECONDS)
                            body.write(expected, expected.size / 2, expected.size - expected.size / 2)
                        }
                    }
                    this.executor = executor
                    start()
                }
            try {
                val received = ByteArrayOutputStream(expected.size)
                val result =
                    async(Dispatchers.IO) {
                        client.stream(
                            NetworkRequest("http://127.0.0.1:${server.address.port}/stream"),
                            onResponse = { response -> assertEquals(expected.size.toLong(), response.totalBytes) },
                            onBytes = { buffer, byteCount -> received.write(buffer, 0, byteCount) },
                        )
                    }
                assertTrue(
                    withContext(Dispatchers.IO) { firstChunkWritten.await(10, TimeUnit.SECONDS) },
                    "The test server did not receive a request",
                )

                client.updateSettings(AppSettings(ignoreBadCertificate = true))
                releaseFinalChunk.countDown()
                withTimeout(10_000.milliseconds) { result.await() }

                assertContentEquals(expected, received.toByteArray())
            } finally {
                releaseFinalChunk.countDown()
                server.stop(0)
                executor.shutdownNow()
                client.close()
                database.close()
            }
        }

    @Test
    fun responseHeaderTimeoutOnlyCoversTheWaitForHeaders() =
        runBlocking {
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val client = NetworkClient(DatabaseCookieStorage(database.database), AppSettings())
            val executor = Executors.newFixedThreadPool(4)
            val release = CountDownLatch(1)
            val body = ByteArray(1_024) { index -> index.toByte() }
            val server =
                HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                    createContext("/silent") { exchange ->
                        release.await(10, TimeUnit.SECONDS)
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { it.write(body) }
                    }
                    createContext("/slow-body") { exchange ->
                        exchange.sendResponseHeaders(200, body.size.toLong())
                        exchange.responseBody.use { output ->
                            output.write(body, 0, 10)
                            output.flush()
                            Thread.sleep(600)
                            output.write(body, 10, body.size - 10)
                        }
                    }
                    this.executor = executor
                    start()
                }
            val base = "http://127.0.0.1:${server.address.port}"
            try {
                val started = System.nanoTime()
                val error =
                    assertFailsWith<ResponseHeaderTimeoutException> {
                        client.request(NetworkRequest("$base/silent", responseHeaderTimeoutMillis = 300))
                    }
                assertEquals(300L, error.timeoutMillis)
                assertTrue((System.nanoTime() - started) / 1_000_000L < 5_000L, "The timeout did not abort the call")

                // A body that streams slowly after the headers is not cut off.
                val response =
                    client.request(NetworkRequest("$base/slow-body", responseHeaderTimeoutMillis = 300))
                assertContentEquals(body, response.body)
            } finally {
                release.countDown()
                server.stop(0)
                executor.shutdownNow()
                client.close()
                database.close()
            }
        }
}
