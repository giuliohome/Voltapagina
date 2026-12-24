package com.giuliohome.voltapagina.eye

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoTest {

    // 10 20 30
    // 40 50 60
    private val tiny = photoOf(3, 2) { x, y -> 10 * (3 * y + x + 1) }

    @Test
    fun `fra un punto e l'altro la luce cambia a poco a poco`() {
        assertEquals(15f, tiny.lightAt(0.5f, 0f), 0f)
        assertEquals("In mezzo a quattro punti è la loro media", 30f, tiny.lightAt(0.5f, 0.5f), 0f)
    }

    @Test
    fun `fuori dal bordo continua il bordo`() {
        assertEquals(10f, tiny.lightAt(-5f, -5f), 0f)
        assertEquals(60f, tiny.lightAt(9f, 9f), 0f)
    }

    @Test
    fun `rimpicciolita è chiara come prima, e un filo sottile si vede ancora`() {
        // Un filo nero largo un punto, su carta bianca.
        val thread = photoOf(100, 100) { x, _ -> if (x == 51) 0 else 255 }
        val small = thread.shrunkTo(30, 30)

        assertEquals(thread.average(), small.average(), 0.5f)
        assertTrue(small.rows().all { row -> row.any { it < 200 } })
    }

    @Test
    fun `girata di un quarto, l'angolo in alto a sinistra va in alto a destra`() {
        assertEquals(listOf(listOf(40, 10), listOf(50, 20), listOf(60, 30)), tiny.turned(1).rows())
    }

    @Test
    fun `dopo quattro quarti di giro torna com'era`() {
        var photo = tiny
        for (quarters in 1..3) {
            photo = photo.turned(1)
            assertEquals("Un quarto alla volta o tutti insieme è lo stesso", tiny.turned(quarters).rows(), photo.rows())
        }

        assertEquals(tiny.rows(), photo.turned(1).rows())
    }
}

/** Una foto finta: [light] dice quanto è chiaro ogni punto. */
internal fun photoOf(width: Int, height: Int, light: (x: Int, y: Int) -> Int) =
    Photo(width, height, ByteArray(width * height) { light(it % width, it / width).toByte() })

/** Quanto sono chiari i punti di una foto, riga per riga. */
internal fun Photo.rows(): List<List<Int>> = List(height) { y -> List(width) { x -> lightAt(x, y) } }
