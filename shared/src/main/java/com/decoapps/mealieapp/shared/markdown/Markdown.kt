package com.decoapps.mealieapp.shared.markdown

import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes as E
import org.intellij.markdown.MarkdownTokenTypes as T
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes as GE
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.flavours.gfm.GFMTokenTypes as GT
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

/** Inline content: text with its formatting. */
sealed interface MdInline {
    data class Text(val text: String) : MdInline
    data class Bold(val children: List<MdInline>) : MdInline
    data class Italic(val children: List<MdInline>) : MdInline
    data class Strike(val children: List<MdInline>) : MdInline
    data class Code(val text: String) : MdInline
    data class Link(val url: String, val children: List<MdInline>) : MdInline
    data object LineBreak : MdInline
}

/** Block content, in reading order. Images are blocks of their own. */
sealed interface MdBlock {
    data class Paragraph(val content: List<MdInline>) : MdBlock
    data class Heading(val level: Int, val content: List<MdInline>) : MdBlock
    data class ListBlock(val ordered: Boolean, val start: Int, val items: List<ListItem>) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Table(val header: List<List<MdInline>>, val rows: List<List<List<MdInline>>>) : MdBlock
    data class Image(val url: String, val alt: String) : MdBlock
    data object Rule : MdBlock
}

/** [checked] is null for a plain item, true/false for a task-list item ("- [x] …"). */
data class ListItem(val checked: Boolean?, val blocks: List<MdBlock>)

/**
 * Markdown as Mealie's web app shows it (GitHub flavour), for recipe steps,
 * descriptions and notes. Mealie also lets HTML through: `<img>` (what its
 * "insert asset" button writes) becomes an image and `<br>` a line break;
 * other tags are dropped. A single line break inside a paragraph is kept,
 * as people type steps line by line.
 */
object Markdown {

    fun parse(source: String): List<MdBlock> {
        val src = source.replace("\r\n", "\n")
        if (src.isBlank()) return emptyList()
        val parser = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
        val text: CharSequence = src // picks the overload that is not deprecated
        val root = parser.buildMarkdownTreeFromString(text)
        return Converter(src).blocks(root.children)
    }

    /** The text alone, formatting and images dropped (search, accessibility, previews). */
    fun plainText(source: String): String = parse(source).joinToString("\n\n") { it.plainText() }.trim()

    private fun MdBlock.plainText(): String = when (this) {
        is MdBlock.Paragraph -> content.plainText()
        is MdBlock.Heading -> content.plainText()
        is MdBlock.ListBlock -> items.mapIndexed { i, item ->
            val marker = if (ordered) "${start + i}." else "•"
            "$marker " + item.blocks.joinToString("\n") { it.plainText() }
        }.joinToString("\n")
        is MdBlock.Quote -> blocks.joinToString("\n") { it.plainText() }
        is MdBlock.Code -> text
        is MdBlock.Table -> (listOf(header) + rows).joinToString("\n") { row -> row.joinToString(" · ") { it.plainText() } }
        is MdBlock.Image, MdBlock.Rule -> ""
    }

    fun List<MdInline>.plainText(): String = joinToString("") {
        when (it) {
            is MdInline.Text -> it.text
            is MdInline.Bold -> it.children.plainText()
            is MdInline.Italic -> it.children.plainText()
            is MdInline.Strike -> it.children.plainText()
            is MdInline.Code -> it.text
            is MdInline.Link -> it.children.plainText()
            MdInline.LineBreak -> "\n"
            is InlineImage -> it.alt
        }
    }
}

/** An image found inside a paragraph, before it is moved out to a block of its own. */
private data class InlineImage(val url: String, val alt: String) : MdInline

private class Converter(private val src: String) {

    private fun ASTNode.text() = src.substring(startOffset, endOffset)

    private fun ASTNode.child(type: IElementType) = children.firstOrNull { it.type == type }

    fun blocks(nodes: List<ASTNode>): List<MdBlock> = nodes.flatMap { block(it) }

    private fun block(node: ASTNode): List<MdBlock> = when (node.type) {
        E.PARAGRAPH -> paragraph(inlines(node.children))
        E.ATX_1, E.ATX_2, E.ATX_3, E.ATX_4, E.ATX_5, E.ATX_6 -> {
            val level = node.type.name.last().digitToInt()
            heading(level, node.child(T.ATX_CONTENT))
        }
        E.SETEXT_1 -> heading(1, node.child(T.SETEXT_CONTENT))
        E.SETEXT_2 -> heading(2, node.child(T.SETEXT_CONTENT))
        E.UNORDERED_LIST, E.ORDERED_LIST -> listOf(list(node))
        E.BLOCK_QUOTE -> listOf(MdBlock.Quote(blocks(node.children.filter { it.type != T.BLOCK_QUOTE })))
        E.CODE_FENCE -> listOf(MdBlock.Code(fence(node)))
        E.CODE_BLOCK -> listOf(MdBlock.Code(indentedCode(node)))
        E.HTML_BLOCK -> html(node.text())
        GE.TABLE -> listOf(table(node))
        T.HORIZONTAL_RULE -> listOf(MdBlock.Rule)
        E.LINK_DEFINITION, T.EOL, T.WHITE_SPACE -> emptyList()
        else -> if (node.children.isNotEmpty()) blocks(node.children) else paragraph(listOf(MdInline.Text(node.text())))
    }

