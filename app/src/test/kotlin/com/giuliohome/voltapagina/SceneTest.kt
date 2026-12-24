package com.giuliohome.voltapagina

import com.giuliohome.voltapagina.eye.Print
import com.giuliohome.voltapagina.page.Page
import com.giuliohome.voltapagina.page.PageBuilder
import com.giuliohome.voltapagina.page.foundIn
import com.giuliohome.voltapagina.speech.Narration
import com.giuliohome.voltapagina.speech.Pace
import org.junit.Assert.assertEquals
import org.junit.Test

/** Quando si vede la pagina e quando la stanza. */
class SceneTest {

    private val found = foundIn("capitolo")
    private val whole = leaf(1, found.read())

    private fun leaf(id: Int, page: Page) = Leaf(id, page, found.layout, Print(1, 1, 1f, ByteArray(1)), "it")

    private fun saying(leaf: Leaf) = Narration(leaf.phrase(0), pace = Pace.SPEAKING, left = 100)

    @Test
    fun `senza pagine c'è la stanza`() {
        assertEquals(Scene.Room, sceneOf(emptyList(), Narration()))
    }

    @Test
    fun `la pagina che si sente si vede, anche se intanto ne è arrivata un'altra`() {
        assertEquals(Scene.Paper(whole), sceneOf(listOf(whole, leaf(2, whole.page)), saying(whole)))
    }

    @Test
    fun `una pagina appena trovata si vede prima ancora di sentirla`() {
        val fresh = leaf(2, PageBuilder("it").page(isComplete = false))
        assertEquals(Scene.Paper(fresh), sceneOf(listOf(whole, fresh), Narration()))
    }

    @Test
    fun `finita la pagina si torna nella stanza`() {
        assertEquals(Scene.Room, sceneOf(listOf(whole), Narration()))
    }
}
