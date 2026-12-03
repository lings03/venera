package com.lings.venera.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HtmlBridgeTest {
    @Test
    fun preservesSourceWhitespaceAndScriptText() {
        val bridge = HtmlBridge()
        bridge.handle(
            mapOf(
                "function" to "parse",
                "key" to 1,
                "data" to
                    "<a id='favorite'><img src='icon.png'> Add to Favorites</a>" +
                    "<script>var token = \"abc\";</script>",
            ),
        )
        val favorite =
            assertNotNull(
                bridge.handle(mapOf("function" to "querySelector", "key" to 1, "query" to "#favorite")) as? Int,
            )
        val script =
            assertNotNull(
                bridge.handle(mapOf("function" to "querySelector", "key" to 1, "query" to "script")) as? Int,
            )
        val scriptNode =
            assertNotNull(
                (bridge.handle(mapOf("function" to "getNodes", "doc" to 1, "key" to script)) as? List<*>)
                    ?.singleOrNull() as? Int,
            )

        assertEquals(
            " Add to Favorites",
            bridge.handle(mapOf("function" to "getText", "doc" to 1, "key" to favorite)),
        )
        assertEquals(
            "var token = \"abc\";",
            bridge.handle(mapOf("function" to "getText", "doc" to 1, "key" to script)),
        )
        assertEquals(
            "text",
            bridge.handle(mapOf("function" to "node_type", "doc" to 1, "key" to scriptNode)),
        )
        assertEquals(
            "var token = \"abc\";",
            bridge.handle(mapOf("function" to "node_text", "doc" to 1, "key" to scriptNode)),
        )
    }

    @Test
    fun exposesNodeTextAndCompatibleElementConversion() {
        val bridge = HtmlBridge()
        bridge.handle(
            mapOf(
                "function" to "parse",
                "key" to 1,
                "data" to "<div id='root'>prefix<span>child</span><!--note--></div>",
            ),
        )
        val element =
            assertNotNull(
                bridge.handle(mapOf("function" to "querySelector", "key" to 1, "query" to "#root")) as? Int,
            )
        val nodes =
            bridge.handle(mapOf("function" to "getNodes", "doc" to 1, "key" to element)) as List<*>

        assertEquals("prefix", bridge.handle(mapOf("function" to "node_text", "doc" to 1, "key" to nodes[0])))
        assertEquals("child", bridge.handle(mapOf("function" to "node_text", "doc" to 1, "key" to nodes[1])))
        assertEquals("note", bridge.handle(mapOf("function" to "node_text", "doc" to 1, "key" to nodes[2])))
        assertNotNull(
            bridge.handle(mapOf("function" to "node_toElement", "doc" to 1, "key" to nodes[1])),
        )
        assertNull(bridge.handle(mapOf("function" to "dispose", "key" to 1)))
    }

    @Test
    fun returnsTypedFallbacksForMalformedAndDisposedRequests() {
        val bridge = HtmlBridge()
        bridge.handle(
            mapOf(
                "function" to "parse",
                "key" to 0,
                "data" to "<div id='root' class='content'>value</div>",
            ),
        )
        val element =
            assertNotNull(
                bridge.handle(mapOf("function" to "querySelector", "key" to 0, "query" to "#root")) as? Int,
            )

        assertNull(bridge.handle(mapOf("function" to "getText", "key" to element)))
        assertEquals(
            emptyList<Int>(),
            bridge.handle(mapOf("function" to "querySelectorAll", "key" to 0, "query" to "[")),
        )

        bridge.handle(mapOf("function" to "dispose", "key" to 0))

        assertNull(bridge.handle(mapOf("function" to "querySelector", "key" to 0, "query" to "#root")))
        assertEquals(
            emptyList<Int>(),
            bridge.handle(mapOf("function" to "getChildren", "doc" to 0, "key" to element)),
        )
        assertEquals(
            emptyMap<String, String>(),
            bridge.handle(mapOf("function" to "getAttributes", "doc" to 0, "key" to element)),
        )
        assertEquals(
            "unknown",
            bridge.handle(mapOf("function" to "node_type", "doc" to 0, "key" to 0)),
        )
    }

    @Test
    fun reusesHandlesAndClearsRuntimeDocuments() {
        val bridge = HtmlBridge()
        bridge.handle(
            mapOf(
                "function" to "parse",
                "key" to 4,
                "data" to "<div id='root'><span>child</span></div>",
            ),
        )

        val first = bridge.handle(mapOf("function" to "querySelector", "key" to 4, "query" to "#root"))
        val second = bridge.handle(mapOf("function" to "querySelector", "key" to 4, "query" to "#root"))
        assertEquals(first, second)

        bridge.clear()

        assertNull(bridge.handle(mapOf("function" to "querySelector", "key" to 4, "query" to "#root")))
        assertEquals(
            emptyList<Int>(),
            bridge.handle(mapOf("function" to "querySelectorAll", "key" to 4, "query" to "div")),
        )
    }

    @Test
    fun onlyEvictsTheOldestDocumentWhenAddingANewOne() {
        val bridge = HtmlBridge()
        repeat(8) { key ->
            bridge.handle(
                mapOf(
                    "function" to "parse",
                    "key" to key,
                    "data" to "<div id='value-$key'>$key</div>",
                ),
            )
        }

        bridge.handle(mapOf("function" to "parse", "key" to 7, "data" to "<span>updated</span>"))
        assertNotNull(bridge.handle(mapOf("function" to "querySelector", "key" to 0, "query" to "#value-0")))

        bridge.handle(mapOf("function" to "parse", "key" to 8, "data" to "<span id='new'>new</span>"))
        assertNull(bridge.handle(mapOf("function" to "querySelector", "key" to 0, "query" to "#value-0")))
        assertNotNull(bridge.handle(mapOf("function" to "querySelector", "key" to 8, "query" to "#new")))
    }
}
