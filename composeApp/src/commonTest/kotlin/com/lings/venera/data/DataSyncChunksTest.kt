package com.lings.venera.data

import com.lings.venera.core.AppJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DataSyncChunksTest {
    @Test
    fun splitAndAssembleRoundTripEveryFieldShape() {
        val snapshot =
            JsonObject(
                mapOf(
                    "formatVersion" to JsonPrimitive(1),
                    "settings" to buildJsonObject { repeat(300) { put("key$it", "value$it") } },
                    "favoriteItems" to favorites(3_000),
                    "history" to JsonArray(emptyList()),
                    "sourceFiles" to JsonObject(emptyMap()),
                ),
            )

        val split = SyncChunks.split(snapshot)
        val assembled = split.assemble()

        assertEquals(snapshot, assembled)
        assertEquals(snapshot.keys.toList(), assembled.keys.toList())
        // 3,000 elements at about 128 per chunk: far fewer requests than elements, far smaller chunks than all.
        val favoriteChunks =
            split.manifest.fields
                .getValue("favoriteItems")
                .chunks
        assertTrue(favoriteChunks.size in 8..80, "${favoriteChunks.size} chunks")
    }

    @Test
    fun editingOneElementOnlyReplacesTheChunksAroundIt() {
        val before = favorites(3_000)
        val edited = JsonArray(before.toMutableList().apply { this[1_500] = favorite(1_500, "renamed") })
        val inserted = JsonArray(before.toMutableList().apply { add(10, favorite(99_999)) })
        val removed = JsonArray(before.toMutableList().apply { removeAt(2_000) })
        val original = chunksOf(before)

        for (changed in listOf(edited, inserted, removed)) {
            val newChunks = chunksOf(changed) - original
            assertTrue(newChunks.size <= 2, "${newChunks.size} chunks changed")
        }
    }

    @Test
    fun largeElementsGetChunksOfTheirOwn() {
        val script = "x".repeat(40_000)
        val files = JsonObject(mapOf("a.js" to JsonPrimitive(script), "b.js" to JsonPrimitive("small")))
        val split = SyncChunks.split(JsonObject(mapOf("sourceFiles" to files)))

        val updated = JsonObject(files + ("b.js" to JsonPrimitive("changed")))
        val updatedChunks = SyncChunks.split(JsonObject(mapOf("sourceFiles" to updated))).chunks.keys

        // Changing a small script never uploads the large one again.
        assertEquals(2, split.chunks.size)
        assertEquals(1, (split.chunks.keys intersect updatedChunks).size)
    }

    @Test
    fun compressedChunksRoundTripAndRejectTampering() {
        val json = favorites(200).toString()
        val hash = SyncChunks.hash(json)
        val compressed = SyncChunks.compress(json)

        assertTrue(compressed.size < json.length / 3)
        assertEquals(json, SyncChunks.decompress(hash, compressed))
        assertFailsWith<IllegalArgumentException> { SyncChunks.decompress(SyncChunks.hash("{}"), compressed) }
        assertEquals(hash, SyncChunks.hashOfFileName(SyncChunks.fileName(hash)))
    }

    @Test
    fun manifestsFromNewerFormatsAreRejected() {
        val manifest = SyncManifest(formatVersion = SYNC_MANIFEST_VERSION + 1, fields = emptyMap())
        assertFailsWith<IllegalArgumentException> { SyncChunks.decodeManifest(SyncChunks.encodeManifest(manifest)) }
    }

    private fun chunksOf(items: JsonArray): Set<String> =
        SyncChunks.split(JsonObject(mapOf("favoriteItems" to items))).chunks.keys

    private fun SyncChunkedSnapshot.assemble(): JsonObject =
        SyncChunks.assemble(manifest) { hash -> AppJson.parseToJsonElement(chunks.getValue(hash)) }

    private fun favorites(count: Int): JsonArray = JsonArray((0 until count).map { favorite(it) })

    private fun favorite(
        index: Int,
        title: String = "Comic $index",
    ) = buildJsonObject {
        put("folderName", "Default")
        put("comicId", "comic-$index")
        put("sourceKey", "source")
        put("title", title)
        put("cover", "https://example.com/cover/$index.jpg")
        put("tags", "action,adventure,comedy")
        put("displayOrder", index)
    }
}
