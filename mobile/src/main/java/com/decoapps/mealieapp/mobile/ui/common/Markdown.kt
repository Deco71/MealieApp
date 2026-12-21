package com.decoapps.mealieapp.mobile.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

/**
 * Text that may hold the little Markdown Mealie's editor writes: headings,
 * lists, **bold**, *italic* and links. Anything else shows as plain text.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val text = remember(markdown, linkColor) { markdownToAnnotated(markdown, linkColor) }
    Text(text, modifier = modifier, style = style, color = color)
}

private val INLINE = Regex("""\*\*(.+?)\*\*|__(.+?)__|(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?!\w)|(?<!\w)_(?!\s)(.+?)(?<!\s)_(?!\w)|\[([^]]+)]\(([^)\s]+)\)|<[^>]+>""")

fun markdownToAnnotated(markdown: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
    val lines = markdown.trim().replace("\r\n", "\n").lines()
    lines.forEachIndexed { index, rawLine ->
        var line = rawLine
        val heading = Regex("^\\s{0,3}#{1,6}\\s+").find(line)
        val bullet = Regex("^\\s*[-*+]\\s+").find(line)
        when {
            heading != null -> {
                line = line.substring(heading.range.last + 1)
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { inline(line, linkColor) }
            }
            bullet != null -> {
                append("•  ")
                inline(line.substring(bullet.range.last + 1), linkColor)
            }
            else -> inline(line, linkColor)
        }
        if (index < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.inline(text: String, linkColor: Color) {
    var last = 0
    INLINE.findAll(text).forEach { match ->
        append(text.substring(last, match.range.first))
        val g = match.groupValues
        when {
            g[1].isNotEmpty() || g[2].isNotEmpty() ->
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(g[1] + g[2], linkColor) }
            g[3].isNotEmpty() || g[4].isNotEmpty() ->
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(g[3] + g[4], linkColor) }
            g[5].isNotEmpty() -> withLink(
                LinkAnnotation.Url(
                    g[6],
                    TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                ),
            ) { append(g[5]) }
            else -> Unit // HTML tag: dropped
        }
        last = match.range.last + 1
    }
    append(text.substring(last))
}
