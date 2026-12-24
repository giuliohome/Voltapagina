package com.giuliohome.voltapagina.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.giuliohome.voltapagina.page.foundIn
import com.giuliohome.voltapagina.page.layoutOf
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LensTest {

    private val window = Rect(100f, 200f, 700f, 1000f)

    @Test
    fun `dal dito alla foto e ritorno si torna allo stesso punto`() {
        val lens = Lens(Offset(500f, 700f), Offset(540f, 1200f), scale = 0.8f, turn = 7f)
        assertClose(Offset(123f, 456f), lens.toPhoto(lens.toScreen(Offset(123f, 456f))))
    }

    @Test
    fun `la foto riempie la finestra, comunque fosse girato il telefono`() {
        // L'angolo in alto a sinistra della finestra, nella foto raddrizzata.
        val corners = mapOf(0 to Offset(0f, 0f), 1 to Offset(600f, 0f), 2 to Offset(600f, 800f), 3 to Offset(0f, 450f))
        for ((quarters, corner) in corners) {
            val lens = lensOn(window, 600f, if (quarters % 2 == 0) 800f else 450f, quarters)
            assertClose(corner, lens.toPhoto(window.topLeft), "$quarters")
        }
    }

    @Test
    fun `in una finestra di un'altra forma la foto ci sta tutta`() {
        val wide = lensOn(Rect(0f, 0f, 800f, 600f), photoWidth = 600f, photoHeight = 800f, quarters = 0)
        assertClose(Offset(400f, 0f), wide.toScreen(Offset(300f, 0f)))
        val tall = lensOn(Rect(0f, 0f, 600f, 800f), photoWidth = 800f, photoHeight = 600f, quarters = 0)
        assertClose(Offset(0f, 400f), tall.toScreen(Offset(0f, 300f)))
    }

    @Test
    fun `la riga che si sente si vede tutta, in ogni pagina e su ogni schermo`() {
        val rooms = listOf(Rect(40f, 200f, 1040f, 1700f), Rect(40f, 0f, 1900f, 800f), Rect(60f, 200f, 1500f, 2200f))
        for (name in listOf("capitolo", "colonne", "dialoghi", "note", "poesia", "inglese", "aperto")) {
            val layout = foundIn(name).layout
            val columns = Columns(layout)
            for (room in rooms) for (line in layout.rows.flatMap { it.strokes }) {
                val lens = columns.lensFor(line, room, largest = 40f)!!
                val seen = listOf(line.left, (line.left + line.right) / 2, line.right).map { lens.toScreen(Offset(it, line.middleAt(it))) }
                assertTrue("$name: $seen fuori da $room", seen.all { it.x >= room.left - 1 && it.x <= room.right + 1 && it.y > room.top && it.y < room.bottom })
                assertTrue("$name: ${line.thickness * lens.scale}", line.thickness * lens.scale < 100f)
            }
        }
    }

    @Test
    fun `una colonna alla volta, larga quanto lo schermo`() {
        val layout = foundIn("colonne").layout
        val columns = Columns(layout)
        val room = Rect(0f, 0f, 1000f, 1500f)
        val left = columns.lensFor(layout.rows[3].strokes.first(), room, 100f)!!
        val right = columns.lensFor(layout.rows[layout.rows.size - 3].strokes.first(), room, 100f)!!
        assertTrue("${left.center} ${right.center}", right.center.x - left.center.x > 0.8f * room.width / left.scale)
    }

    @Test
    fun `in un libro aperto ogni pagina si raddrizza da sola`() {
        val layout = foundIn("aperto").layout
        val columns = Columns(layout)
        val leans = layout.rows.map { it.strokes.first() }.filter { it.width > 20 * it.thickness }.map { line ->
            val lens = columns.lensFor(line, window, 100f)!!
            val (start, end) = listOf(line.left, line.right).map { lens.toScreen(Offset(it, line.middleAt(it))) }
            (end.y - start.y) / (end.x - start.x)
        }
        assertTrue("$leans", leans.size > 30 && leans.all { abs(it) < 0.025f })
    }

    @Test
    fun `una lettera grande si guarda con la sua riga`() {
        val layout = foundIn("lettera").layout
        val row = layout.rows.single { it.hasInitial }
        val (letter, line) = row.strokes.map { Columns(layout).lensFor(it, Rect(0f, 0f, 1000f, 700f), 100f) }
        assertEquals(line, letter)
    }

    @Test
    fun `senza righe non c'è niente da guardare`() {
        val layout = foundIn("capitolo").layout
        assertEquals(null, Columns(layoutOf(emptyList(), 1000, 1000)).lensFor(null, window, 40f))
        // Prima che la voce cominci si guarda l'inizio.
        assertEquals(Columns(layout).lensFor(layout.rows.first().strokes.first(), window, 40f), Columns(layout).lensFor(null, window, 40f))
    }

    @Test
    fun `a metà strada l'ingrandimento è a metà strada anche per l'occhio`() {
        val near = Lens(Offset.Zero, Offset.Zero, scale = 1f, turn = 0f)
        val far = Lens(Offset(10f, 0f), Offset(0f, 20f), scale = 4f, turn = 10f)
        assertEquals(near, lerp(near, far, 0f))
        assertEquals(2f, lerp(near, far, 0.5f).scale, 0.001f)
        assertEquals(4f, lerp(near, far, 1f).scale, 0.001f)
    }

    private fun assertClose(expected: Offset, actual: Offset, message: String = "") {
        assertEquals("$message $actual", expected.x, actual.x, 0.5f)
        assertEquals("$message $actual", expected.y, actual.y, 0.5f)
    }
}
