package com.giuliohome.voltapagina.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTest {

    // Nella foto le righe cominciano a 100 e stanno a 40 una dall'altra. Ogni lettera è larga 10.
    private val page = pageOf("un pendio lento e conti-", "nuo; poi si rompe")

    // ── Dal testo alla foto ──

    @Test
    fun `una parola ha un posto nella foto, o due se va a capo`() {
        assertEquals(listOf("riga 1, da 150 a 180"), placesOf("poi"))
        assertEquals(listOf("riga 0, da 280 a 330", "riga 1, da 100 a 130"), placesOf("continuo"))
    }

    private fun placesOf(word: String): List<String> {
        val start = page.text.indexOf(word)
        val spots = page.spots(start..<start + word.length)
        return spots.map { "riga ${page.strokes.indexOf(it.stroke)}, da ${it.from.toInt()} a ${it.to.toInt()}" }
    }

    // ── Dalla foto al testo ──

    @Test
    fun `sotto il dito c'è la lettera più vicina`() {
        assertEquals(page.text.indexOf("poi"), page.letterAt(155f, 45f))
        assertEquals("Un po' oltre la fine della riga", page.text.lastIndex, page.letterAt(320f, 45f))
        assertNull("Sotto non c'è niente", page.letterAt(155f, 100f))
    }

    @Test
    fun `in tutte le pagine ogni lettera si può toccare`() {
        for (page in allPages().map { it.read() }) {
            for (at in page.text.indices) {
                val spot = page.spots(at..at).singleOrNull() ?: continue
                assertTrue("«${page.text[at]}» al posto $at", spot.from <= spot.to)
                val middle = (spot.from + spot.to) / 2
                assertEquals(at.toFloat(), page.letterAt(middle, spot.stroke.middleAt(middle))!!.toFloat(), 1f)
            }
        }
    }

    @Test
    fun `toccare una parola lasciata a metà vale per l'ultima intera`() {
        val page = pageOf("e che dà nome al ter-")

        assertEquals(page.text.lastIndex, page.letterAt(275f, 0f))
    }

    // ── Già letta ──

    private val old = listOf(
        "Quel ramo del lago di Como, che volge a",
        "mezzogiorno, tra due catene non interrotte",
        "di monti, tutto a seni e a golfi, vien a",
    )
    private val new = "La costiera, formata dal deposito di tre"
    private val known = pageOf(*old.toTypedArray())

    @Test
    fun `una riga già letta si riconosce anche se letta un po' diversa`() {
        assertEquals(true, known.has("Quel rarno del 1ago di Como, che volge a"))
        assertEquals("Va a capo altrove", true, known.has("che volge a mezzogiorno, tra due"))
        assertEquals("Con una foto brutta", true, known.has("mezzogiomo, tra dve catene non interrolte"))
        assertEquals(false, known.has(new))
        assertNull("Due parole si trovano dappertutto", known.has("di Como"))
        assertNull("Le lettere sono quasi le stesse", pageOf("Capitolo secondo").has("Capitolo terzo"))
    }

    @Test
    fun `una pagina letta un po' male si riconosce, e nessuna somiglia a un'altra`() {
        val pages = allPages().map { found -> found.layout.rows.map { row -> found.readingsOf(row).joinToString(" ") { it.text } }.filter { it.length > 30 } }
        for (lines in pages) {
            val page = listOf(pageOf(*lines.toTypedArray()))
            // Una lettera sbagliata ogni venti, tutte e due le volte che si guarda.
            fun misread(start: Int) = lines.map { line -> line.mapIndexed { at, letter -> if (at % 20 == start && letter.isLetter()) 'x' else letter }.joinToString("") }
            assertTrue(lines.first(), listOf(pageOf(*misread(3).toTypedArray())).contain(misread(12)))
            // Alcune sono la stessa pagina, fotografata in un altro modo.
            for (other in pages) if (other.none { it.take(20) in page.single().text }) assertFalse("${lines.first()} / ${other.first()}", page.contain(other))
        }
    }

    @Test
    fun `una pagina già letta si riconosce anche se le sue righe stanno in due pagine`() = assertTrue(listOf(page, known).contain(old + page.text))

    @Test
    fun `una riga nuova su tante può essere sfuggita la prima volta`() {
        val lines = allPages().first().let { found -> found.layout.rows.map { row -> found.readingsOf(row).joinToString(" ") { it.text } } }
        assertTrue(listOf(pageOf(*lines.toTypedArray())).contain(listOf("Alessandro Manzoni") + lines))
    }

    @Test
    fun `se di righe ce ne sono poche ne basta una nuova, e qualcosa da leggere c'è`() {
        for (at in 0..old.size) assertFalse(listOf(page, known).contain(old.take(at) + new + old.drop(at)))
        val talk = listOf("– Chi è?", "– Io.", "– Tu chi?", "– Il gatto.", "– Entra.", "– Grazie.", "– Hai fame?", "– Sì, tanta.")
        assertFalse("Anche se sono righe corte", listOf(known).contain(old + talk))
    }

    @Test
    fun `una pagina di poche parole si riconosce solo se sono proprio quelle`() {
        for (words in listOf(listOf("A mia madre.", "E a Laura."), listOf("Fine"))) {
            assertTrue(listOf(pageOf(*words.toTypedArray())).contain(words))
        }
        assertFalse(listOf(known).contain(listOf("di Como")))
    }
}
