package com.giuliohome.voltapagina.eye

import kotlin.math.abs
import kotlin.math.max
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderTest {

    /**
     * Le righe in una mappa di 200 × 100 punti. La rete vede del testo in quelli che vanno bene a [isText], e ne è sicura quanto
     * dice [trust].
     */
    private fun foundWhere(scaleX: Float = 1f, scaleY: Float = 1f, trust: Float = 0.9f, isText: (x: Int, y: Int) -> Boolean) =
        strokesIn(FloatArray(200 * 100) { if (isText(it % 200, it / 200)) trust else 0f }, 200, 100, scaleX, scaleY)

    // ── La mappa ──

    @Test
    fun `una riga ha il posto e l'altezza che ha nella foto, anche se la mappa è più piccola`() {
        // Un punto della mappa ne vale 4 × 3: nella foto la riga va da 40 a 199, e da 60 a 74.
        val stroke = foundWhere(scaleX = 4f, scaleY = 3f) { x, y -> x in 10..49 && y in 20..24 }.strokes.single()

        assertEquals(40f, stroke.left, 2f)
        assertEquals(199f, stroke.right, 2f)
        assertEquals(67f, stroke.middleAt(120f), 0.01f)
        assertEquals(15f, stroke.thickness, 0.01f)
    }

    @Test
    fun `una lettera più alta delle altre non cambia l'altezza della riga`() {
        // Dalla riga, alta 5, ne spunta una alta 12.
        val stroke = foundWhere { x, y -> x in 10..189 && y in 20..24 || x in 50..59 && y in 13..24 }.strokes.single()

        assertEquals(5f, stroke.thickness, 0.01f)
    }

    @Test
    fun `la linea di mezzo segue la riga fino alla piega del libro`() {
        // È diritta fino a metà, poi scende di 20 punti.
        fun middleAt(x: Int) = 60 + max(0, x - 100) * max(0, x - 100) / 320f
        val stroke = foundWhere(scaleX = 2f, scaleY = 2f) { x, y -> x in 20..180 && abs(y - middleAt(x)) <= 3 }.strokes.single()

        // Nella foto tutto è grande il doppio.
        for (x in listOf(20, 60, 100, 140, 180)) assertEquals("In $x", 2 * middleAt(x), stroke.middleAt(2f * x), 2f)
    }

    @Test
    fun `una riga ad arco resta una sola`() {
        // Dall'alto se ne vedono prima i due capi, staccati: si uniscono solo 20 punti più in basso.
        assertEquals(1, foundWhere { x, y -> x in 20..180 && abs(y - 60 + (x - 100) * (x - 100) / 320f) <= 3 }.strokes.size)
    }

    @Test
    fun `due righe vicine restano due`() {
        val strokes = foundWhere { x, y -> x in 10..189 && (y in 20..24 || y in 26..30) }.strokes

        assertEquals(listOf(22f, 28f), strokes.map { it.middleAt(100f) })
    }

    @Test
    fun `due righe unite dalla lettera grande che le precede restano due, e cominciano dopo`() {
        val strokes = foundWhere { x, y -> x in 10..29 && y in 18..36 || x in 10..189 && (y in 20..24 || y in 30..34) }.strokes

        assertEquals(listOf(22f, 32f), strokes.map { it.middleAt(100f) })
        assertEquals(listOf(5f, 5f), strokes.map { it.thickness })
        for (stroke in strokes) assertEquals(30f, stroke.left, 0.5f)
    }

    @Test
    fun `due righe che si toccano in un punto restano due, e intere`() {
        val strokes = foundWhere { x, y -> x in 100..102 && y in 20..34 || x in 10..189 && (y in 20..24 || y in 30..34) }.strokes

        assertEquals(listOf(22f, 32f), strokes.map { it.middleAt(100f) })
        for (stroke in strokes) assertEquals(179f, stroke.width, 0.5f)
    }

    @Test
    fun `le macchie e i granelli non sono righe`() {
        assertEquals("Una figura", 0, foundWhere(trust = 0.4f) { x, y -> x in 10..99 && y in 20..69 }.strokes.size)
        assertEquals("Un granello", 0, foundWhere { x, y -> x in 10..12 && y in 20..22 }.strokes.size)
    }

    @Test
    fun `una pagina di traverso si riconosce`() {
        fun isText(x: Int, y: Int) = x in 10..89 && y in 10..69 && y % 10 < 5

        assertTrue(foundWhere { x, y -> isText(y, x) }.isSideways)
        assertFalse(foundWhere { x, y -> isText(x, y) }.isSideways)
        assertFalse("Una scritta sul bordo non basta", foundWhere { x, y -> isText(x, y) || x in 100..119 && y in 10..69 }.isSideways)
    }

    // ── La rete ──

    @Test
    fun `alla rete arriva una foto con i lati multipli di 32, lunghi al massimo 960`() {
        val sizes = mapOf(
            (1440 to 1080) to (960 to 736),
            (1080 to 1440) to (736 to 960),
            // Una foto piccola resta com'è.
            (640 to 480) to (640 to 480),
        )
        for ((size, expected) in sizes) {
            var seen: Pair<Int, Int>? = null
            val finder = Finder { _, shape ->
                seen = shape[3] to shape[2]
                FloatArray(shape[2] * shape[3])
            }
            finder.find(photoOf(size.first, size.second) { _, _ -> 255 })

            assertEquals(expected, seen)
        }
    }

    @Test
    fun `in una foto grande ritrova la riga al suo posto`() {
        val photo = photoOf(1920, 1080) { x, y -> if (x in 400..1199 && y in 500..539) 0 else 255 }
        val stroke = Finder(darkIsText).find(photo).strokes.single()

        assertEquals(400f, stroke.left, 2f)
        assertEquals(1199f, stroke.right, 2f)
        assertEquals(519.5f, stroke.middleAt(800f), 1f)
        assertEquals(40f, stroke.thickness, 1f)
    }
}

/** Una rete che prende per testo tutto quello che è scuro. */
internal val darkIsText = Net { input, shape -> FloatArray(shape[2] * shape[3]) { if (input[it] < 0) 1f else 0f } }
