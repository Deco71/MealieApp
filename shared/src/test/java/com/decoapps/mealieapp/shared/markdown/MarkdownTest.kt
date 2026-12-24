package com.decoapps.mealieapp.shared.markdown

import com.decoapps.mealieapp.shared.markdown.MdBlock.Heading
import com.decoapps.mealieapp.shared.markdown.MdBlock.Image
import com.decoapps.mealieapp.shared.markdown.MdBlock.ListBlock
import com.decoapps.mealieapp.shared.markdown.MdBlock.Paragraph
import com.decoapps.mealieapp.shared.markdown.MdInline.Bold
import com.decoapps.mealieapp.shared.markdown.MdInline.Italic
import com.decoapps.mealieapp.shared.markdown.MdInline.LineBreak
import com.decoapps.mealieapp.shared.markdown.MdInline.Link
import com.decoapps.mealieapp.shared.markdown.MdInline.Strike
import com.decoapps.mealieapp.shared.markdown.MdInline.Text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {

    private fun parse(s: String) = Markdown.parse(s)

    @Test
    fun `plain text and line breaks`() {
        assertEquals(listOf(Paragraph(listOf(Text("Taglia la cipolla"), LineBreak, Text("e falla rosolare.")))), parse("Taglia la cipolla\ne falla rosolare."))
        assertEquals(2, parse("Uno.\n\nDue.").size)
        assertEquals(emptyList<MdBlock>(), parse("  \n "))
    }

    @Test
    fun `inline formatting`() {
        val p = parse("Usa **burro** e *sale*, non ~~olio~~. Vedi [qui](https://x.it) e `200°C`.").single() as Paragraph
        assertEquals(
            listOf(
                Text("Usa "), Bold(listOf(Text("burro"))), Text(" e "), Italic(listOf(Text("sale"))), Text(", non "),
                Strike(listOf(Text("olio"))), Text(". Vedi "), Link("https://x.it", listOf(Text("qui"))), Text(" e "),
                MdInline.Code("200°C"), Text("."),
            ),
            p.content,
        )
    }

    @Test
    fun `headings and lists`() {
        val blocks = parse("## Impasto\n\n1. Farina\n2. Uova\n\n- [x] fatto\n- [ ] da fare")
        assertEquals(Heading(2, listOf(Text("Impasto"))), blocks[0])
        val ordered = blocks[1] as ListBlock
        assertTrue(ordered.ordered)
        assertEquals(1, ordered.start)
        assertEquals(listOf(Paragraph(listOf(Text("Uova")))), ordered.items[1].blocks)
        val tasks = blocks[2] as ListBlock
        assertEquals(listOf(true, false), tasks.items.map { it.checked })
        assertEquals(listOf(Paragraph(listOf(Text("da fare")))), tasks.items[1].blocks)
    }

    @Test
    fun `ordered list keeps its first number`() {
        assertEquals(3, (parse("3. tre\n4. quattro").single() as ListBlock).start)
    }

    @Test
    fun `images are blocks of their own, in place`() {
        val blocks = parse("Stendi la sfoglia ![sfoglia](/api/media/a.jpg) poi piegala.")
        assertEquals(
            listOf(Paragraph(listOf(Text("Stendi la sfoglia"))), Image("/api/media/a.jpg", "sfoglia"), Paragraph(listOf(Text("poi piegala.")))),
            blocks,
        )
    }

    @Test
    fun `html images from Mealie's insert asset button`() {
        val step = "Impasta.\n\n<img src=\"https://mealie.local/api/media/recipes/r1/assets/foto.jpg\" height=\"100%\" width=\"100%\"/>\n\nPoi riposa."
        val blocks = parse(step)
        assertEquals(Image("https://mealie.local/api/media/recipes/r1/assets/foto.jpg", ""), blocks[1])
        assertEquals(3, blocks.size)
        // Inline in a paragraph too, with a <br>.
        val inline = parse("Prima<br>dopo <img src='/a.png' alt=\"A\">")
        assertEquals(listOf(Paragraph(listOf(Text("Prima"), LineBreak, Text("dopo"))), Image("/a.png", "A")), inline)
    }

    @Test
    fun `tables, quotes, code and rules`() {
        val blocks = parse("| Pezzo | Peso |\n|---|---|\n| Uova | 2 |\n\n> Attenzione: **caldo**\n\n```\nforno 180\n```\n\n---")
        val table = blocks[0] as MdBlock.Table
        assertEquals(listOf(listOf(Text("Pezzo")), listOf(Text("Peso"))), table.header)
        assertEquals(listOf(listOf(listOf(Text("Uova")), listOf(Text("2")))), table.rows)
        assertEquals(MdBlock.Quote(listOf(Paragraph(listOf(Text("Attenzione: "), Bold(listOf(Text("caldo"))))))), blocks[1])
        assertEquals(MdBlock.Code("forno 180"), blocks[2])
        assertEquals(MdBlock.Rule, blocks[3])
    }

    @Test
    fun `escapes, entities and autolinks`() {
        assertEquals(listOf(Paragraph(listOf(Text("2 * 3 & <4>")))), parse("2 \\* 3 &amp; &lt;4&gt;"))
        val p = parse("Vedi https://mealie.io").single() as Paragraph
        assertEquals(Link("https://mealie.io", listOf(Text("https://mealie.io"))), p.content.last())
    }

    @Test
    fun `Mealie image addresses`() {
        assertEquals("/api/media/recipes/r/assets/a.jpg", mealieImagePath("/api/media/recipes/r/assets/a.jpg"))
        assertEquals("/api/media/recipes/r/assets/a.jpg", mealieImagePath("https://mealie.home/api/media/recipes/r/assets/a.jpg", "https://mealie.home"))
        // Inserted from the web app opened at another address of the same server.
        assertEquals("/api/media/recipes/r/assets/a.jpg", mealieImagePath("http://192.168.1.5:9000/api/media/recipes/r/assets/a.jpg", "https://mealie.home"))
        assertEquals("/sub/a.png", mealieImagePath("https://x.it/sub/a.png", "https://x.it/"))
        assertEquals(null, mealieImagePath("https://images.example.com/pasta.jpg", "https://mealie.home"))
        assertEquals(null, mealieImagePath("//cdn.example.com/a.png"))
    }

    @Test
    fun `numeric entities, those that are no character included`() {
        assertEquals("è €", Markdown.run { (Markdown.parse("&#232; &#x20AC;").single() as Paragraph).content.plainText() })
        // Beyond Unicode, half of a pair, nothing: left as written, and no crash.
        listOf("&#9999999;", "&#x110000;", "&#xD800;", "&#0;").forEach {
            assertEquals(it, Markdown.run { (Markdown.parse(it).single() as Paragraph).content.plainText() })
        }
    }
}
