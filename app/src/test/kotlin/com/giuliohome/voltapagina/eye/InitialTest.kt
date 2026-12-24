package com.giuliohome.voltapagina.eye

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InitialTest {

    /** Un rettangolo di inchiostro. */
    private class Ink(val across: IntRange, val down: IntRange)

    /** Tre righe fitte accanto alla lettera, e altre che cominciano sotto. */
    private val text = List(3) { Ink(210..390, 93 + 40 * it..106 + 40 * it) } + List(2) { Ink(100..390, 213 + 40 * it..226 + 40 * it) }

    /** Una «E» alta come le prime tre righe. */
    private val e = listOf(Ink(100..114, 80..189), Ink(100..180, 80..94), Ink(100..165, 128..140), Ink(100..180, 175..189))

    /** Quello che si trova nell'angolo dove comincia il testo. Le lettere basse sono alte 14, e le righe stanno a 40 una dall'altra. */
    private fun find(ink: List<Ink>, start: Float = 210f, lean: Float = 0f): Stroke? {
        val photo = photoOf(400, 300) { x, y ->
            val straight = (y - lean * x).toInt()
            if (ink.any { x in it.across && straight in it.down }) 40 else 220
        }
        val left = minOf(start, 100f) - 17
        return photo.initialIn(Corner(left, right = start + 210, start, middle = 100 + lean * left, lean, letters = 14f, above = 90f, below = 108f))
    }

    @Test
    fun `una lettera alta tre righe si trova, con il suo posto`() {
        val letter = find(e + text)!!

        assertEquals(100f, letter.left, 2f)
        assertEquals(181f, letter.right, 2f)
        assertEquals("La metà", 135f, letter.middleAt(140f), 2f)
        assertEquals("L'altezza", 110f, letter.thickness * INITIAL_HEIGHT, 3f)
    }

    @Test
    fun `si trova anche se la pagina è storta`() {
        val letter = find(e + text, lean = 0.05f)!!

        assertEquals(135f + 0.05f * 140, letter.middleAt(140f), 2f)
        assertEquals(0.05f, letter.slope, 0.005f)
    }

    @Test
    fun `l'accento fa parte della lettera`() {
        val letter = find(e + Ink(130..145, 62..72) + text)!!

        assertEquals("Dalla cima dell'accento al piede", 128f, letter.thickness * INITIAL_HEIGHT, 3f)
    }

    @Test
    fun `se un tratto sottile si perde, il pezzo che si è staccato resta`() {
        // Una «U» con il fondo così sottile che non si vede.
        val letter = find(listOf(Ink(100..114, 80..189), Ink(136..142, 80..170)) + text)!!

        assertEquals(143f, letter.right, 2f)
    }

    @Test
    fun `nel ritratto c'è solo la lettera, e si vede dove arriva a ogni altezza`() {
        // La coda di una «Q» va avanti sotto la prima parola.
        val letter = find(e + Ink(180..240, 178..189) + text.filterNot { it.down.first in 160..190 })!!

        assertEquals("Accanto alla prima riga", 181f, letter.inkBetween(-50f, -42f)!!.endInclusive, 2f)
        assertEquals("Nel mezzo è più stretta", 115f, letter.inkBetween(-30f, -15f)!!.endInclusive, 2f)
        assertEquals("In fondo c'è la coda", 241f, letter.inkBetween(45f, 52f)!!.endInclusive, 2f)
        assertNull("Più su non c'è", letter.inkBetween(-90f, -70f))
        // Le righe che le stanno accanto non si vedono: a destra della «E», in cima, c'è solo carta.
        assertTrue(letter.initial!!.lightAt(letter.initial!!.width - 2, letter.initial!!.height / 2) > 200)
    }

    @Test
    fun `dove non c'è una lettera grande non si trova niente`() {
        assertNull("Un rientro", find(text))
        assertNull("Una maiuscola appena più alta", find(listOf(Ink(180..200, 80..106)) + text))
        assertNull("Un filo diritto", find(listOf(Ink(150..153, 60..189)) + text))
        assertNull("Una riga di titolo", find(listOf(Ink(100..395, 75..115))))
    }

    @Test
    fun `quello che arriva da fuori non è una lettera`() {
        assertNull("Un dito", find(listOf(Ink(0..150, 90..160)) + text))
        assertNull("Una figura che va giù", find(listOf(Ink(100..180, 80..299)) + text))
    }

    @Test
    fun `una riga normale non è una lettera grande`() {
        val line = Stroke(0f, 100f, 14f, doubleArrayOf(50.0))

        assertFalse(line.isInitial)
        assertNull(line.inkBetween(-10f, 10f))
        assertNotNull(find(e + text)!!.inkBetween(-10f, 10f))
    }
}
