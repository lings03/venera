package com.lings.venera.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import okio.Path

internal actual fun readEhViewerDownloads(database: Path): List<EhViewerDownload> =
    SQLiteDatabase.openDatabase(database.toString(), null, SQLiteDatabase.OPEN_READONLY).use { sqlite ->
        val tables = sqlite.tableNames()
        require("DOWNLOAD_DIRNAME" in tables && "DOWNLOADS" in tables) {
            "The selected database is not an EhViewer downloads database"
        }
        sqlite
            .queryRows(
                """
                SELECT DN.DIRNAME, DL.TITLE, DL.TITLE_JPN, DL.CATEGORY, DL.LABEL, DL.TIME
                FROM DOWNLOAD_DIRNAME DN
                INNER JOIN DOWNLOADS DL ON DL.GID = DN.GID
                WHERE DL.STATE = 3
                ORDER BY DL.TIME DESC
                """.trimIndent(),
            ).mapNotNull { row ->
                val directory = row.string("dirname")
                if (directory.isBlank()) {
                    null
                } else {
                    EhViewerDownload(
                        directory = directory,
                        title = row.string("title_jpn").ifBlank { row.string("title").ifBlank { directory } },
                        category = row.int("category"),
                        label = row.stringOrNull("label"),
                        createdAt = row.long("time"),
                    )
                }
            }
    }

private fun SQLiteDatabase.tableNames(): Set<String> =
    queryRows("SELECT name FROM sqlite_master WHERE type='table'")
        .map { row -> row.string("name").uppercase() }
        .toSet()

private fun SQLiteDatabase.queryRows(sql: String): List<EhViewerSqlRow> =
    rawQuery(sql, null).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.toRow())
        }
    }

private fun Cursor.toRow(): EhViewerSqlRow =
    EhViewerSqlRow(
        columnNames.associate { name ->
            val index = getColumnIndexOrThrow(name)
            name.lowercase() to
                when (getType(index)) {
                    Cursor.FIELD_TYPE_INTEGER -> getLong(index)
                    Cursor.FIELD_TYPE_FLOAT -> getDouble(index)
                    Cursor.FIELD_TYPE_STRING -> getString(index)
                    Cursor.FIELD_TYPE_BLOB -> getBlob(index)
                    else -> null
                }
        },
    )

private data class EhViewerSqlRow(
    val values: Map<String, Any?>,
) {
    fun string(name: String): String = values[name]?.toString().orEmpty()

    fun stringOrNull(name: String): String? = string(name).takeIf(String::isNotBlank)

    fun int(name: String): Int = values[name].number()?.toInt() ?: 0

    fun long(name: String): Long = values[name].number()?.toLong() ?: 0
}

private fun Any?.number(): Number? = this as? Number ?: this?.toString()?.toDoubleOrNull()
