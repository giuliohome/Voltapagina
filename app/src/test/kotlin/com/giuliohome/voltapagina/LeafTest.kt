package com.giuliohome.voltapagina

import com.giuliohome.voltapagina.eye.Print
import com.giuliohome.voltapagina.page.Framing
import com.giuliohome.voltapagina.page.Layout
import com.giuliohome.voltapagina.page.Page
import com.giuliohome.voltapagina.page.sentencesIn
import com.giuliohome.voltapagina.speech.Narration
import com.giuliohome.voltapagina.speech.Phrase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeafTest {

    @Test
    fun `se la pagina finisce a metà di una frase la voce resta sospesa`() {
        assertEquals("Davanti c'era,", phrases("Davanti c'era").single().text)
        assertEquals("Davanti c'era il mare.", phrases("Davanti c'era il mare.").single().text)
    }

    @Test
    fun `un titolo è senza punto, ma non è una frase a metà`() {
        assertEquals("Il ritorno", phrases("Il ritorno\nEra tardi.").first().text)
        assertEquals("Il resto è ancora da leggere", "Il ritorno", phrases("Il ritorno", isComplete = false).single().text)
    }

    @Test
    fun `la pausa lunga è fra un capoverso e l'altro, non fra una pagina e l'altra`() =
        assertEquals(listOf(false, true, false), phrases("Era tardi. Il bosco finì.\nDavanti c'era il mare.").map { it.endsParagraph })

    @Test
    fun `la voce può essere già a una riga che lo schermo non ha ancora`() {
        val before = leaf("Era tardi.")
        val now = leaf("Era tardi. Il bosco finì.")
        fun saying(index: Int) = Narration(now.phrase(index))

        assertEquals(0..9, before.sentenceIn(saying(0)))
        assertNull(before.sentenceIn(saying(1)))
        assertEquals(11..24, now.sentenceIn(saying(1)))
        assertNull("Si sente un'altra pagina", leaf("Era tardi. Il bosco finì.", id = 2).sentenceIn(saying(1)))
    }

    /** Le frasi di una pagina, come le riceve la voce. */
    private fun phrases(text: String, isComplete: Boolean = true): List<Phrase> = leaf(text, isComplete).run { page.sentences.indices.map(::phrase) }

    private fun leaf(text: String, isComplete: Boolean = true, id: Int = 1): Leaf {
        val page = Page(
            text, sentencesIn(text), isComplete,
            number = null, leftover = "", heads = emptySet(), places = emptyList(), grams = emptySet(), isCut = false,
        )
        return Leaf(id, page, Layout(Framing.WHOLE, emptyList()), Print(0, 0, 1f, ByteArray(0)), "it")
    }
}
