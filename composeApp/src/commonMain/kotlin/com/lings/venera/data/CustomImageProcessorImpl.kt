package com.lings.venera.data

import com.dokar.quickjs.binding.JsObject
import com.lings.venera.core.AppLogger
import com.lings.venera.core.JavaScriptRuntime
import com.lings.venera.generated.resources.Res
import com.lings.venera.source.toAsciiJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.atomic.AtomicBoolean

fun createCustomImageProcessor(): CustomImageProcessor = JvmCustomImageProcessor()

private class JvmCustomImageProcessor : CustomImageProcessor {
    private val closed = AtomicBoolean(false)
    private val imageApiScriptMutex = Mutex()
    private val workers = List(MAX_IMAGE_PROCESSORS) { ImageProcessorWorker() }
    private val availableWorkers =
        Channel<ImageProcessorWorker>(MAX_IMAGE_PROCESSORS).also { channel ->
            workers.forEach { worker -> check(channel.trySend(worker).isSuccess) }
        }
    private var imageApiScript: String? = null

    override suspend fun process(
        image: ByteArray,
        script: String,
        comicId: String,
        chapterId: String,
        page: Int,
        sourceKey: String,
    ): ByteArray {
        if (!script.contains("function processImage")) return image
        return withWorker { worker ->
            try {
                worker
                    .processCustom(image, script, comicId, chapterId, page, sourceKey)
                    .takeIf(ByteArray::isNotEmpty) ?: image
            } catch (throwable: Throwable) {
                worker.resetCustom()
                if (throwable is CancellationException) throw throwable
                AppLogger.warning("Image", "Custom image processing failed; original image is used", throwable)
                image
            }
        }
    }

