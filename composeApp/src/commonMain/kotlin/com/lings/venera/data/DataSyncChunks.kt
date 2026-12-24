package com.lings.venera.data

import com.lings.venera.core.AppJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okio.ByteString.Companion.encodeUtf8
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/*
 * Chunked sync snapshots.
 *
 * A revision is a small manifest (`<epochMs>-r<revision>-<deviceTag>.json`) that lists, per snapshot
 * field, the chunks holding its data. Chunks live in [SYNC_CHUNK_DIRECTORY], are named by the SHA-256
 * of their JSON and stored gzip-compressed. Data that did not change keeps its chunk, so an upload
 * only sends the chunks that changed and a download only fetches the chunks this device lacks.
 *
 * List-like fields (favorites, history, cookies, ...) are cut at content-defined boundaries: whether an
 * element ends a chunk depends on that element alone, so editing, adding or removing one element
 * changes at most the chunk around it instead of shifting every later chunk.
 */

internal const val SYNC_CHUNK_DIRECTORY = "chunks"
internal const val SYNC_MANIFEST_VERSION = 1

@Serializable
internal data class SyncManifest(
    val formatVersion: Int = SYNC_MANIFEST_VERSION,
    val fields: Map<String, SyncManifestField>,
) {
    val chunkHashes: Set<String> get() = fields.values.flatMapTo(linkedSetOf()) { it.chunks }
}

@Serializable
internal data class SyncManifestField(
    val kind: SyncFieldKind,
    val chunks: List<String>,
)

@Serializable
internal enum class SyncFieldKind {
    @SerialName("value")
    Value,

    @SerialName("array")
    Array,

    @SerialName("object")
    Object,
}

/** A snapshot cut into chunks: the manifest plus each chunk's JSON by hash. */
internal class SyncChunkedSnapshot(
    val manifest: SyncManifest,
    val chunks: Map<String, String>,
)

internal object SyncChunks {
    /** Average number of elements per chunk of a list-like field. */
    private const val AVERAGE_ELEMENTS = 128

    /** Bounds a chunk when no natural boundary shows up (about 0.03% of chunks). */
    private const val MAX_ELEMENTS = 1_024

    /** Elements at least this long (source scripts) get a chunk of their own. */
    private const val LARGE_ELEMENT_CHARS = 32 * 1_024

    private val CHUNK_FILE = Regex("([0-9a-f]{64})\\.json\\.gz")

    fun split(snapshot: JsonObject): SyncChunkedSnapshot {
        val chunks = linkedMapOf<String, String>()

        fun store(element: JsonElement): String {
            val json = element.toString()
            return hash(json).also { hash -> chunks[hash] = json }
        }
        val fields =
            snapshot.mapValues { (_, value) ->
                when (value) {
                    is JsonArray -> {
                        val groups = contentDefinedGroups(value) { element -> element.toString() }
                        SyncManifestField(SyncFieldKind.Array, groups.map { group -> store(JsonArray(group)) })
                    }

                    is JsonObject -> {
                        val groups =
                            contentDefinedGroups(value.entries.toList()) { (key, element) -> "$key\u0000$element" }
                        val chunks = groups.map { group -> store(JsonObject(group.associate { it.key to it.value })) }
                        SyncManifestField(SyncFieldKind.Object, chunks)
                    }

                    else -> {
                        SyncManifestField(SyncFieldKind.Value, listOf(store(value)))
                    }
                }
            }
        return SyncChunkedSnapshot(SyncManifest(fields = fields), chunks)
    }

    /** Rebuilds the snapshot; [chunk] returns the parsed JSON of a chunk by hash. */
    fun assemble(
        manifest: SyncManifest,
        chunk: (String) -> JsonElement,
    ): JsonObject =
        JsonObject(
            manifest.fields.mapValues { (name, field) ->
                when (field.kind) {
                    SyncFieldKind.Value -> {
                        require(field.chunks.size == 1) { "Invalid sync manifest field: $name" }
                        chunk(field.chunks.single())
                    }

                    SyncFieldKind.Array -> {
                        JsonArray(field.chunks.flatMap { hash -> chunk(hash).jsonArray })
                    }

                    SyncFieldKind.Object -> {
                        JsonObject(
                            buildMap { field.chunks.forEach { hash -> putAll(chunk(hash).jsonObject) } },
                        )
                    }
                }
            },
        )

    fun hash(json: String): String = json.encodeUtf8().sha256().hex()

    fun fileName(hash: String): String = "$hash.json.gz"

    fun hashOfFileName(name: String): String? = CHUNK_FILE.matchEntire(name)?.groupValues?.get(1)

    fun encodeManifest(manifest: SyncManifest): ByteArray =
        AppJson.encodeToString(SyncManifest.serializer(), manifest).encodeToByteArray()

    fun decodeManifest(bytes: ByteArray): SyncManifest {
        val manifest = AppJson.decodeFromString(SyncManifest.serializer(), bytes.decodeToString())
        require(manifest.formatVersion <= SYNC_MANIFEST_VERSION) { "The remote sync format is newer than this app" }
        return manifest
    }

    fun compress(json: String): ByteArray {
        val output = ByteArrayOutputStream()
        GZIPOutputStream(output).use { gzip -> gzip.write(json.encodeToByteArray()) }
        return output.toByteArray()
    }

    /** Decompresses a downloaded chunk and checks it is the chunk the manifest names. */
    fun decompress(
        hash: String,
        bytes: ByteArray,
    ): String {
        val json = GZIPInputStream(bytes.inputStream()).use { gzip -> gzip.readBytes() }.decodeToString()
        require(hash(json) == hash) { "A synchronized data chunk is corrupted" }
        return json
    }

    private fun <T> contentDefinedGroups(
        elements: List<T>,
        text: (T) -> String,
    ): List<List<T>> {
        val groups = mutableListOf<List<T>>()
        var current = mutableListOf<T>()

        fun flush() {
            if (current.isEmpty()) return
            groups += current
            current = mutableListOf()
        }
        for (element in elements) {
            val json = text(element)
            if (json.length >= LARGE_ELEMENT_CHARS) {
                flush()
                groups += listOf(element)
                continue
            }
            current += element
            if (current.size >= MAX_ELEMENTS || json.boundaryHash() % AVERAGE_ELEMENTS.toUInt() == 0u) flush()
        }
        flush()
        return groups
    }

    // FNV-1a plus a final mix (its low bits alone are weak): cheap and identical on every device.
    private fun String.boundaryHash(): UInt {
        var hash = 2_166_136_261u
        for (char in this) {
            hash = (hash xor char.code.toUInt()) * 16_777_619u
        }
        hash = (hash xor (hash shr 16)) * 0x85EBCA6Bu
        hash = (hash xor (hash shr 13)) * 0xC2B2AE35u
        return hash xor (hash shr 16)
    }
}
