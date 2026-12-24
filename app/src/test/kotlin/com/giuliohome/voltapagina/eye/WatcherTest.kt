package com.giuliohome.voltapagina.eye

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WatcherTest {

    private val watcher = Watcher()
    private var now = 0L

    /** Un libro chiaro su un tavolo scuro. La pagina comincia al punto [left], e [lamp] è quanta luce c'è. */
    private fun book(left: Int = 100, lamp: Float = 1f) = photoOf(320, 240) { x, _ -> ((if (x < left) 80 else 200) * lamp).toInt() }

    /**
     * Per [lasts] millisecondi qualcosa attraversa la pagina da destra a sinistra: una mano, o l'ombra di un foglio che si alza.
     * [light] è quanto è chiaro. Poi c'è la pagina nuova, che vista in piccolo è uguale a quella di prima.
     */
    private fun turning(millis: Long, lasts: Long, light: Int): Photo {
        val from = 320 - (220 * millis / lasts).toInt()
        return photoOf(320, 240) { x, _ -> if (x < 100) 80 else if (millis < lasts && x in from..from + 40) light else 200 }
    }

    /**
     * Fa passare [scene], un'immagine ogni decimo di secondo. Dice dopo quanti millisecondi conviene guardare, o null se in
     * dieci secondi non conviene mai.
     */
    private fun timeToLook(scene: (millis: Long) -> Photo): Long? {
        val start = now
        return (0L..10_000 step 100).firstOrNull { millis ->
            now = start + millis
            watcher.isTime(scene(millis), now)
        }
    }

    /** Aspetta il momento buono, e guarda. */
    private fun looks(isEnough: Boolean) {
        timeToLook { book() }
        watcher.looked(now, isEnough)
    }

    @Test
    fun `guarda appena tutto è fermo`() {
        assertEquals(300L, timeToLook { book() })
    }

    @Test
    fun `in mano trema sempre un po', e dopo un secondo guarda lo stesso`() {
        assertEquals(1_000L, timeToLook { millis -> book(left = if (millis % 200 == 0L) 100 else 105) })
    }

    @Test
    fun `se non sta mai fermo, dopo quattro secondi guarda lo stesso, e poi ogni tanto`() {
        fun shaking(millis: Long) = book(left = if (millis % 200 == 0L) 100 else 140)

        repeat(2) {
            assertEquals(4_000L, timeToLook(::shaking))
            watcher.looked(now, isEnough = false)
        }
    }

    @Test
    fun `se lo sguardo non è bastato, dopo un secondo ci riprova`() {
        looks(isEnough = false)

        assertEquals(1_000L, timeToLook { book() })
    }

    // ── Dopo uno sguardo che è bastato ──

    @Test
    fun `finché non si muove niente non riguarda`() {
        looks(isEnough = true)

        assertNull(timeToLook { book() })
    }

    @Test
    fun `una luce che si accende non è una pagina che si volta`() {
        looks(isEnough = true)

        // La luce si moltiplica: la carta passa da 200 a 240, il tavolo da 80 a 96.
        assertNull(timeToLook { book(lamp = 1.2f) })
    }

    @Test
    fun `voltata la pagina, guarda appena torna la quiete`() {
        looks(isEnough = true)

        assertEquals(500L + 300, timeToLook { millis -> turning(millis, lasts = 500, light = 40) })
    }

    @Test
    fun `se la pagina si volta piano, aspetta che abbia finito`() {
        looks(isEnough = true)
        now += 10_000 // Intanto la voce arriva in fondo.

        assertEquals(800L + 300, timeToLook { millis -> turning(millis, lasts = 800, light = 170) })
    }

    @Test
    fun `se per un attimo una mano copre tutto, poi guarda di nuovo`() {
        looks(isEnough = true)

        // Lì sotto la pagina può essere stata voltata.
        assertEquals(200L + 300, timeToLook { millis -> if (millis < 200) photoOf(320, 240) { _, _ -> 0 } else book() })
    }

    @Test
    fun `se la pagina si è voltata proprio mentre guardava, guarda di nuovo`() {
        looks(isEnough = true)

        // La prima immagine dopo lo sguardo è già diversa.
        assertEquals(300L, timeToLook { book(left = 150) })
    }

    @Test
    fun `si accorge anche di un libro che scivola piano piano`() {
        looks(isEnough = true)

        assertNotNull(timeToLook { millis -> book(left = 100 + millis.toInt() / 100) })
    }
}