    private fun heading(level: Int, content: ASTNode?): List<MdBlock> {
        val inlines = content?.let { inlines(it.children) }.orEmpty().trimmed()
        return if (inlines.isEmpty()) emptyList() else listOf(MdBlock.Heading(level, inlines))
    }

    private fun list(node: ASTNode): MdBlock.ListBlock {
        val items = node.children.filter { it.type == E.LIST_ITEM }
        val start = items.firstOrNull()?.child(T.LIST_NUMBER)?.text()?.trim()?.trimEnd('.', ')')?.toIntOrNull() ?: 1
        return MdBlock.ListBlock(
            ordered = node.type == E.ORDERED_LIST,
            start = start,
            items = items.map { item ->
                val content = item.children.filter { it.type != T.LIST_BULLET && it.type != T.LIST_NUMBER }
                // The task-list box is a token of the item, or of its first paragraph.
                val box = content.firstOrNull { it.type == GT.CHECK_BOX }
                    ?: content.firstOrNull { it.type == E.PARAGRAPH }?.children?.firstOrNull { it.type == GT.CHECK_BOX }
                val checked = box?.text()?.let { 'x' in it || 'X' in it }
                ListItem(checked, blocks(content.filter { it.type != GT.CHECK_BOX }))
            },
        )
    }

    private fun fence(node: ASTNode): String {
        val lines = node.children.filter { it.type == T.CODE_FENCE_CONTENT || it.type == T.EOL }
        return lines.joinToString("") { it.text() }.trim('\n')
    }

    private fun indentedCode(node: ASTNode): String =
        node.children.joinToString("") { if (it.type == T.CODE_LINE) it.text().removeIndent() else if (it.type == T.EOL) "\n" else "" }
            .trim('\n')

    private fun String.removeIndent(): String {
        var i = 0
        while (i < 4 && i < length && this[i] == ' ') i++
        return substring(i)
    }

    private fun table(node: ASTNode): MdBlock.Table {
        fun cells(row: ASTNode) = row.children.filter { it.type == GT.CELL }.map { inlines(it.children).trimmed() }
        val header = node.child(GE.HEADER)?.let(::cells).orEmpty()
        val rows = node.children.filter { it.type == GE.ROW }.map(::cells)
        return MdBlock.Table(header, rows)
    }

    /** An HTML block: its images and its text, line breaks kept. */
    private fun html(text: String): List<MdBlock> {
        val inlines = mutableListOf<MdInline>()
        var last = 0
        HTML_TAG.findAll(text).forEach { tag ->
            addText(inlines, text.substring(last, tag.range.first))
            htmlTag(tag.value)?.let(inlines::add)
            last = tag.range.last + 1
        }
        addText(inlines, text.substring(last))
        return paragraph(inlines)
    }

    private fun addText(into: MutableList<MdInline>, text: String) {
        val clean = text.replace(Regex("\\s*\\n\\s*"), " ")
        if (clean.isNotEmpty()) into += MdInline.Text(decodeEntities(clean))
    }

    /** `<br>` and `<img src>` mean something; any other tag is dropped. */
    private fun htmlTag(tag: String): MdInline? {
        val name = Regex("^</?\\s*([a-zA-Z0-9]+)").find(tag)?.groupValues?.get(1)?.lowercase()
        return when (name) {
            "br" -> MdInline.LineBreak
            "img" -> attribute(tag, "src")?.let { InlineImage(decodeEntities(it), attribute(tag, "alt")?.let(::decodeEntities).orEmpty()) }
            else -> null
        }
    }

    private fun attribute(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE).find(tag)
            ?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

    // Inline content

    private fun inlines(nodes: List<ASTNode>): List<MdInline> {
        val out = mutableListOf<MdInline>()
        nodes.forEach { inline(it, out) }
        return out.merged()
    }

