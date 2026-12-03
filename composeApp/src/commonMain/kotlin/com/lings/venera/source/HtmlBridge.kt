package com.lings.venera.source

import com.lings.venera.core.AppLogger
import org.jsoup.Jsoup
import org.jsoup.nodes.DataNode
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.util.ArrayDeque
import java.util.IdentityHashMap

internal class HtmlBridge {
    private val documents = linkedMapOf<Int, HtmlDocument>()

    fun clear() {
        documents.clear()
    }

    fun handle(message: Map<String, Any?>): Any? {
        val function = message.string("function")
        return try {
            when (function) {
                "parse" -> {
                    val key = message.requiredInt("key")
                    if (key !in documents && documents.size >= MAX_DOCUMENTS) {
                        documents.keys.firstOrNull()?.let(documents::remove)
                    }
                    documents[key] = HtmlDocument(message.string("data"))
                    null
                }

                "querySelector" -> {
                    document(message.requiredInt("key"))?.querySelector(message.string("query"))
                }

                "querySelectorAll" -> {
                    document(message.requiredInt("key"))?.querySelectorAll(message.string("query")).orEmpty()
                }

                "getText" -> {
                    document(message.requiredInt("doc"))?.elementText(message.requiredInt("key"))
                }

                "getAttributes" -> {
                    document(message.requiredInt("doc"))
                        ?.element(message.requiredInt("key"))
                        ?.attributes()
                        ?.associate { attribute ->
                            attribute.key to attribute.value
                        }.orEmpty()
                }

                "dom_querySelector" -> {
                    document(message.requiredInt("doc"))
                        ?.elementQuerySelector(message.requiredInt("key"), message.string("query"))
                }

                "dom_querySelectorAll" -> {
                    document(message.requiredInt("doc"))
                        ?.elementQuerySelectorAll(message.requiredInt("key"), message.string("query"))
                        .orEmpty()
                }

                "getChildren" -> {
                    document(message.requiredInt("doc"))?.children(message.requiredInt("key")).orEmpty()
                }

                "getNodes" -> {
                    document(message.requiredInt("doc"))?.nodes(message.requiredInt("key")).orEmpty()
                }

                "getInnerHTML" -> {
                    document(message.requiredInt("doc"))?.element(message.requiredInt("key"))?.html()
                }

                "getParent" -> {
                    document(message.requiredInt("doc"))?.parent(message.requiredInt("key"))
                }

                "node_text" -> {
                    document(message.requiredInt("doc"))?.nodeText(message.requiredInt("key"))
                }

                "node_type" -> {
                    document(message.requiredInt("doc"))?.nodeType(message.requiredInt("key")) ?: "unknown"
                }

                "node_to_element", "node_toElement" -> {
                    document(message.requiredInt("doc"))?.nodeToElement(message.requiredInt("key"))
                }

                "getClassNames" -> {
                    document(message.requiredInt("doc"))
                        ?.element(message.requiredInt("key"))
                        ?.classNames()
                        ?.toList()
                        .orEmpty()
                }

                "getId" -> {
                    document(message.requiredInt("doc"))?.element(message.requiredInt("key"))?.id()
                }

                "getLocalName" -> {
                    document(message.requiredInt("doc"))?.element(message.requiredInt("key"))?.normalName()
                }

                "getElementById" -> {
                    document(message.requiredInt("key"))?.getElementById(message.string("id"))
                }

                "getPreviousSibling" -> {
                    document(message.requiredInt("doc"))?.previousSibling(message.requiredInt("key"))
                }

                "getNextSibling" -> {
                    document(message.requiredInt("doc"))?.nextSibling(message.requiredInt("key"))
                }

                "dispose" -> {
                    documents.remove(message.requiredInt("key"))
                    null
                }

                else -> {
                    null
                }
            }
        } catch (throwable: Throwable) {
            throwable.rethrowIfFatal()
            AppLogger.warning(
                "ComicSource",
                "HTML bridge request failed: function=$function, doc=${message["doc"]}, key=${message["key"]}",
                throwable,
            )
            fallbackValue(function)
        }
    }

