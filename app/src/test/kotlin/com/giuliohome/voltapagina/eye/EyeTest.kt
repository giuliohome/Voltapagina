package com.giuliohome.voltapagina.eye

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EyeTest {

    /** Otto righe. Ognuna comincia più nera di come finisce: così si capisce da che parte è girata. */
    private val page = photoOf(256, 320) { x, y ->
        when {
            x !in 32..223 || y !in 48..239 || y % 24 >= 8 -> 230
            x < 80 -> 0
            else -> 90
        }
    }

    /** Quante volte ha cercato le righe. */
    private var looks = 0
    private val finder = Finder { input, shape ->
        looks++
        darkIsText.run(input, *shape)
    }

    /** Legge bene solo le righe diritte. */
    private val letters = Letters({ input, (_, _, height, width) ->
        val middle = height / 2 * width
        val isUpright = input[middle + width / 8] < input[middle + width * 7 / 8]
        floatArrayOf(0f, if (isUpright) 0.95f else 0.5f, 0f)
    }, alphabet = "a")

    private val eye = Eye(finder, letters)

    @Test
    fun `una pagina capovolta o di traverso si raddrizza`() {
        for (quarters in 0..3) {
            // Ogni volta un occhio nuovo, che non sa niente.
            val glance = Eye(finder, letters).glance(Frame(page.turned(quarters)))

            assertTrue("Girata di $quarters quarti", glance.isClear && glance.photo.rows() == page.rows())
            assertEquals("Quello che manca per raddrizzarla", (4 - quarters) % 4, glance.turn)
        }
    }

    @Test
    fun `la volta dopo prova subito dal verso giusto`() {
        val upsideDown = Frame(page.turned(2))
        eye.glance(upsideDown)
        looks = 0

        assertTrue(eye.glance(upsideDown).isClear)
        assertEquals(1, looks)
    }

    @Test
    fun `se la fotocamera sa di essere di traverso, non va per tentativi`() {
        assertTrue(eye.glance(Frame(page.turned(3), turn = 1)).isClear)
        assertEquals(1, looks)
    }

    @Test
    fun `davanti a un foglio bianco non insiste`() {
        val glance = eye.glance(Frame(photoOf(256, 320) { _, _ -> 230 }))

        assertEquals(emptyList<String>(), glance.lines)
        assertEquals(1, looks)
    }

    @Test
    fun `se non vede niente sa dire quando è colpa del buio`() {
        val blind = Eye(Finder { _, shape -> FloatArray(shape[2] * shape[3]) }, letters)
        fun glanceAt(light: Int) = blind.glance(Frame(photoOf(256, 320) { _, _ -> light }))

        assertTrue(glanceAt(20).isDark)
        assertFalse("Un tavolo scuro non è il buio", glanceAt(100).isDark)
    }

    @Test
    fun `dice quanto sono alte le lettere basse, non tutta la riga`() {
        assertEquals(8f, eye.glance(Frame(page)).letterHeight, 0.01f)
    }

    @Test
    fun `della pagina accanto legge qualcosa anche se ha due righe sole`() {
        // Venti righe a sinistra, tutte larghe 200. Due a destra, larghe 120.
        val spread = photoOf(512, 512) { x, y ->
            val isText = x in 24..<224 && y < 480 || x in 288..<408 && y in 24..<72
            if (isText && y % 24 < 8) 0 else 230
        }
        val lengths = Letters({ _, shape -> FloatArray(4).also { it[if (shape[3] > 500) 1 else 2] = 1f } }, alphabet = "ab")
        val lines = Eye(finder, lengths).glance(Frame(spread)).lines

        assertEquals("b", lines.last())
        assertTrue("$lines", lines.dropLast(1).all { it == "a" })
    }

    @Test
    fun `di una pagina lunga legge solo qualche riga, da cima a fondo, e mai le più corte`() {
        // Quaranta righe, una sì e una no di una parola sola. Le altre sono medie in cima e lunghe in fondo.
        val long = photoOf(256, 960) { x, y ->
            val width = if (y / 24 % 2 == 1) 20 else if (y < 480) 130 else 200
            if (y % 24 < 8 && x - 24 in 0..<width) 0 else 230
        }
        // Dalla lunghezza la rete dice «a», «b» o «c».
        val lengths = Letters({ _, shape -> FloatArray(5).also { it[1 + shape[3] / 250] = 1f } }, alphabet = "abc")
        val lines = Eye(finder, lengths).glance(Frame(long)).lines

        assertEquals(listOf("b", "c"), lines.distinct())
        assertTrue("$lines", lines.size < 8)
    }
}
