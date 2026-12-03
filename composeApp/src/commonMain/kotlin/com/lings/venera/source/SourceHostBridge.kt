package com.lings.venera.source

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.JavaScriptRuntime
import com.lings.venera.data.SourceStateRepository
import com.lings.venera.network.NetworkClient
import com.lings.venera.network.NetworkRequest
import com.lings.venera.network.NetworkResponse
import com.lings.venera.platform.AppPlatform
import com.lings.venera.platform.PlatformServices
import com.lings.venera.settings.SettingsStore
import io.ktor.http.Cookie
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

internal class SourceHostBridge(
    private val platformServices: PlatformServices,
    private val networkClient: NetworkClient,
    private val sourceStateRepository: SourceStateRepository,
    private val settingsStore: SettingsStore,
    private val sourceUiController: SourceUiController,
    private val onLoadingCancelled: (Long) -> Unit,
) {
    private val htmlBridge = HtmlBridge()
    private var pendingSourceData: MutableMap<Pair<String, String>, String?>? = null
    private val settingDefaults = mutableMapOf<String, Map<String, JsonElement>>()
    private val reportedMissingSettings = mutableSetOf<Pair<String, String>>()
    private val computeBytecodeMutex = Mutex()
    private val computeBytecodes = linkedMapOf<String, ByteArray>()

    fun setSettingDefaults(sourceKey: String, defaults: Map<String, JsonElement>) {
        settingDefaults[sourceKey] = defaults
        reportedMissingSettings.removeAll { it.first == sourceKey }
    }

    // Source constructors and init() can write data. Keep those writes provisional until the
    // script, file, runtime registration, and metadata can be committed together.
    fun beginSourceChange() {
        check(pendingSourceData == null) { "A source change is already in progress" }
        pendingSourceData = linkedMapOf()
    }

    fun stageMissingSourceData(sourceKey: String, data: Map<String, JsonElement>) {
        val pending = checkNotNull(pendingSourceData)
        data.forEach { (key, value) ->
            if (isReservedSourceDataKey(key)) return@forEach
            val entry = sourceKey to key
            if (!pending.containsKey(entry) && sourceStateRepository.getData(sourceKey, key) == null) {
                pending[entry] = value.toJsonString()
            }
        }
    }

    fun pendingSourceChanges(sourceKey: String): Map<String, String?> {
        val changes = checkNotNull(pendingSourceData)
        require(changes.keys.all { it.first == sourceKey }) { "A source cannot change another source's data" }
        require(changes.keys.none { isReservedSourceDataKey(it.second) }) { "A source cannot change internal metadata" }
        return changes.mapKeys { it.key.second }
    }

    fun endSourceChange() {
        pendingSourceData = null
    }

    private fun readSourceData(sourceKey: String, key: String): String? {
        val staged = pendingSourceData
        val entry = sourceKey to key
        return if (staged != null &&
            staged.containsKey(entry)
        ) {
            staged[entry]
        } else {
            sourceStateRepository.getData(sourceKey, key)
        }
    }

    fun resetRuntimeState() {
        htmlBridge.clear()
        settingDefaults.clear()
        reportedMissingSettings.clear()
    }

    fun handle(rawMessage: Any?): Any? {
        val message = decodeMessage(rawMessage, asynchronous = false) ?: return null
        return try {
            when (message["method"]?.toString()) {
                "log" -> {
                    log(message)
                }

                "load_data" -> {
                    loadData(message)
                }

                "save_data" -> {
                    saveData(message)
                }

                "delete_data" -> {
                    deleteData(message)
                }

                "load_setting" -> {
                    loadSetting(message)
                }

                "isLogged" -> {
                    readSourceData(message.sourceKey(), "account") != null
                }

                "html" -> {
                    htmlBridge.handle(message)
                }

                "convert" -> {
                    CryptoBridge.convert(message)
                }

                "random" -> {
                    random(message)
                }

                "cookie" -> {
                    cookie(message)
                }

                "uuid" -> {
                    createTimeBasedUuid()
                }

                "getLocale" -> {
                    locale()
                }

                "getPlatform" -> {
                    platform()
                }

                "setClipboard" -> {
                    runBlocking {
                        platformServices.writeClipboardText(
                            message["text"]?.toString().orEmpty(),
                        )
                    }
                }

                "getClipboard" -> {
                    runBlocking { platformServices.readClipboardText() }
                }

                "UI" -> {
                    handleUi(message)
                }

                "image" -> {
                    null
                }

                else -> {
                    null
                }
            }.toJsBridgeValue()
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            if (throwable is CancellationException) throw throwable
            AppLogger.error("ComicSource", "Source bridge request failed: ${message.description()}", throwable)
            throw throwable
        }
    }

    suspend fun handleAsync(rawMessage: Any?): Any? {
        val message = decodeMessage(rawMessage, asynchronous = true) ?: return null
        return try {
            when (message["method"]?.toString()) {
                "http" -> http(message)
                "delay" -> delayMessage(message)
                "compute" -> compute(message)
                "UI" -> handleUiAsync(message)
                else -> null
            }.toJsBridgeValue()
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            if (throwable is CancellationException) throw throwable
            AppLogger.error("ComicSource", "Async source bridge request failed: ${message.description()}", throwable)
            throw throwable
        }
    }

    private fun log(message: Map<String, Any?>) {
        val tag = message["title"]?.toString() ?: "ComicSource"
        val content = message["content"]?.toString().orEmpty()
        when (message["level"]?.toString()) {
            "error" -> AppLogger.error(tag, content)
            "info" -> AppLogger.info(tag, content)
            else -> AppLogger.warning(tag, content)
        }
    }

    private fun loadData(message: Map<String, Any?>): Any? {
        require(!isReservedSourceDataKey(message.dataKey())) { "Internal source metadata is not available to scripts" }
        val value = readSourceData(message.sourceKey(), message.dataKey()) ?: return null
        return runCatching { AppJson.parseToJsonElement(value).toJvmValue() }
            .onFailure { throwable ->
                throwable.rethrowIfFatal()
                AppLogger.warning(
                    "ComicSource",
                    "Invalid persisted source data: source=${message.sourceKey()}, key=${message.dataKey()}",
                    throwable,
                )
            }.getOrNull()
    }

    private fun saveData(message: Map<String, Any?>) {
        val key = message.dataKey()
        require(key != "setting" && !isReservedSourceDataKey(key)) { "$key is not allowed to be saved" }
        val value = message["data"].toJsonElement().toJsonString()
        val staged = pendingSourceData
        if (staged == null) {
            sourceStateRepository.putData(message.sourceKey(), key, value)
        } else {
            staged[message.sourceKey() to key] = value
        }
    }

    private fun deleteData(message: Map<String, Any?>) {
        val key = message.dataKey()
        require(!isReservedSourceDataKey(key)) { "$key is not allowed to be deleted" }
        val staged = pendingSourceData
        if (staged == null) {
            sourceStateRepository.deleteData(message.sourceKey(), key)
        } else {
            staged[message.sourceKey() to key] = null
        }
    }

    private fun loadSetting(message: Map<String, Any?>): Any? {
        val sourceKey = message.sourceKey()
        val settingKey = message["setting_key"]?.toString().orEmpty()
        val stored = readSourceData(sourceKey, "settings")
        val storedValue =
            runCatching {
                (stored?.let(AppJson::parseToJsonElement) as? JsonObject)?.get(settingKey)
            }.onFailure { throwable ->
                throwable.rethrowIfFatal()
                AppLogger.warning(
                    "ComicSource",
                    "Invalid persisted source settings: source=$sourceKey, key=$settingKey",
                    throwable,
                )
            }.getOrNull()
        val value =
            storedValue?.takeUnless { it is JsonNull }
                ?: settingDefaults[sourceKey]?.get(settingKey)?.takeUnless { it is JsonNull }
        if (value == null) {
            // Upstream threw here; returning null lets sources fall back to their own defaults.
            if (reportedMissingSettings.add(sourceKey to settingKey)) {
                AppLogger.warning(
                    "ComicSource",
                    "Setting not found for source $sourceKey: $settingKey (no stored value or declared default)",
                )
            }
            return null
        }
        return value.toJvmValue()
    }

    private suspend fun http(message: Map<String, Any?>): Map<String, Any?> =
        try {
            val rawBody = message["data"]
            val headers = rawHeaders(message["headers"]).toMutableMap()
            if (
                rawBody.isStructuredBody() &&
                headers.keys.none { name -> name.equals("Content-Type", ignoreCase = true) }
            ) {
                headers["Content-Type"] = "application/json"
            }
            val response =
                networkClient.request(
                    NetworkRequest(
                        url = message["url"]?.toString().orEmpty(),
                        method = message["http_method"]?.toString() ?: "GET",
                        headers = headers,
                        body = rawBody as? ByteArray,
                        textBody =
                            when (rawBody) {
                                null, is ByteArray -> null
                                is String -> rawBody
                                else -> rawBody.toJsonElement().toJsonString()
                            },
                    ),
                )
            mapOf(
                "status" to response.status,
                "headers" to response.headers.mapKeys { (name, _) -> name.lowercase() },
                "body" to if (message["bytes"] == true) response.body else response.decodeBodyText(),
                "error" to null,
            )
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            if (throwable is CancellationException) throw throwable
            AppLogger.warning("Network", "Comic source request failed", throwable)
            mapOf(
                "status" to 0,
                "headers" to emptyMap<String, String>(),
                "body" to if (message["bytes"] == true) ByteArray(0) else "",
                "error" to (throwable.message ?: throwable::class.java.simpleName),
            )
        }

    private fun cookie(message: Map<String, Any?>): Any? =
        when (message["function"]?.toString()) {
            "set" -> {
                val cookies =
                    (message["cookies"] as? List<*>)
                        ?.mapNotNull { raw ->
                            val value = raw.asObjectMap()
                            val name = value["name"]?.toString() ?: return@mapNotNull null
                            Cookie(
                                name = name,
                                value = value["value"]?.toString().orEmpty(),
                                domain = value["domain"]?.toString(),
                                path = value["path"]?.toString(),
                                secure = value["secure"] as? Boolean ?: false,
                                httpOnly = value["httpOnly"] as? Boolean ?: false,
                            )
                        }.orEmpty()
                runBlocking { networkClient.setCookies(message["url"]?.toString().orEmpty(), cookies) }
                null
            }

            "get" -> {
                runBlocking { networkClient.getCookies(message["url"]?.toString().orEmpty()) }.map { value ->
                    mapOf(
                        "name" to value.name,
                        "value" to value.value,
                        "domain" to value.domain,
                        "path" to value.path,
                        "expires" to value.expires?.timestamp,
                        "max-age" to value.maxAge,
                        "secure" to value.secure,
                        "httpOnly" to value.httpOnly,
                        "session" to (value.expires == null),
                    )
                }
            }

            "delete" -> {
                networkClient.deleteCookies(message["url"]?.toString().orEmpty())
                null
            }

            else -> {
                null
            }
        }

    private fun random(message: Map<String, Any?>): Number {
        val min = (message["min"] as? Number)?.toDouble() ?: 0.0
        val max = (message["max"] as? Number)?.toDouble() ?: 1.0
        val value = min + (max - min) * Random.nextDouble()
        return if (message["type"] == "double") value else value.toInt()
    }

    private suspend fun delayMessage(message: Map<String, Any?>) {
        val millis = (message["time"] as? Number)?.toLong()?.coerceIn(0L, MAX_DELAY_MILLIS) ?: 0L
        delay(millis.milliseconds)
    }

    private suspend fun compute(message: Map<String, Any?>): Any? {
        val function = message["function"] as? String ?: return null
        val arguments = (message["args"] as? List<*>).orEmpty()
        val input =
            buildJsonObject {
                put(
                    "values",
                    JsonArray(
                        arguments.map { argument ->
                            if (argument is ByteArray) JsonNull else argument.toJsonElement()
                        },
                    ),
                )
                put(
                    "binary",
                    buildJsonArray {
                        arguments.forEachIndexed { index, argument ->
                            if (argument is ByteArray) add(JsonPrimitive(index))
                        }
                    },
                )
            }.toString().toAsciiJson()
        return JavaScriptRuntime.create().use { quickJs ->
            quickJs.memoryLimit = MAX_COMPUTE_MEMORY
            quickJs.maxStackSize = MAX_COMPUTE_STACK
            quickJs.function("__veneraComputeInput") { input }
            quickJs.function("__veneraComputeArgument") { args ->
                val index = (args.firstOrNull() as? Number)?.toInt() ?: return@function null
                arguments.getOrNull(index)
            }
            when (val result = quickJs.evaluate<Any?>(computeBytecode(quickJs, function))) {
                is ByteArray -> result
                is String -> AppJson.parseToJsonElement(result.decodeJsResult()).toJvmValue()
                else -> error("Invalid compute bridge result")
            }
        }
    }

    private suspend fun computeBytecode(
        runtime: JavaScriptRuntime,
        function: String,
    ): ByteArray =
        computeBytecodeMutex.withLock {
            computeBytecodes[function]?.let { return@withLock it }
            val bytecode =
                runtime.compile(
                    """
                    await (async () => {
                      const input = JSON.parse(__veneraComputeInput());
                      const args = input.values;
                      for (const index of input.binary) {
                        const value = __veneraComputeArgument(index);
                        args[index] = value.byteOffset === 0 && value.byteLength === value.buffer.byteLength
                           ? value.buffer
                           : value.buffer.slice(value.byteOffset, value.byteOffset + value.byteLength);
                      }
                      const value = await (($function)(...args));
                      if (value instanceof ArrayBuffer) return new Int8Array(value);
                      if (ArrayBuffer.isView(value)) {
                        const bytes = new Int8Array(value.buffer, value.byteOffset, value.byteLength);
                        return bytes.byteOffset === 0 && bytes.byteLength === bytes.buffer.byteLength
                          ? bytes : bytes.slice();
                      }
                      const json = JSON.stringify(value === undefined ? null : value) ?? "null";
                      return encodeURIComponent(json);
                    })()
                    """.trimIndent(),
                    "<compute>",
                )
            if (computeBytecodes.size >= MAX_COMPUTE_BYTECODES) {
                computeBytecodes.keys.firstOrNull()?.let(computeBytecodes::remove)
            }
            computeBytecodes[function] = bytecode
            bytecode
        }

    private fun handleUi(message: Map<String, Any?>): Any? =
        when (message["function"]?.toString()) {
            "showMessage" -> {
                sourceUiController.showMessage(message["message"]?.toString().orEmpty())
                null
            }

            "launchUrl" -> {
                message["url"]?.toString()?.takeIf(String::isNotBlank)?.let(platformServices::openUrl)
                null
            }

            "showLoading" -> {
                var loadingId = 0L
                loadingId =
                    sourceUiController.showLoading(
                        if (message["cancellable"] == true) {
                            { onLoadingCancelled(loadingId) }
                        } else {
                            null
                        },
                    )
                loadingId
            }

            "cancelLoading" -> {
                (message["id"] as? Number)?.toLong()?.let(sourceUiController::cancelLoading)
                null
            }

            else -> {
                null
            }
        }

    private suspend fun handleUiAsync(message: Map<String, Any?>): Any? =
        when (message["function"]?.toString()) {
            "showDialog" -> {
                val actions =
                    (message["actions"] as? List<*>)
                        .orEmpty()
                        .map { raw ->
                            val action = raw.asObjectMap()
                            SourceUiAction(
                                text = action["text"]?.toString().orEmpty(),
                                style = action["style"]?.toString() ?: "text",
                            )
                        }
                sourceUiController.showDialog(
                    title = message["title"]?.toString().orEmpty(),
                    content = message["content"]?.toString().orEmpty(),
                    actions = actions,
                )
            }

            "showInputDialog" -> {
                sourceUiController.showInput(
                    title = message["title"]?.toString().orEmpty(),
                    image = message["image"],
                )
            }

            "showSelectDialog" -> {
                sourceUiController.showSelect(
                    title = message["title"]?.toString().orEmpty(),
                    options = (message["options"] as? List<*>)?.map(Any?::toString).orEmpty(),
                    initialIndex = (message["initialIndex"] as? Number)?.toInt(),
                )
            }

            else -> {
                null
            }
        }

    private fun locale(): String {
        val configured = settingsStore.settings.value.language
        if (!configured.equals("system", ignoreCase = true)) {
            return configured.replace('-', '_')
        }
        return platformServices.systemLocale
            .takeIf(String::isNotBlank)
            ?.replace('-', '_')
            ?: Locale.getDefault().let { locale ->
                listOf(locale.language, locale.country).filter(String::isNotBlank).joinToString("_")
            }
    }

    private fun platform(): String =
        when (platformServices.platform) {
            AppPlatform.Android -> "android"
            AppPlatform.Windows -> "windows"
            AppPlatform.MacOS -> "macos"
        }

    private fun rawHeaders(value: Any?): Map<String, String> =
        value
            .asStringMap()
            .filterKeys { key -> !key.equals("http_client", ignoreCase = true) }
            .filterNot { (key, headerValue) ->
                key.equals("Authorization", ignoreCase = true) && headerValue.isBlank()
            }

    private fun decodeMessage(
        rawMessage: Any?,
        asynchronous: Boolean,
    ): Map<String, Any?>? =
        try {
            rawMessage.fromJsBridgeValue().asObjectMap()
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            if (throwable is CancellationException) throw throwable
            val kind = if (asynchronous) "async " else ""
            AppLogger.warning("ComicSource", "Invalid ${kind}source bridge message", throwable)
            null
        }

    private fun Map<String, Any?>.description(): String =
        buildList {
            add("method=${get("method")?.toString().orEmpty()}")
            get("function")?.toString()?.takeIf(String::isNotBlank)?.let { add("function=$it") }
            get("key")?.toString()?.takeIf(String::isNotBlank)?.let { add("source=$it") }
        }.joinToString(", ")

    private fun Map<String, Any?>.sourceKey(): String = get("key")?.toString().orEmpty()

    private fun Map<String, Any?>.dataKey(): String = get("data_key")?.toString().orEmpty()

    private fun NetworkResponse.decodeBodyText(): String {
        val charsetName =
            headers.entries
                .firstOrNull { (name, _) -> name.equals("Content-Type", ignoreCase = true) }
                ?.value
                ?.let { value -> CHARSET_PATTERN.find(value)?.groupValues?.getOrNull(1) }
                .orEmpty()
        val declaredCharset =
            charsetName.takeIf(String::isNotBlank)?.let { name ->
                runCatching { Charset.forName(name) }
                    .onFailure(Throwable::rethrowIfFatal)
                    .getOrNull()
            }
        val decoded =
            if (declaredCharset == null || declaredCharset == StandardCharsets.UTF_8) {
                runCatching { body.decodeToString(throwOnInvalidSequence = true) }
                    .getOrElse { throwable ->
                        throwable.rethrowIfFatal()
                        body.toString(GB18030)
                    }
            } else {
                body.toString(declaredCharset)
            }
        return decoded.removePrefix("\uFEFF")
    }

    private companion object {
        val GB18030: Charset = Charset.forName("GB18030")
        val CHARSET_PATTERN = Regex("""(?i)\bcharset\s*=\s*["']?([^;"'\s]+)""")
        const val MAX_DELAY_MILLIS = 60_000L
        const val MAX_COMPUTE_MEMORY = 128L * 1_024L * 1_024L
        const val MAX_COMPUTE_STACK = 2L * 1_024L * 1_024L
        const val MAX_COMPUTE_BYTECODES = 16
    }
}

