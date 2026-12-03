package com.lings.venera.data

import com.lings.venera.core.AppJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okio.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

internal actual fun readPicaData(
    favoritesDatabase: Path?,
    historyDatabase: Path?,
): PicaData {
    val folders = mutableListOf<PicaFavoriteFolder>()
    val favorites = mutableListOf<PicaFavoriteRow>()
    val histories = mutableListOf<PicaHistoryRow>()
    val imageFavorites = mutableListOf<PicaImageFavoriteRow>()
    favoritesDatabase?.let { path ->
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            val tables = connection.tableNames()
            val linkedFolders =
                if ("folder_sync" in tables) {
                    connection.query("SELECT * FROM folder_sync").associate { row ->
                        val folder = row.string("folder_name")
                        folder to
                            PicaFavoriteFolder(
                                name = folder,
                                sourceKey = row.string("key"),
                                sourceFolder = row.string("sync_data").folderId(),
                            )
                    }
                } else {
                    emptyMap()
                }
            val favoriteTables =
                tables.filter { table ->
                    !table.startsWith("sqlite_") &&
                        table !in setOf("folder_order", "folder_sync") &&
                        connection.columns(table).containsAll(FAVORITE_COLUMNS)
                }
            favoriteTables.forEach { table ->
                folders += linkedFolders[table] ?: PicaFavoriteFolder(table)
                connection.query("SELECT * FROM ${table.quotedIdentifier()}").forEach { row ->
                    favorites +=
                        PicaFavoriteRow(
                            folder = table,
                            comicId = row.string("target"),
                            title = row.string("name"),
                            cover = row.string("cover_path"),
                            author = row.stringOrNull("author"),
                            type = row.int("type"),
                            tags =
                                row
                                    .string("tags")
                                    .split(',')
                                    .map(String::trim)
                                    .filter(String::isNotBlank),
                        )
                }
            }
        }
    }
    historyDatabase?.let { path ->
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            val tables = connection.tableNames()
            if ("history" in tables) {
                connection.query("SELECT * FROM history").forEach { row ->
                    histories +=
                        PicaHistoryRow(
                            comicId = row.string("target"),
                            title = row.string("title"),
                            subtitle = row.stringOrNull("subtitle"),
                            cover = row.string("cover"),
                            type = row.int("type"),
                            chapter = row.int("ep", 1),
                            page = row.int("page", 1),
                            maxPage = row.intOrNull("max_page"),
                            time = row.time("time"),
                        )
                }
            }
            if ("image_favorites" in tables) {
                connection.query("SELECT * FROM image_favorites").forEach { row ->
                    imageFavorites +=
                        PicaImageFavoriteRow(
                            encodedComicId = row.string("id"),
                            title = row.string("title"),
                            chapter = row.int("ep", 1),
                            page = row.int("page", 1),
                        )
                }
            }
        }
    }
    return PicaData(folders.distinctBy(PicaFavoriteFolder::name), favorites, histories, imageFavorites)
}

private fun Connection.tableNames(): Set<String> =
    query("SELECT name FROM sqlite_master WHERE type='table'").map { row -> row.string("name") }.toSet()

private fun Connection.columns(table: String): Set<String> =
    query("PRAGMA table_info(${table.quotedIdentifier()})").map { row -> row.string("name") }.toSet()

private fun Connection.query(sql: String): List<SqlRow> =
    createStatement().use { statement ->
        statement.executeQuery(sql).use { result ->
            buildList {
                while (result.next()) add(result.toRow())
            }
        }
    }

private fun ResultSet.toRow(): SqlRow {
    val metadata = metaData
    return SqlRow(
        buildMap {
            for (index in 1..metadata.columnCount) {
                put(metadata.getColumnLabel(index).lowercase(), getObject(index))
            }
        },
    )
}

private data class SqlRow(
    val values: Map<String, Any?>,
) {
    fun string(name: String): String = values[name]?.toString().orEmpty()

    fun stringOrNull(name: String): String? = string(name).takeIf(String::isNotBlank)

    fun int(name: String, fallback: Int = 0): Int = values[name].number()?.toInt() ?: fallback

    fun intOrNull(name: String): Int? = values[name].number()?.toInt()

    fun time(name: String): Long {
        val value = values[name] ?: return 0
        value.number()?.let { return it.toLong() }
        return runCatching { Instant.parse(value.toString()).toEpochMilli() }
            .recoverCatching {
                LocalDateTime
                    .parse(value.toString())
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }.getOrDefault(0)
    }
}

private fun Any?.number(): Number? = this as? Number ?: this?.toString()?.toDoubleOrNull()

private fun String.quotedIdentifier(): String = "\"${replace("\"", "\"\"")}\""

private fun String.folderId(): String? =
    runCatching {
        val root = AppJson.parseToJsonElement(this) as? JsonObject
        (root?.get("folderId") as? JsonPrimitive)?.contentOrNull
    }.getOrNull()

private val FAVORITE_COLUMNS = setOf("target", "name", "cover_path", "type")
