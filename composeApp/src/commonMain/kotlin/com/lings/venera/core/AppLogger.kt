package com.lings.venera.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import okio.BufferedSink
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import kotlin.time.Clock
import kotlin.time.Instant

enum class LogLevel {
    Error,
    Warning,
    Info,
}

@Serializable
data class LogEntry(
    val level: LogLevel,
    val tag: String,
    val message: String,
    val timestamp: Long,
)

object AppLogger {
    private const val MAX_ENTRIES = 1_000
    private const val MAX_MESSAGE_LENGTH = 3_000
    private var lengthLimitEnabled = true
    private var persistentPath: String? = null
    private val persistentLogLock = Any()
    private var persistentLogWriter: BufferedSink? = null

    @Volatile
    private var platformOutputEnabled = true

    private val mutableEntries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = mutableEntries.asStateFlow()

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        append(LogLevel.Error, tag, format(message, throwable))
    }

    fun warning(tag: String, message: String, throwable: Throwable? = null) {
        append(LogLevel.Warning, tag, format(message, throwable))
    }

    fun info(tag: String, message: String) {
        append(LogLevel.Info, tag, message)
    }

    fun clear() {
        mutableEntries.value = emptyList()
    }

    fun configurePersistentFile(path: String) {
        if (persistentPath == path) return
        persistentPath = path
        configurePersistentLogFile(path)
        mutableEntries.value.forEach(::persistLog)
    }

    fun closePersistentFile() {
        persistentPath = null
        synchronized(persistentLogLock) { closePersistentWriter() }
    }

    fun disableLengthLimitForSession() {
        lengthLimitEnabled = false
    }

    fun mutePlatformOutputForSession() {
        platformOutputEnabled = false
    }

    private fun append(level: LogLevel, tag: String, message: String) {
        val content =
            if (lengthLimitEnabled && message.length > MAX_MESSAGE_LENGTH) {
                message.take(MAX_MESSAGE_LENGTH) + "..."
            } else {
                message
            }
        val entry =
            LogEntry(
                level = level,
                tag = tag,
                message = content,
                timestamp = Clock.System.now().toEpochMilliseconds(),
            )
        mutableEntries.update { current ->
            if (!lengthLimitEnabled || current.size < MAX_ENTRIES) {
                current + entry
            } else {
                buildList(MAX_ENTRIES) {
                    addAll(current.subList(current.size - MAX_ENTRIES + 1, current.size))
                    add(entry)
                }
            }
        }
        persistLog(entry)
        if (platformOutputEnabled) platformLog(level, tag, content)
    }

    private fun configurePersistentLogFile(path: String) {
        synchronized(persistentLogLock) {
            closePersistentWriter()
            runCatching {
                val target = path.toPath()
                target.parent?.let { parent -> FileSystem.SYSTEM.createDirectories(parent) }
                persistentLogWriter = FileSystem.SYSTEM.sink(target).buffer()
            }.onFailure { throwable ->
                platformLog(
                    LogLevel.Warning,
                    "Log",
                    "Could not open the persistent log file: ${throwable.message}",
                )
            }
        }
    }

    private fun persistLog(entry: LogEntry) {
        synchronized(persistentLogLock) {
            val writer = persistentLogWriter ?: return
            runCatching {
                writer.writeUtf8(Instant.fromEpochMilliseconds(entry.timestamp).toString())
                writer.writeUtf8(" ")
                writer.writeUtf8(entry.level.name.uppercase())
                writer.writeUtf8(" [")
                writer.writeUtf8(entry.tag)
                writer.writeUtf8("] ")
                writer.writeUtf8(entry.message)
                writer.writeUtf8("\n")
                writer.flush()
            }.onFailure { throwable ->
                closePersistentWriter()
                platformLog(
                    LogLevel.Warning,
                    "Log",
                    "Could not write the persistent log file: ${throwable.message}",
                )
            }
        }
    }

    private fun closePersistentWriter() {
        runCatching { persistentLogWriter?.close() }.onFailure { throwable ->
            platformLog(LogLevel.Warning, "Log", "Could not close the persistent log file: ${throwable.message}")
        }
        persistentLogWriter = null
    }

    private fun format(message: String, throwable: Throwable?): String =
        buildString {
            append(message)
            if (throwable != null) {
                append('\n')
                append(throwable.stackTraceToString())
            }
        }
}

expect fun platformLog(level: LogLevel, tag: String, message: String)
