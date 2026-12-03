package com.lings.venera.ui.pages

import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsDraftLogicTest {
    @Test
    fun settingsResourcesMatchAcrossAllSupportedLocales() {
        val root =
            generateSequence(Path.of(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
                .first { Files.isDirectory(it.resolve("composeApp")) }
                .resolve("composeApp/src/commonMain/composeResources")
        val translations =
            listOf("values", "values-zh-rCN", "values-zh-rTW").map { locale ->
                val document =
                    DocumentBuilderFactory
                        .newInstance()
                        .newDocumentBuilder()
                        .parse(root.resolve("$locale/settings.xml").toFile())
                val nodes = document.getElementsByTagName("string")
                buildMap {
                    repeat(nodes.length) { index ->
                        val node = nodes.item(index)
                        put(node.attributes.getNamedItem("name").nodeValue, node.textContent)
                    }
                }.also { assertEquals(nodes.length, it.size, "Duplicate resource keys in $locale") }
            }
        val english = translations.first()
        val argument = Regex("""%[0-9]+\$[sd]""")
        translations.drop(1).forEach { translated ->
            assertEquals(english.keys, translated.keys)
            english.forEach { (key, value) ->
                assertEquals(
                    argument.findAll(value).map { it.value }.toList(),
                    argument.findAll(translated.getValue(key)).map { it.value }.toList(),
                    key,
                )
            }
        }
    }

    @Test
    fun enablingOrShorteningRetentionRequiresConfirmation() {
        listOf(7, 14, 30, 90, 182).forEach { days ->
            assertTrue(requiresHistoryRetentionConfirmation(0, days))
            assertTrue(requiresHistoryRetentionConfirmation(days + 1, days))
            assertFalse(requiresHistoryRetentionConfirmation(days, days))
            assertFalse(requiresHistoryRetentionConfirmation(days, days + 1))
            assertFalse(requiresHistoryRetentionConfirmation(days, 0))
        }
        assertFalse(requiresHistoryRetentionConfirmation(0, 0))
    }

    @Test
    fun validDnsDraftSupportsWhitespaceBlankLinesAndIpv6() {
        val parsed = parseDnsOverridesDraft(" EXAMPLE.com = 192.0.2.1\n\ncdn.example.com=2001:db8::1 ")
        assertNull(parsed.invalidLine)
        assertEquals(mapOf("example.com" to "192.0.2.1", "cdn.example.com" to "2001:db8::1"), parsed.values)
        assertEquals(emptyMap(), parseDnsOverridesDraft(" \n ").values)
    }

    @Test
    fun invalidOrDuplicateDnsLinesRejectTheEntireDraft() {
        listOf(
            "missing-address",
            "=192.0.2.1",
            "example.com=",
            "host=one=two",
            "two hosts=192.0.2.1",
            "host=two addresses",
            "EXAMPLE.com=192.0.2.2",
        ).forEach { line ->
            val parsed = parseDnsOverridesDraft("example.com=192.0.2.1\n\n$line")
            assertEquals(3, parsed.invalidLine, line)
            assertTrue(parsed.values.isEmpty(), line)
        }
    }
}
