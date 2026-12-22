package com.decoapps.mealieapp.shared.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How Markdown looks; each app builds one from its own theme. */
@Immutable
data class MarkdownStyle(
    /** Body text, color included. */
    val text: TextStyle,
    /** Headings by level (1, 2, 3…); deeper levels use the last one. */
    val headings: List<TextStyle>,
    val linkColor: Color,
    /** Behind inline code and code blocks. */
    val codeBackground: Color,
    /** Quote bar, rules and table lines. */
    val accent: Color,
    val blockSpacing: Dp = 8.dp,
    /** The watch has no browser: there links are only colored. */
    val linksClickable: Boolean = true,
)

/** [blocks] one under the other. [image] draws an image block (each app loads them its own way). */
@Composable
fun MarkdownBlocks(
    blocks: List<MdBlock>,
    style: MarkdownStyle,
    modifier: Modifier = Modifier,
    image: @Composable (MdBlock.Image) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(style.blockSpacing)) {
        blocks.forEach { MarkdownBlock(it, style, image = image) }
    }
}

/** Markdown source parsed and drawn; see [MarkdownBlocks]. */
@Composable
fun MarkdownText(
    markdown: String,
    style: MarkdownStyle,
    modifier: Modifier = Modifier,
    image: @Composable (MdBlock.Image) -> Unit,
) {
    val blocks = remember(markdown) { Markdown.parse(markdown) }
    MarkdownBlocks(blocks, style, modifier, image)
}

@Composable
fun MarkdownBlock(
    block: MdBlock,
    style: MarkdownStyle,
    modifier: Modifier = Modifier,
    image: @Composable (MdBlock.Image) -> Unit,
) {
    when (block) {
        is MdBlock.Paragraph -> InlineText(block.content, style, style.text, modifier)
        is MdBlock.Heading -> {
            val heading = style.headings.getOrElse(block.level - 1) { style.headings.lastOrNull() ?: style.text }
            InlineText(block.content, style, heading, modifier)
        }
        is MdBlock.ListBlock -> Column(modifier, verticalArrangement = Arrangement.spacedBy(style.blockSpacing / 2)) {
            block.items.forEachIndexed { i, item ->
                val marker = when {
                    item.checked == true -> "☑"
                    item.checked == false -> "☐"
                    block.ordered -> "${block.start + i}."
                    else -> "•"
                }
                Row {
                    BasicText(marker, Modifier.widthIn(min = 20.dp).padding(end = 6.dp), style = style.text)
                    MarkdownBlocks(item.blocks, style.copy(blockSpacing = style.blockSpacing / 2), Modifier.weight(1f), image)
                }
            }
        }
        is MdBlock.Quote -> Row(modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(style.accent))
            MarkdownBlocks(
                block.blocks,
                style.copy(text = style.text.copy(fontStyle = FontStyle.Italic)),
                Modifier.padding(start = 10.dp).weight(1f),
                image,
            )
        }
        is MdBlock.Code -> BasicText(
            block.text,
            modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(style.codeBackground).padding(8.dp),
            style = style.text.copy(fontFamily = FontFamily.Monospace, fontSize = style.text.fontSize * 0.9f),
        )
        is MdBlock.Table -> Table(block, style, modifier)
        is MdBlock.Image -> Box(modifier) { image(block) }
        MdBlock.Rule -> Box(modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(style.accent.copy(alpha = 0.5f)))
    }
}

@Composable
private fun Table(table: MdBlock.Table, style: MarkdownStyle, modifier: Modifier) {
    val columns = maxOf(table.header.size, table.rows.maxOfOrNull { it.size } ?: 0)
    if (columns == 0) return
    val line = style.accent.copy(alpha = 0.4f)
    Column(modifier.fillMaxWidth()) {
        @Composable
        fun row(cells: List<List<MdInline>>, cellStyle: TextStyle) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(columns) { c ->
                    InlineText(cells.getOrElse(c) { emptyList() }, style, cellStyle, Modifier.weight(1f))
                }
            }
        }
        if (table.header.isNotEmpty()) {
            row(table.header, style.text.copy(fontWeight = FontWeight.SemiBold))
            Box(Modifier.fillMaxWidth().height(1.dp).background(style.accent.copy(alpha = 0.7f)))
        }
        table.rows.forEachIndexed { i, cells ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(line))
            row(cells, style.text)
        }
    }
}

@Composable
private fun InlineText(content: List<MdInline>, style: MarkdownStyle, textStyle: TextStyle, modifier: Modifier) {
    val text = remember(content, style) { content.toAnnotatedString(style) }
    BasicText(text, modifier, style = textStyle)
}

fun List<MdInline>.toAnnotatedString(style: MarkdownStyle): AnnotatedString = buildAnnotatedString {
    fun add(nodes: List<MdInline>) {
        nodes.forEach { node ->
            when (node) {
                is MdInline.Text -> append(node.text)
                is MdInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { add(node.children) }
                is MdInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { add(node.children) }
                is MdInline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { add(node.children) }
                is MdInline.Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = style.codeBackground)) {
                    append("\u2009${node.text}\u2009")
                }
                is MdInline.Link -> {
                    val linkStyle = SpanStyle(color = style.linkColor, textDecoration = TextDecoration.Underline)
                    if (style.linksClickable) {
                        withLink(LinkAnnotation.Url(node.url, TextLinkStyles(linkStyle))) { add(node.children) }
                    } else {
                        withStyle(linkStyle) { add(node.children) }
                    }
                }
                MdInline.LineBreak -> append('\n')
                else -> Unit
            }
        }
    }
    add(this@toAnnotatedString)
}

/**
 * The server path ("/api/media/…") of an image Mealie serves, or null for an
 * image on another site. Mealie's "insert asset" writes the full address the
 * web app was opened with, which may differ from the app's (another host name,
 * a VPN address): any "/api/media/" address counts as Mealie's.
 */
fun mealieImagePath(url: String, serverUrl: String? = null): String? {
    val trimmed = url.trim()
    return when {
        trimmed.startsWith("/") && !trimmed.startsWith("//") -> trimmed
        serverUrl != null && trimmed.startsWith(serverUrl.trimEnd('/') + "/") -> trimmed.removePrefix(serverUrl.trimEnd('/'))
        "/api/media/" in trimmed && (trimmed.startsWith("http://") || trimmed.startsWith("https://")) ->
            trimmed.substring(trimmed.indexOf("/api/media/"))
        else -> null
    }
}
