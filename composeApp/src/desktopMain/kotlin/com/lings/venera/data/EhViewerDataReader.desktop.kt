package com.lings.venera.data

import okio.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

internal actual fun readEhViewerDownloads(database: Path): List<EhViewerDownload> =
    DriverManager.getConnection("jdbc:sqlite:$database").use { connection ->
        val tables = connection.tableNames()
        require("DOWNLOAD_DIRNAME" in tables && "DOWNLOADS" in tables) {
            "The selected database is not an EhViewer downloads database"
        }
        connection
            .query(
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

private fun Connection.tableNames(): Set<String> =
    query("SELECT name FROM sqlite_master WHERE type='table'")
        .map { row -> row.string("name").uppercase() }
        .toSet()

private fun Connection.query(sql: String): List<EhViewerSqlRow> =
    createStatement().use { statement ->
        statement.executeQuery(sql).use { result ->
            buildList {
                while (result.next()) add(result.toRow())
            }
        }
    }

private fun ResultSet.toRow(): EhViewerSqlRow {
    val metadata = metaData
    return EhViewerSqlRow(
        buildMap {
            for (index in 1..metadata.columnCount) {
                put(metadata.getColumnLabel(index).lowercase(), getObject(index))
            }
        },
    )
}

private data class EhViewerSqlRow(
    val values: Map<String, Any?>,
) {
    fun string(name: String): String = values[name]?.toString().orEmpty()

    fun stringOrNull(name: String): String? = string(name).takeIf(String::isNotBlank)

    fun int(name: String): Int = values[name].number()?.toInt() ?: 0

    fun long(name: String): Long = values[name].number()?.toLong() ?: 0
}

private fun Any?.number(): Number? = this as? Number ?: this?.toString()?.toDoubleOrNull()
