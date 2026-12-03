package com.lings.venera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.lings.venera.model.Comment
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun CommentBody(
    comment: Comment,
    sourceKey: String,
    fontSize: TextUnit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    metadata: @Composable (() -> Unit)? = null,
    footer: @Composable (() -> Unit)? = null,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(COMMENT_AVATAR_GAP)) {
        Box(modifier = Modifier.size(COMMENT_AVATAR_SIZE)) {
            comment.avatar?.takeIf(String::isNotBlank)?.let { avatar ->
                AppImage(
                    model = avatar,
                    sourceKey = sourceKey,
                    contentDescription = comment.userName,
                    modifier = Modifier.size(COMMENT_AVATAR_SIZE).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Column(modifier = Modifier.weight(1F), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(comment.userName, style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Medium)
                metadata?.invoke()
            }
            CommentContent(
                text = comment.content,
                fontSize = fontSize,
                onOpenLink = onOpenLink,
                modifier = Modifier.fillMaxWidth(),
            )
            footer?.invoke()
        }
    }
}

/** Where a comment's text starts, so its replies can line up with it. */
internal fun Comment.contentInset(): Dp = COMMENT_AVATAR_SIZE + COMMENT_AVATAR_GAP

private val COMMENT_AVATAR_SIZE = 36.dp
private val COMMENT_AVATAR_GAP = 10.dp

@Composable
fun CommentContent(
    text: String,
    fontSize: TextUnit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val linkColor = MiuixTheme.colorScheme.primary
    val content = remember(text, linkColor, onOpenLink) { parseRichComment(text, linkColor, onOpenLink) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectionContainer {
            Text(
                text = content.text,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = fontSize,
            )
        }
        if (content.images.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                content.images.forEach { image ->
                    Card(
                        modifier = Modifier.size(104.dp),
                        onClick = { onOpenLink(image.link ?: image.url) },
                    ) {
                        AppImage(
                            model = image.url,
                            contentDescription = null,
                            modifier = Modifier.size(104.dp).clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
            }
        }
    }
}

internal data class RichComment(
    val text: AnnotatedString,
    val images: List<CommentImage>,
)

internal data class CommentImage(
    val url: String,
    val link: String? = null,
)

internal fun parseRichComment(
    source: String,
    linkColor: Color,
    onOpenLink: ((String) -> Unit)? = null,
): RichComment {
    val output = AnnotatedString.Builder()
    val images = mutableListOf<CommentImage>()
    val tags = mutableListOf<CommentTag>()
    val normalized = source.replace("\r\n", "\n")
    var cursor = 0

    fun append(value: String) {
        val decoded = value.decodeHtmlEntities()
        val anchor = tags.lastOrNull { tag -> tag.name == "a" }?.attributes?.get("href")
        if (anchor != null) {
            output.appendStyled(decoded, tags, linkColor, anchor, onOpenLink)
            return
        }
        var textCursor = 0
        AUTO_LINK.findAll(decoded).forEach { match ->
            if (match.range.first > textCursor) {
                output.appendStyled(decoded.substring(textCursor, match.range.first), tags, linkColor, null, onOpenLink)
            }
            output.appendStyled(match.value, tags, linkColor, match.value, onOpenLink)
            textCursor = match.range.last + 1
        }
        if (textCursor < decoded.length) {
            output.appendStyled(decoded.substring(textCursor), tags, linkColor, null, onOpenLink)
        }
    }

    TAG.findAll(normalized).forEach { match ->
        if (match.range.first > cursor) append(normalized.substring(cursor, match.range.first))
        val closing = match.groupValues[1].isNotEmpty()
        val name = match.groupValues[2].lowercase()
        val rawAttributes = match.groupValues[3]
        if (name !in ACCEPTED_TAGS) {
            append(match.value)
            cursor = match.range.last + 1
            return@forEach
        }
        if (closing) {
            val index = tags.indexOfLast { tag -> tag.name == name }
            if (index >= 0) tags.removeAt(index)
        } else {
            val attributes = parseAttributes(rawAttributes)
            when (name) {
                "br" -> {
                    output.append('\n')
                }

                "img" -> {
                    attributes["src"]?.takeIf(String::isNotBlank)?.let { url ->
                        images += CommentImage(url.decodeHtmlEntities(), tags.lastAnchor())
                    }
                }

                else -> {
                    tags += CommentTag(name, attributes)
                }
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < normalized.length) append(normalized.substring(cursor))
    return RichComment(output.toAnnotatedString(), images)
}

private data class CommentTag(
    val name: String,
    val attributes: Map<String, String>,
)

private fun AnnotatedString.Builder.appendStyled(
    value: String,
    tags: List<CommentTag>,
    linkColor: Color,
    link: String?,
    onOpenLink: ((String) -> Unit)?,
) {
    if (value.isEmpty()) return
    val start = length
    append(value)
    val decorations = mutableListOf<TextDecoration>()
    if (tags.any { tag -> tag.name == "u" } || tags.hasCss("text-decoration", "underline")) {
        decorations += TextDecoration.Underline
    }
    if (tags.any { tag -> tag.name == "s" } || tags.hasCss("text-decoration", "line-through")) {
        decorations += TextDecoration.LineThrough
    }
    addStyle(
        SpanStyle(
            color = if (link != null) linkColor else Color.Unspecified,
            fontWeight =
                if (
                    tags.any { tag -> tag.name == "b" || tag.name == "strong" } ||
                    tags.hasCss("font-weight", "bold")
                ) {
                    FontWeight.Bold
                } else {
                    null
                },
            fontStyle =
                if (tags.any { tag -> tag.name == "i" } || tags.hasCss("font-style", "italic")) {
                    FontStyle.Italic
                } else {
                    null
                },
            textDecoration =
                when (decorations.size) {
                    0 -> if (link == null) null else TextDecoration.Underline
                    1 -> decorations.single()
                    else -> TextDecoration.combine(decorations)
                },
        ),
        start,
        length,
    )
    if (link != null) {
        addLink(
            LinkAnnotation.Url(
                url = link,
                linkInteractionListener = { onOpenLink?.invoke(link) },
            ),
            start,
            length,
        )
    }
}

private fun List<CommentTag>.hasCss(
    property: String,
    value: String,
): Boolean =
    asReversed().any { tag ->
        tag.name == "span" &&
            tag.attributes["style"]
                ?.split(';')
                ?.mapNotNull { declaration ->
                    val parts = declaration.split(':', limit = 2)
                    if (parts.size == 2) parts[0].trim().lowercase() to parts[1].trim().lowercase() else null
                }?.any { (key, current) -> key == property && current == value } == true
    }

private fun List<CommentTag>.lastAnchor(): String? =
    lastOrNull { tag -> tag.name == "a" }?.attributes?.get("href")

private fun parseAttributes(value: String): Map<String, String> =
    ATTRIBUTE.findAll(value).associate { match ->
        val attributeValue =
            sequenceOf(match.groupValues[2], match.groupValues[3], match.groupValues[4])
                .firstOrNull(String::isNotEmpty)
                .orEmpty()
        match.groupValues[1].lowercase() to attributeValue
    }

private fun String.decodeHtmlEntities(): String =
    replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(NUMERIC_ENTITY) { match ->
            val raw = match.groupValues[1]
            val code =
                if (raw.startsWith("x", ignoreCase = true)) {
                    raw.drop(1).toIntOrNull(16)
                } else {
                    raw.toIntOrNull()
                }
            code?.takeIf { it in Char.MIN_VALUE.code..Char.MAX_VALUE.code }?.toChar()?.toString() ?: match.value
        }

private val ACCEPTED_TAGS = setOf("a", "b", "br", "i", "img", "s", "span", "strong", "u")
private val TAG = Regex("""<\s*(/?)\s*([A-Za-z][A-Za-z0-9]*)\b([^>]*)>""")
private val ATTRIBUTE =
    Regex("""([A-Za-z_:][A-Za-z0-9_:.-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
private val AUTO_LINK = Regex("""https?://[A-Za-z0-9%:/@._?&=#*!+;~-]+""", RegexOption.IGNORE_CASE)
private val NUMERIC_ENTITY = Regex("""&#(x[0-9A-Fa-f]+|[0-9]+);""")