    private fun inline(node: ASTNode, out: MutableList<MdInline>) {
        when (node.type) {
            E.STRONG -> out += MdInline.Bold(inlines(node.children.filter { it.type != T.EMPH }))
            E.EMPH -> out += MdInline.Italic(inlines(node.children.filter { it.type != T.EMPH }))
            GE.STRIKETHROUGH -> out += MdInline.Strike(inlines(node.children.filter { it.type != GT.TILDE }))
            E.CODE_SPAN -> out += MdInline.Code(
                node.children.filter { it.type != T.BACKTICK }.joinToString("") { it.text() }.replace('\n', ' ').trim(),
            )
            E.INLINE_LINK -> {
                val label = node.child(E.LINK_TEXT)?.let { inlines(it.children.filter { c -> c.type != T.LBRACKET && c.type != T.RBRACKET }) }
                val url = node.child(E.LINK_DESTINATION)?.text()?.trim('<', '>')
                if (url != null) out += MdInline.Link(url, label.orEmpty().ifEmpty { listOf(MdInline.Text(url)) }) else label?.let(out::addAll)
            }
            E.FULL_REFERENCE_LINK, E.SHORT_REFERENCE_LINK ->
                (node.child(E.LINK_TEXT) ?: node.child(E.LINK_LABEL))?.let { label ->
                    out += inlines(label.children.filter { it.type != T.LBRACKET && it.type != T.RBRACKET })
                }
            E.AUTOLINK -> node.child(T.AUTOLINK)?.text()?.let { out += MdInline.Link(it, listOf(MdInline.Text(it))) }
            GT.GFM_AUTOLINK -> node.text().let { url ->
                val href = if (url.startsWith("www.")) "https://$url" else url
                out += MdInline.Link(href, listOf(MdInline.Text(url)))
            }
            E.IMAGE -> {
                val link = node.child(E.INLINE_LINK)
                val alt = link?.child(E.LINK_TEXT)?.let { Markdown.run { inlines(it.children.filter { c -> c.type != T.LBRACKET && c.type != T.RBRACKET }).plainText() } }
                val url = link?.child(E.LINK_DESTINATION)?.text()?.trim('<', '>')
                if (url != null) out += InlineImage(url, alt.orEmpty())
            }
            T.HTML_TAG -> htmlTag(node.text())?.let(out::add)
            T.HARD_LINE_BREAK, T.EOL -> out += MdInline.LineBreak
            T.WHITE_SPACE -> out += MdInline.Text(" ")
            T.ESCAPED_BACKTICKS -> out += MdInline.Text(node.text().replace("\\", ""))
            else ->
                if (node.children.isNotEmpty()) node.children.forEach { inline(it, out) }
                else out += MdInline.Text(decodeEntities(unescape(node.text())))
        }
    }

    /** A paragraph, split around the images it holds. */
    private fun paragraph(inlines: List<MdInline>): List<MdBlock> {
        val blocks = mutableListOf<MdBlock>()
        var run = mutableListOf<MdInline>()
        fun flush() {
            val content = run.merged().trimmed()
            if (content.isNotEmpty()) blocks += MdBlock.Paragraph(content)
            run = mutableListOf()
        }
        inlines.forEach {
            if (it is InlineImage) {
                flush()
                blocks += MdBlock.Image(it.url, it.alt)
            } else {
                run += it.withoutImages()
            }
        }
        flush()
        return blocks
    }

    /** Images nested in bold or links cannot be blocks: their alt text stays. */
    private fun MdInline.withoutImages(): MdInline = when (this) {
        is InlineImage -> MdInline.Text(alt)
        is MdInline.Bold -> MdInline.Bold(children.map { it.withoutImages() })
        is MdInline.Italic -> MdInline.Italic(children.map { it.withoutImages() })
        is MdInline.Strike -> MdInline.Strike(children.map { it.withoutImages() })
        is MdInline.Link -> MdInline.Link(url, children.map { it.withoutImages() })
        else -> this
    }

    private fun List<MdInline>.merged(): List<MdInline> {
        val out = mutableListOf<MdInline>()
        forEach {
            val prev = out.lastOrNull()
            if (it is MdInline.Text && prev is MdInline.Text) out[out.lastIndex] = MdInline.Text(prev.text + it.text) else out += it
        }
        return out
    }

    /** Without leading and trailing line breaks and blanks. */
    private fun List<MdInline>.trimmed(): List<MdInline> {
        val list = toMutableList()
        while (list.firstOrNull().let { it == MdInline.LineBreak || (it is MdInline.Text && it.text.isBlank()) }) list.removeAt(0)
        while (list.lastOrNull().let { it == MdInline.LineBreak || (it is MdInline.Text && it.text.isBlank()) }) list.removeAt(list.lastIndex)
        (list.firstOrNull() as? MdInline.Text)?.let { list[0] = MdInline.Text(it.text.trimStart()) }
        (list.lastOrNull() as? MdInline.Text)?.let { list[list.lastIndex] = MdInline.Text(it.text.trimEnd()) }
        // Blanks around a line break come from the source's indentation.
        for (i in list.indices) {
            val item = list[i]
            if (item is MdInline.Text) {
                var t = item.text
                if (list.getOrNull(i - 1) == MdInline.LineBreak) t = t.trimStart()
                if (list.getOrNull(i + 1) == MdInline.LineBreak) t = t.trimEnd()
                list[i] = MdInline.Text(t)
            }
        }
        return list.filterNot { it is MdInline.Text && it.text.isEmpty() }
    }

    private companion object {
        val HTML_TAG = Regex("<[^>]+>")
        val ESCAPE = Regex("""\\([!-/:-@\[-`{-~])""")
        val ENTITY = Regex("&(#\\d+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")
        val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0")

        fun unescape(text: String) = ESCAPE.replace(text, "$1")

        fun decodeEntities(text: String): String = ENTITY.replace(text) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                else -> NAMED[e]
            } ?: m.value
        }
    }
}
