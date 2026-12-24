package com.giuliohome.voltapagina.eye

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintTest {

    /** Una riga di lettere finte: sbarre nere larghe 8 punti. */
    private fun isLetter(x: Int, y: Int) = x in 72..415 && y in 100..140 && x % 24 < 8

    /** Come succede davvero, la riga trovata è un po' più corta: la prima e l'ultima lettera sporgono. */
    private val stroke = Stroke(left = 80f, right = 406f, thickness = 20f, curve = doubleArrayOf(120.0))

    /** La pagina con quella riga, e poco sotto una figura nera. Da metà riga in poi, in [within] punti, la luce cala di [loss]. */
    private fun page(loss: Float, within: Float) = photoOf(480, 240) { x, y ->
        val light = 1 - loss * ((x - 240) / within).coerceIn(0f, 1f)
        ((if (isLetter(x, y) || y in 160..219) 40 else 210) * light).toInt()
    }

    private fun Print.inkAt(x: Int, y: Int) = ink[y * width + x].toInt() and 0xFF

    private fun assertOnlyLetters(print: Print) {
        var palest = 255
        var darkest = 0
        for (y in 0..<print.height) for (x in 0..<print.width) {
            if (isLetter(x, y)) palest = minOf(palest, print.inkAt(x, y)) else darkest = maxOf(darkest, print.inkAt(x, y))
        }
        // Sotto un decimo non si vede.
        assertTrue("Sulle lettere almeno $palest, altrove fino a $darkest", palest > 230 && darkest < 26)
    }

    @Test
    fun `restano solo le lettere, anche verso la piega dove la carta è più scura`() {
        assertOnlyLetters(printOf(page(loss = 0.5f, within = 240f), listOf(stroke)))
    }

    @Test
    fun `l'ombra del telefono non lascia traccia`() {
        // Il bordo dell'ombra è sfumato: su un libro vero, circa mezzo centimetro.
        assertOnlyLetters(printOf(page(loss = 0.4f, within = 60f), listOf(stroke)))
    }

    @Test
    fun `le lettere grandi di un titolo restano piene`() {
        val title = Stroke(left = 200f, right = 280f, thickness = 80f, curve = doubleArrayOf(120.0))
        val print = printOf(photoOf(480, 240) { x, y -> if (x in 210..269 && y in 60..179) 40 else 210 }, listOf(title))

        assertEquals(255, print.inkAt(240, 120))
    }

    @Test
    fun `le righe tagliate dal bordo della foto si ristampano fin dove si vedono`() {
        // Una in cima e una in fondo, larghe quanto la foto.
        val cut = listOf(5.0, 235.0).map { Stroke(left = 0f, right = 479f, thickness = 20f, curve = doubleArrayOf(it)) }
        val print = printOf(photoOf(480, 240) { x, y -> if (x % 24 < 8 && y !in 15..224) 40 else 210 }, cut)

        assertEquals(listOf(255, 255), listOf(0, 239).map { print.inkAt(0, it) })
    }

    @Test
    fun `una foto grande si rimpicciolisce, e l'inchiostro resta al suo posto`() {
        // Una riga storta: scende di 300 punti in 1800. Verso la fine c'è una lettera quadrata, da 2100 a 2159 e da 525 a 584.
        val leaning = Stroke(left = 600f, right = 2400f, thickness = 60f, curve = doubleArrayOf(450.0, 150.0))
        val print = printOf(photoOf(3000, 900) { x, y -> if (x in 2100..2159 && y in 525..584) 40 else 210 }, listOf(leaning))

        assertEquals("Un punto della stampa ne vale uno e mezzo della foto", 1.5f, print.step, 0f)
        // Nella stampa la lettera va da 1400 a 1439, e da 350 a 389.
        assertEquals(listOf(0, 255, 255, 0), listOf(1390, 1405, 1435, 1450).map { print.inkAt(it, 370) })
        assertEquals(listOf(0, 255, 255, 0), listOf(340, 355, 385, 400).map { print.inkAt(1420, it) })
    }
}