private fun Any?.isStructuredBody(): Boolean = this is Map<*, *> || this is List<*> || this is Array<*>

private object TimeBasedUuidGenerator {
    private val clockSequence = Random.nextInt(1 shl 14).toLong()
    private val node =
        (Random.nextLong() and NODE_MASK) or MULTICAST_NODE_BIT
    private var lastTimestamp = 0L

    @Synchronized
    fun next(): String {
        val currentTimestamp = System.currentTimeMillis() * HUNDRED_NANOSECONDS_PER_MILLISECOND + UUID_EPOCH_OFFSET
        val timestamp = maxOf(currentTimestamp, lastTimestamp + 1)
        lastTimestamp = timestamp
        val mostSignificantBits =
            ((timestamp and 0xFFFF_FFFFL) shl 32) or
                (((timestamp ushr 32) and 0xFFFFL) shl 16) or
                ((timestamp ushr 48) and 0x0FFFL) or
                VERSION_ONE_BITS
        val leastSignificantBits =
            Long.MIN_VALUE or
                (clockSequence shl 48) or
                node
        return UUID(mostSignificantBits, leastSignificantBits).toString()
    }

    private const val HUNDRED_NANOSECONDS_PER_MILLISECOND = 10_000L
    private const val UUID_EPOCH_OFFSET = 0x01B2_1DD2_1381_4000L
    private const val VERSION_ONE_BITS = 0x1000L
    private const val NODE_MASK = 0x0000_FFFF_FFFF_FFFFL
    private const val MULTICAST_NODE_BIT = 0x0000_0100_0000_0000L
}

internal fun createTimeBasedUuid(): String = TimeBasedUuidGenerator.next()
