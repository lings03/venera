package com.lings.venera.settings

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import kotlin.random.Random

class AuthStore(
    private val fileSystem: FileSystem,
    private val dataDirectory: Path,
) {
    private val file = dataDirectory / "auth.json"
    private val tempFile = dataDirectory / "auth.json.tmp"
    private val backupFile = dataDirectory / "auth.json.bak"
    private val mutex = Mutex()

    @Volatile
    private var data = JsonObject(emptyMap())

    val hasPin: Boolean
        get() = data.hasStoredPin()

    suspend fun load() =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val primaryLoaded = fileSystem.exists(file) && loadFrom(file)
                if (!primaryLoaded && fileSystem.exists(backupFile) && loadFrom(backupFile)) {
                    AppLogger.warning("Auth", "Recovered auth.json from its backup")
                    runCatching {
                        fileSystem.createDirectories(dataDirectory)
                        fileSystem.write(tempFile) { writeUtf8(data.toString()) }
                        replaceRecoveredFileSafely(fileSystem, tempFile, file)
                    }.onFailure { throwable ->
                        AppLogger.warning("Auth", "Could not restore the primary auth file", throwable)
                    }
                }
            }
        }

    suspend fun importFrom(path: Path): Boolean =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (!fileSystem.exists(path) || !loadFrom(path)) return@withLock false
                saveLocked()
                true
            }
        }

    fun verifyPin(pin: String): Boolean {
        val hash = data.string("pinHash") ?: return false
        val salt = data.string("pinSalt").orEmpty()
        return hash == (salt + pin).encodeUtf8().sha256().hex()
    }

    suspend fun setPin(pin: String) =
        withContext(Dispatchers.Default) {
            require(pin.length >= 4) { "PIN must contain at least four characters" }
            mutex.withLock {
                val salt =
                    Random
                        .nextBytes(
                            8,
                        ).joinToString("") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
                data =
                    JsonObject(
                        data +
                            mapOf(
                                "pinHash" to JsonPrimitive((salt + pin).encodeUtf8().sha256().hex()),
                                "pinSalt" to JsonPrimitive(salt),
                            ),
                    )
                saveLocked()
            }
        }

    suspend fun clearPin() =
        withContext(Dispatchers.Default) {
            mutex.withLock {
                data = JsonObject(data - "pinHash" - "pinSalt")
                saveLocked()
            }
        }

    private fun saveLocked() {
        fileSystem.createDirectories(dataDirectory)
        fileSystem.write(tempFile) { writeUtf8(data.toString()) }
        replaceFileSafely(fileSystem, tempFile, file, backupFile)
    }

    private fun loadFrom(path: Path): Boolean =
        runCatching {
            data = AppJson.parseToJsonElement(fileSystem.read(path) { readUtf8() }) as JsonObject
        }.onFailure { throwable ->
            data = JsonObject(emptyMap())
            AppLogger.warning("Auth", "Failed to load ${path.name}", throwable)
        }.isSuccess
}

internal fun JsonObject.hasStoredPin(): Boolean = string("pinHash")?.length == 64

private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