    override suspend fun processSourceImage(
        image: ByteArray,
        script: String,
    ): ByteArray {
        require(script.contains("modifyImage")) { "Source image script does not define modifyImage" }
        val apiScript = loadImageApiScript()
        return withWorker { worker ->
            try {
                worker.processSource(image, script, apiScript)
            } catch (throwable: Throwable) {
                worker.resetSource()
                throw throwable
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        availableWorkers.cancel()
        workers.forEach(ImageProcessorWorker::close)
    }

    private suspend fun <T> withWorker(block: suspend (ImageProcessorWorker) -> T): T {
        if (closed.get()) throw CancellationException("Image processor is closed")
        val worker = availableWorkers.receive()
        return try {
            block(worker)
        } finally {
            availableWorkers.trySend(worker)
        }
    }

    private suspend fun loadImageApiScript(): String =
        imageApiScript ?: imageApiScriptMutex.withLock {
            imageApiScript ?: extractImageApi(Res.readBytes("files/init.js").decodeToString()).also {
                imageApiScript = it
            }
        }

    private fun extractImageApi(script: String): String {
        val start = script.indexOf(IMAGE_API_START)
        val end = script.indexOf(IMAGE_API_END, startIndex = start.coerceAtLeast(0))
        require(start in 0..<end) { "Could not locate source image API" }
        return script.substring(start, end)
    }

    private companion object {
        const val MAX_IMAGE_PROCESSORS = 2
        const val IMAGE_API_START = "class Image {"
        const val IMAGE_API_END = "/**\n * UI related apis"
    }
}

private class ImageProcessorWorker {
    private val lifecycleLock = Any()
    private var closed = false

    @Volatile
    private var customRuntime: JavaScriptRuntime? = null
    private var customScript: String? = null
    private var customCallBytecode: ByteArray? = null
    private var customImage = ByteArray(0)
    private var customContext = "[]"
    private var customCalls = 0

    @Volatile
    private var sourceRuntime: JavaScriptRuntime? = null
    private var sourceScript: String? = null
    private var sourceCallBytecode: ByteArray? = null
    private var sourceBridge: SourceImageBridge? = null
    private var sourceCalls = 0

    suspend fun processCustom(
        image: ByteArray,
        script: String,
        comicId: String,
        chapterId: String,
        page: Int,
        sourceKey: String,
    ): ByteArray {
        ensureCustomRuntime(script)
        customImage = image
        customContext =
            JsonArray(
                listOf(
                    JsonPrimitive(comicId),
                    JsonPrimitive(chapterId),
                    JsonPrimitive(page),
                    JsonPrimitive(sourceKey),
                ),
            ).toString().toAsciiJson()
        return try {
            val runtime = requireNotNull(customRuntime)
            runtime.evaluate<ByteArray>(requireNotNull(customCallBytecode)).also {
                collectPeriodically(runtime, ++customCalls)
            }
        } finally {
            customImage = ByteArray(0)
            customContext = "[]"
        }
    }

    suspend fun processSource(
        image: ByteArray,
        script: String,
        imageApiScript: String,
    ): ByteArray {
        ensureSourceRuntime(script, imageApiScript)
        val bridge = SourceImageBridge(decodePixelImage(image))
        sourceBridge = bridge
        return try {
            val runtime = requireNotNull(sourceRuntime)
            val resultKey =
                runtime
                    .evaluate<String>(requireNotNull(sourceCallBytecode))
                    .toIntOrNull() ?: error("Source image script returned an invalid image key")
            val result = bridge.takeImage(resultKey)
            collectPeriodically(runtime, ++sourceCalls)
            if (result.isOriginalUnchanged) image else encodePixelImage(result.image)
        } finally {
            sourceBridge = null
        }
    }

    fun resetCustom() {
        val runtime =
            synchronized(lifecycleLock) {
                val previous = customRuntime
                customRuntime = null
                customScript = null
                customCallBytecode = null
                customImage = ByteArray(0)
                customContext = "[]"
                customCalls = 0
                previous
            }
        runtime?.close()
    }

    fun resetSource() {
        val runtime =
            synchronized(lifecycleLock) {
                val previous = sourceRuntime
                sourceRuntime = null
                sourceScript = null
                sourceCallBytecode = null
                sourceBridge = null
                sourceCalls = 0
                previous
            }
        runtime?.close()
    }

    fun close() {
        synchronized(lifecycleLock) { closed = true }
        resetCustom()
        resetSource()
    }

    private fun ensureCustomRuntime(script: String) {
        synchronized(lifecycleLock) {
            if (closed) throw CancellationException("Image processor is closed")
            if (customRuntime != null && customScript == script) return
        }
        resetCustom()
        val runtime = createImageRuntime()
        try {
            runtime.function("__veneraImageInput") { customImage }
            runtime.function("__veneraImageContext") { customContext }
            val bytecode = runtime.compile(customImageCallScript(script), "<custom-image-call>")
            synchronized(lifecycleLock) {
                if (closed) throw CancellationException("Image processor is closed")
                customCallBytecode = bytecode
                customScript = script
                customRuntime = runtime
            }
        } catch (throwable: Throwable) {
            runtime.close()
            throw throwable
        }
    }

    private suspend fun ensureSourceRuntime(
        script: String,
        imageApiScript: String,
    ) {
        synchronized(lifecycleLock) {
            if (closed) throw CancellationException("Image processor is closed")
            if (sourceRuntime != null && sourceScript == script) return
        }
        resetSource()
        val runtime = createImageRuntime()
        try {
            runtime.function("sendMessage") { args ->
                requireNotNull(sourceBridge) { "Source image bridge is not active" }.handle(args.firstOrNull())
            }
            runtime.function("__veneraInitialImageKey") {
                requireNotNull(sourceBridge) { "Source image bridge is not active" }.initialKey
            }
            runtime.evaluate<Any?>(imageApiScript, "<source-image-api>")
            val bytecode = runtime.compile(sourceImageCallScript(script), "<source-image-call>")
            synchronized(lifecycleLock) {
                if (closed) throw CancellationException("Image processor is closed")
                sourceCallBytecode = bytecode
                sourceScript = script
                sourceRuntime = runtime
            }
        } catch (throwable: Throwable) {
            runtime.close()
            throw throwable
        }
    }

    private fun collectPeriodically(
        runtime: JavaScriptRuntime,
        calls: Int,
    ) {
        if (calls % GC_INTERVAL == 0) runtime.gc()
    }

    private companion object {
        fun customImageCallScript(script: String): String =
            """
            await (async () => {
              $script
              if (typeof processImage !== "function") {
                throw new Error("Custom image script does not define processImage");
              }
              const input = __veneraImageInput();
              const context = JSON.parse(__veneraImageContext());
              const buffer = input.byteOffset === 0 && input.byteLength === input.buffer.byteLength
                ? input.buffer
                : input.buffer.slice(input.byteOffset, input.byteOffset + input.byteLength);
              let output = await processImage(
                buffer,
                context[0],
                context[1],
                context[2],
                context[3]
              );
              if (output && typeof output === "object" && "image" in output) {
                output = await output.image;
              }
              if (output instanceof ArrayBuffer) return new Int8Array(output);
              if (ArrayBuffer.isView(output)) {
                const bytes = new Int8Array(output.buffer, output.byteOffset, output.byteLength);
                return bytes.byteOffset === 0 && bytes.byteLength === bytes.buffer.byteLength
                  ? bytes : bytes.slice();
              }
              return __veneraImageInput();
            })()
            """.trimIndent()

        fun sourceImageCallScript(script: String): String =
            """
            (() => {
              $script
              if (typeof modifyImage !== "function") {
                throw new Error("Source image script does not define modifyImage");
              }
              const result = modifyImage(new Image(__veneraInitialImageKey()));
              if (!result || typeof result.key !== "number") {
                throw new Error("Source image script returned an invalid image");
              }
              return String(result.key);
            })()
            """.trimIndent()
    }
}

private fun createImageRuntime(): JavaScriptRuntime =
    JavaScriptRuntime.create().apply {
        memoryLimit = MAX_IMAGE_MEMORY
        maxStackSize = MAX_IMAGE_STACK
    }

private data class SourceImageResult(
    val image: PixelImage,
    val isOriginalUnchanged: Boolean,
)

private const val MAX_IMAGE_MEMORY = 256L * 1_024L * 1_024L
private const val MAX_IMAGE_STACK = 2L * 1_024L * 1_024L
private const val GC_INTERVAL = 32

private class SourceImageBridge(
    initialImage: PixelImage,
) {
    private val images = mutableMapOf<Int, PixelImage>()
    private val dirtyImages = mutableSetOf<Int>()
    private var nextKey = 0
    private var totalPixels = 0L

    val initialKey: Int = add(initialImage)

    fun image(key: Int): PixelImage = requireNotNull(images[key]) { "Unknown source image key: $key" }

    fun takeImage(key: Int): SourceImageResult {
        val result = image(key)
        val isOriginalUnchanged = key == initialKey && key !in dirtyImages
        images.clear()
        dirtyImages.clear()
        totalPixels = 0L
        return SourceImageResult(result, isOriginalUnchanged)
    }

    fun handle(rawMessage: Any?): Any? {
        val message = rawMessage.toObjectMap()
        require(message["method"] == "image") { "Unsupported source image bridge request" }
        return when (message["function"]?.toString()) {
            "copyRange" -> {
                val source = image(message.int("key"))
                val x = message.int("x")
                val y = message.int("y")
                val width = message.int("width")
                val height = message.int("height")
                requireRange(source, x, y, width, height)
                val pixels = IntArray(width * height)
                repeat(height) { row ->
                    source.pixels.copyInto(
                        destination = pixels,
                        destinationOffset = row * width,
                        startIndex = (y + row) * source.width + x,
                        endIndex = (y + row) * source.width + x + width,
                    )
                }
                add(PixelImage(width, height, pixels))
            }

            "copyAndRotate90" -> {
                val source = image(message.int("key"))
                val pixels = IntArray(source.pixels.size)
                var y = 0
                while (y < source.height) {
                    var x = 0
                    while (x < source.width) {
                        pixels[x * source.height + source.height - y - 1] = source.pixels[y * source.width + x]
                        x++
                    }
                    y++
                }
                add(PixelImage(source.height, source.width, pixels))
            }

            "fillImageAt" -> {
                val targetKey = message.int("key")
                val target = image(targetKey)
                val source = image(message.int("image"))
                fillRange(
                    target = target,
                    targetX = message.int("x"),
                    targetY = message.int("y"),
                    source = source,
                    sourceX = 0,
                    sourceY = 0,
                    width = source.width,
                    height = source.height,
                )
                dirtyImages += targetKey
                null
            }

            "fillImageRangeAt" -> {
                val targetKey = message.int("key")
                fillRange(
                    target = image(targetKey),
                    targetX = message.int("x"),
                    targetY = message.int("y"),
                    source = image(message.int("image")),
                    sourceX = message.int("srcX"),
                    sourceY = message.int("srcY"),
                    width = message.int("width"),
                    height = message.int("height"),
                )
                dirtyImages += targetKey
                null
            }

            "getWidth" -> {
                image(message.int("key")).width
            }

            "getHeight" -> {
                image(message.int("key")).height
            }

            "emptyImage" -> {
                val width = message.int("width")
                val height = message.int("height")
                requireValidImageDimensions(width, height)
                add(PixelImage(width, height, IntArray(width * height)))
            }

            else -> {
                error("Unsupported source image operation: ${message["function"]}")
            }
        }
    }

    private fun add(image: PixelImage): Int {
        val pixels = image.width.toLong() * image.height
        require(totalPixels + pixels <= MAX_TOTAL_SOURCE_IMAGE_PIXELS) {
            "Source image script allocated too much pixel data"
        }
        val key = nextKey++
        images[key] = image
        totalPixels += pixels
        return key
    }

    private fun fillRange(
        target: PixelImage,
        targetX: Int,
        targetY: Int,
        source: PixelImage,
        sourceX: Int,
        sourceY: Int,
        width: Int,
        height: Int,
    ) {
        requireRange(target, targetX, targetY, width, height)
        requireRange(source, sourceX, sourceY, width, height)
        repeat(height) { row ->
            source.pixels.copyInto(
                destination = target.pixels,
                destinationOffset = (targetY + row) * target.width + targetX,
                startIndex = (sourceY + row) * source.width + sourceX,
                endIndex = (sourceY + row) * source.width + sourceX + width,
            )
        }
    }

    private fun requireRange(
        image: PixelImage,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ) {
        require(x >= 0 && y >= 0 && width > 0 && height > 0) { "Image range must be positive" }
        require(x.toLong() + width <= image.width && y.toLong() + height <= image.height) {
            "Image range is outside the source image"
        }
    }

    private fun Map<String, Any?>.int(key: String): Int {
        val number = this[key] as? Number ?: error("Missing numeric image argument: $key")
        val value = number.toDouble()
        require(value.isFinite() && value % 1.0 == 0.0 && value in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) {
            "Invalid numeric image argument: $key"
        }
        return value.toInt()
    }

    private fun Any?.toObjectMap(): Map<String, Any?> =
        when (this) {
            is JsObject -> entries.associate { (key, value) -> key to value }
            is Map<*, *> -> entries.associate { (key, value) -> key.toString() to value }
            else -> emptyMap()
        }

    private companion object {
        const val MAX_TOTAL_SOURCE_IMAGE_PIXELS = MAX_SOURCE_IMAGE_PIXELS * 2
    }
}
