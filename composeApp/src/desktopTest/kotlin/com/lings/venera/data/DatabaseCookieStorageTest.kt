package com.lings.venera.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.lings.venera.data.db.VeneraDatabase
import io.ktor.http.Cookie
import io.ktor.http.Url
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DatabaseCookieStorageTest {
    @Test
    fun preservesHostOnlyDomainAndDefaultPathSemantics() =
        runBlocking {
            val database = AppDatabase(JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, schema = VeneraDatabase.Schema))
            val storage = DatabaseCookieStorage(database.database)
            try {
                storage.addCookie(
                    Url("https://example.com/account/login"),
                    Cookie("host", "value"),
                )
                storage.addCookie(
                    Url("https://example.com/login"),
                    Cookie("domain", "value", domain = ".Example.COM", path = "/"),
                )
                storage.addCookie(
                    Url("https://example.com/login"),
                    Cookie("invalid", "value", domain = "invalid.example", path = "/"),
                )

                assertEquals(setOf("host", "domain"), storage.get(Url("https://example.com/account/page")).names())
                assertEquals(setOf("domain"), storage.get(Url("https://sub.example.com/account/page")).names())
                assertEquals(setOf("domain"), storage.get(Url("https://example.com/elsewhere")).names())
                assertFalse(storage.allNow().any { cookie -> cookie.name == "invalid" })
                assertTrue(storage.allNow().single { cookie -> cookie.name == "host" }.hostOnly)
                assertEquals("example.com", storage.allNow().single { cookie -> cookie.name == "domain" }.domain)

                storage.deleteForUrl(Url("https://sub.example.com/"))

                assertEquals(setOf("host"), storage.allNow().map { cookie -> cookie.name }.toSet())
            } finally {
                storage.close()
                database.close()
            }
        }
}

private fun List<Cookie>.names(): Set<String> = map(Cookie::name).toSet()
