package com.decoapps.mealieapp.shared.markdown

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.Alignment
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
    /** Tables as one card per row (small screens) instead of a grid. */
    val tableAsCards: Boolean = false,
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
    if (style.tableAsCards) TableCards(table, columns, style, modifier) else GridTable(table, columns, style, modifier)
}

/**
 * A table as a grid. Each column is as wide as its content needs (up to
 * [MAX_COLUMN]); narrow tables stretch to the full width, wide ones scroll
 * sideways under a fixed first column.
 */
@Composable
private fun GridTable(table: MdBlock.Table, columns: Int, style: MarkdownStyle, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val headerStyle = style.text.copy(fontWeight = FontWeight.SemiBold)
    val natural = remember(table, style, density) {
        (0 until columns).map { c ->
            val cells = listOf(table.header.getOrNull(c) to headerStyle) + table.rows.map { it.getOrNull(c) to style.text }
            val widest = cells.maxOf { (cell, textStyle) ->
                if (cell.isNullOrEmpty()) 0 else measurer.measure(cell.toAnnotatedString(style), textStyle, maxLines = 1).size.width
            }
            with(density) { widest.toDp() }.coerceIn(MIN_COLUMN, MAX_COLUMN)
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 12.dp
        val needed = natural.fold(0.dp) { sum, w -> sum + w } + gap * (columns - 1)
        val widths = if (needed < maxWidth) {
            // Room to spare: share it out, wider columns getting more.
            val extra = maxWidth - needed
            val content = natural.fold(0.dp) { sum, w -> sum + w }
            natural.map { it + extra * (it / content) }
        } else {
            natural
        }
        val scrolls = needed > maxWidth && columns > 1
        // A wide table scrolls sideways under its first column, which stays put
        // so each row keeps its name. All rows share one scroll position.
        val frozen = if (scrolls) widths[0] else 0.dp
        val moving = if (scrolls) widths.drop(1) else widths
        val scroll = rememberScrollState()

        @Composable
        fun row(cells: List<List<MdInline>>, cellStyle: TextStyle, isHeader: Boolean = false) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (scrolls) {
                    InlineText(cells.getOrElse(0) { emptyList() }, style, cellStyle, Modifier.width(frozen))
                    Box(Modifier.weight(1f)) {
                        Row(
                            Modifier.fadingEdges(scroll).horizontalScroll(scroll),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            moving.forEachIndexed { i, w -> InlineText(cells.getOrElse(i + 1) { emptyList() }, style, cellStyle, Modifier.width(w)) }
                        }
                        // On the header: arrows to the sides with more columns.
                        if (isHeader) {
                            if (scroll.value > 0) ScrollHint("‹", style, Modifier.align(Alignment.CenterStart))
                            if (scroll.value < scroll.maxValue) ScrollHint("›", style, Modifier.align(Alignment.CenterEnd))
                        }
                    }
                } else {
                    widths.forEachIndexed { c, w -> InlineText(cells.getOrElse(c) { emptyList() }, style, cellStyle, Modifier.width(w)) }
                }
            }
        }

        Column(Modifier.fillMaxWidth()) {
            if (table.header.isNotEmpty()) {
                row(table.header, headerStyle, isHeader = true)
                Box(Modifier.fillMaxWidth().height(1.dp).background(style.accent.copy(alpha = 0.7f)))
            }
            table.rows.forEachIndexed { i, cells ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(style.accent.copy(alpha = 0.4f)))
                row(cells, style.text)
            }
        }
    }
}

/**
 * A table for a small round screen: one card per row, each value with its
 * column's name ("Ragù 2 mestoli"). The first value leads the card, in bold.
 */
@Composable
private fun TableCards(table: MdBlock.Table, columns: Int, style: MarkdownStyle, modifier: Modifier) {
    val label = SpanStyle(color = style.accent, fontWeight = FontWeight.Normal)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(style.blockSpacing)) {
        table.rows.forEach { cells ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(style.codeBackground).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(columns) { c ->
                    val value = cells.getOrElse(c) { emptyList() }
                    if (value.isNotEmpty()) {
                        val name = table.header.getOrNull(c)?.let { Markdown.run { it.plainText() } }.orEmpty().trim()
                        val text = remember(value, name, style) {
                            buildAnnotatedString {
                                if (name.isNotEmpty()) {
                                    withStyle(label) { append(name) }
                                    append("  ")
                                }
                                append(value.toAnnotatedString(style))
                            }
                        }
                        val textStyle = if (c == 0) style.text.copy(fontWeight = FontWeight.SemiBold) else style.text
                        BasicText(text, style = textStyle)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollHint(arrow: String, style: MarkdownStyle, modifier: Modifier) {
    BasicText(
        arrow,
        modifier.clip(RoundedCornerShape(50)).background(style.codeBackground).padding(horizontal = 8.dp),
        style = style.text.copy(color = style.accent, fontWeight = FontWeight.Bold),
    )
}

/** Fades the sides a table can still scroll to, so the user sees there is more. */
private fun Modifier.fadingEdges(scroll: ScrollState, width: Dp = 32.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 3)
        if (scroll.value < scroll.maxValue) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = size.width - w, endX = size.width),
                topLeft = Offset(size.width - w, 0f),
                size = Size(w, size.height),
                blendMode = BlendMode.DstOut,
            )
        }
        if (scroll.value > 0) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = 0f, endX = w),
                size = Size(w, size.height),
                blendMode = BlendMode.DstOut,
            )
        }
    }

private val MIN_COLUMN = 48.dp
private val MAX_COLUMN = 200.dp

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