    private fun document(key: Int): HtmlDocument? = documents[key]

    private fun fallbackValue(function: String): Any? =
        when (function) {
            "querySelectorAll", "dom_querySelectorAll", "getChildren", "getNodes" -> emptyList<Int>()
            "getClassNames" -> emptyList<String>()
            "getAttributes" -> emptyMap<String, String>()
            "node_type" -> "unknown"
            else -> null
        }

    private class HtmlDocument(
        html: String,
    ) {
        private val document: Document = Jsoup.parse(html)
        private val elements = mutableListOf<Element>()
        private val nodes = mutableListOf<Node>()
        private val elementKeys = IdentityHashMap<Element, Int>()
        private val nodeKeys = IdentityHashMap<Node, Int>()

        fun querySelector(query: String): Int? = document.selectFirst(query)?.let(::addElement)

        fun querySelectorAll(query: String): List<Int> = document.select(query).map(::addElement)

        fun element(key: Int): Element? = elements.getOrNull(key)

        fun node(key: Int): Node? = nodes.getOrNull(key)

        fun elementText(key: Int): String? = element(key)?.compatibleText()

        fun nodeText(key: Int): String? =
            when (val value = node(key)) {
                is TextNode -> value.wholeText
                is DataNode -> value.wholeData
                is Element -> value.compatibleText()
                is org.jsoup.nodes.Comment -> value.data
                null -> null
                else -> value.outerHtml()
            }

        fun elementQuerySelector(key: Int, query: String): Int? = element(key)?.selectFirst(query)?.let(::addElement)

        fun elementQuerySelectorAll(key: Int, query: String): List<Int> =
            element(
                key,
            )?.select(query)?.map(::addElement).orEmpty()

        fun children(key: Int): List<Int> = element(key)?.children()?.map(::addElement).orEmpty()

        fun nodes(key: Int): List<Int> = element(key)?.childNodes()?.map(::addNode).orEmpty()

        fun parent(key: Int): Int? = element(key)?.parent()?.let(::addElement)

        fun getElementById(id: String): Int? = document.getElementById(id)?.let(::addElement)

        fun previousSibling(key: Int): Int? = element(key)?.previousElementSibling()?.let(::addElement)

        fun nextSibling(key: Int): Int? = element(key)?.nextElementSibling()?.let(::addElement)

        fun nodeToElement(key: Int): Int? = (node(key) as? Element)?.let(::addElement)

        fun nodeType(key: Int): String =
            when (val value = node(key)) {
                is Document -> "document"
                is Element -> "element"
                is TextNode, is DataNode -> "text"
                is org.jsoup.nodes.Comment -> "comment"
                null -> "unknown"
                else -> value.nodeName()
            }

        private fun addElement(element: Element): Int {
            elementKeys[element]?.let { return it }
            elements.add(element)
            return elements.lastIndex.also { key -> elementKeys[element] = key }
        }

        private fun addNode(node: Node): Int {
            nodeKeys[node]?.let { return it }
            nodes.add(node)
            return nodes.lastIndex.also { key -> nodeKeys[node] = key }
        }

        private fun Element.compatibleText(): String =
            buildString {
                val pending = ArrayDeque<Node>()
                childNodes().asReversed().forEach(pending::push)
                while (pending.isNotEmpty()) {
                    when (val node = pending.pop()) {
                        is TextNode -> append(node.wholeText)
                        is DataNode -> append(node.wholeData)
                        else -> node.childNodes().asReversed().forEach(pending::push)
                    }
                }
            }
    }

    private companion object {
        const val MAX_DOCUMENTS = 8
    }
}

private fun Map<String, Any?>.string(key: String): String = get(key)?.toString().orEmpty()

private fun Map<String, Any?>.requiredInt(key: String): Int {
    val number = get(key) as? Number ?: error("Missing numeric HTML bridge field: $key")
    val value = number.toDouble()
    require(value.isFinite() && value % 1.0 == 0.0 && value in 0.0..Int.MAX_VALUE.toDouble()) {
        "Invalid HTML bridge field: $key"
    }
    return value.toInt()
}
