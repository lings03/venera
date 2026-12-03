package com.lings.venera.data

import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import com.lings.venera.core.AppLogger
import com.lings.venera.data.db.VeneraDatabase

/**
 * The schema handed to both platform drivers.
 *
 * Drivers call [create] whenever `PRAGMA user_version` is 0. A database that already contains the
 * application tables at version 0 (for example a file written by a tool or an older build that never
 * stamped the version) must not be created again: it is treated as the first released schema and
 * migrated instead. Real versioned databases go through [migrate] unchanged.
 */
object VeneraDatabaseSchema : SqlSchema<QueryResult.Value<Unit>> {
    private val delegate = VeneraDatabase.Schema

    override val version: Long
        get() = delegate.version

    override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
        val existingVersion = driver.detectUnversionedSchemaVersion() ?: return delegate.create(driver)
        AppLogger.warning(
            "Database",
            "Found tables without a schema version; treating them as version $existingVersion",
        )
        if (existingVersion < version) delegate.migrate(driver, existingVersion, version).value
        return QueryResult.Unit
    }

    override fun migrate(
        driver: SqlDriver,
        oldVersion: Long,
        newVersion: Long,
        vararg callbacks: AfterVersion,
    ): QueryResult.Value<Unit> = delegate.migrate(driver, oldVersion, newVersion, *callbacks)
}

/** Returns null for an empty database; otherwise the schema version the existing tables match. */
internal fun SqlDriver.detectUnversionedSchemaVersion(): Long? {
    val allTables = queryStrings("SELECT name FROM sqlite_master WHERE type = 'table'").toSet()
    val tables = allTables.filterTo(mutableSetOf()) { it in FIRST_SCHEMA_TABLES }
    if (tables.isEmpty()) return null
    if ("favorite_item" !in tables) return FIRST_SCHEMA_VERSION
    val favoriteColumns = queryStrings("PRAGMA table_info(favorite_item)", column = 1).toSet()
    if ("last_update_chapters" !in favoriteColumns) return FIRST_SCHEMA_VERSION
    // Each later version is recognised by what it added, newest first.
    return if ("reading_stat" in allTables) 3L else 2L
}

private fun SqlDriver.queryStrings(
    sql: String,
    column: Int = 0,
): List<String> =
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val values = mutableListOf<String>()
            while (cursor.next().value) cursor.getString(column)?.let(values::add)
            QueryResult.Value(values)
        },
        parameters = 0,
    ).value

private const val FIRST_SCHEMA_VERSION = 1L

private val FIRST_SCHEMA_TABLES =
    setOf(
        "cache_entry",
        "cookie",
        "download_task",
        "favorite_folder",
        "favorite_item",
        "history",
        "image_favorite",
        "local_comic",
        "metadata",
        "read_later",
        "comic_source",
        "source_data",
    )
