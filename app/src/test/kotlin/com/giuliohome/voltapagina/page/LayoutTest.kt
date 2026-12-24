package com.giuliohome.voltapagina.page

import com.giuliohome.voltapagina.eye.INITIAL_HEIGHT
import com.giuliohome.voltapagina.eye.Stroke
import com.giuliohome.voltapagina.eye.fitCurve
import kotlin.math.abs
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {

    private fun stroke(left: Number, right: Number, y: Number, size: Number = 14) =
        Stroke(left.toFloat(), right.toFloat(), thickness = size.toFloat(), curve = doubleArrayOf(y.toDouble()))

    /** Righe piene, una ogni 40 punti. */
    private fun column(left: Int, right: Int, top: Int, lines: Int) = List(lines) { stroke(left, right, top + 40 * it) }

    private fun look(strokes: List<Stroke>) = layoutOf(strokes, photoWidth = 1000, photoHeight = 2000)

    /** Tutti i tratti delle righe, nell'ordine in cui si leggono. */
    private val Layout.strokes get() = rows.flatMap { it.strokes }

    private fun List<Stroke>.places() = map { "da ${it.left.toInt()} a ${it.right.toInt()}, alta ${it.middleAt(it.left).toInt()}" }

    // ── In che ordine ──

    /** Comunque si trovino nella foto, le righe si leggono nell'ordine in cui sono scritte qui. */
    private fun checkOrder(strokes: List<Stroke>) = assertEquals(strokes.places(), look(strokes.reversed()).strokes.places())

    @Test
    fun `due colonne sotto un titolo - il titolo, poi tutta quella a sinistra`() = checkOrder(
        listOf(stroke(300, 700, y = 100, size = 20)) + column(100, 480, top = 180, lines = 5) + column(520, 900, top = 180, lines = 5),
    )

    @Test
    fun `un titolo in mezzo a due colonne - prima tutto quello che sta sopra`() = checkOrder(
        column(100, 480, top = 100, lines = 3) + column(520, 900, top = 100, lines = 3) +
            stroke(150, 850, y = 260, size = 20) +
            column(100, 480, top = 340, lines = 3) + column(520, 900, top = 340, lines = 3),
    )

    @Test
    fun `l'ultima parola di un titolo centrato e una battuta breve - non si toccano, ma vengono una dopo l'altra`() = checkOrder(
        listOf(stroke(200, 800, y = 100, size = 20), stroke(440, 560, y = 150, size = 20), stroke(130, 300, y = 220)) +
            column(100, 900, top = 260, lines = 5),
    )

    @Test
    fun `due pagine affiancate - tutta quella a sinistra, con il suo numero, poi l'altra`() {
        val left = column(50, 480, top = 100, lines = 6) + stroke(250, 280, y = 400)
        val right = column(560, 950, top = 110, lines = 6) + stroke(740, 770, y = 410)
        checkOrder(left + right)

        val rows = look(left + right).rows
        assertEquals("Ogni pagina ha la sua cima", listOf(0, 7), rows.indices.filter { rows[it].isTop })
        assertEquals("E il suo fondo", listOf(6, 13), rows.indices.filter { rows[it].isBottom })
    }

    @Test
    fun `un capitolo comincia nella pagina di destra - il suo titolo viene dopo quella di sinistra`() =
        checkOrder(column(50, 480, top = 100, lines = 6) + stroke(660, 850, y = 100, size = 20) + column(560, 950, top = 220, lines = 3))

    @Test
    fun `un capitolo comincia nella pagina di sinistra - quello che sta in cima all'altra viene dopo`() =
        checkOrder(column(50, 480, top = 300, lines = 6) + stroke(700, 820, y = 60) + column(560, 950, top = 140, lines = 9))

    @Test
    fun `la fine di un capoverso, più corta del rientro, viene dopo la riga che ha sopra`() = checkOrder(
        column(100, 900, top = 100, lines = 3) + stroke(140, 900, y = 220) + stroke(100, 135, y = 260) + stroke(140, 900, y = 300) +
            column(100, 900, top = 340, lines = 3),
    )

    @Test
    fun `un numero al centro viene prima della battuta breve che ha sotto`() = checkOrder(
        column(100, 900, top = 100, lines = 3) + stroke(490, 510, y = 260) + stroke(140, 300, y = 340) +
            column(100, 900, top = 380, lines = 3),
    )

    @Test
    fun `il titolo corrente e il numero sono una riga sola, la prima`() {
        val title = stroke(400, 600, y = 30)
        // Il numero sta più a destra del testo.
        val number = stroke(930, 960, y = 30)

        assertEquals(listOf(title, number), look(column(100, 900, top = 100, lines = 5) + number + title).rows.first().strokes)
    }

    // ── Quanto si vede ──

    @Test
    fun `della pagina accanto, che esce dalla foto, non si legge niente`() {
        val page = column(230, 770, top = 100, lines = 8)
        for (beside in listOf(column(5, 200, top = 100, lines = 8), column(800, 995, top = 100, lines = 8))) {
            val layout = look(page + beside)

            assertEquals(Framing.WHOLE, layout.framing)
            assertEquals(page.places(), layout.strokes.places())
        }
    }

    @Test
    fun `se la pagina accanto è un dialogo non si leggono nemmeno le battute che si vedono intere`() {
        val page = column(50, 600, top = 100, lines = 10)
        // Escono dalla foto solo le righe lunghe, una su tre.
        val beside = List(10) { stroke(680, if (it % 3 == 0) 995 else 800, y = 100 + 40 * it) }

        assertEquals(page.places(), look(page + beside).strokes.places())
    }

    @Test
    fun `se esce dalla foto un bel pezzo della pagina, è tagliata`() {
        assertEquals(Framing.CUT, look(column(100, 998, top = 100, lines = 8)).framing)

        val dialogue = List(9) { stroke(100, if (it % 2 == 0) 400 else 998, y = 100 + 40 * it) }
        assertEquals("Anche se le righe intere sono di più", Framing.CUT, look(dialogue).framing)
    }

    @Test
    fun `anche se escono solo alcune righe, la pagina è tagliata`() =
        assertEquals(Framing.CUT, look(column(100, 900, top = 100, lines = 8) + column(100, 998, top = 420, lines = 2)).framing)

    @Test
    fun `se una riga tocca il bordo di sopra o di sotto, può essercene un'altra fuori`() {
        assertEquals(Framing.CUT, look(column(100, 900, top = 10, lines = 8)).framing)
        assertEquals(Framing.CUT, look(column(100, 900, top = 1700, lines = 8)).framing)
        assertEquals(Framing.WHOLE, look(column(100, 900, top = 60, lines = 8)).framing)
    }

    @Test
    fun `con tre righe si vede poco, senza righe niente`() {
        assertEquals(Framing.SPARSE, look(column(100, 900, top = 100, lines = 3)).framing)
        assertEquals(Framing.EMPTY, look(emptyList()).framing)
    }

    @Test
    fun `i segni sottili a margine non sono righe`() {
        val page = column(100, 900, top = 100, lines = 5)

        assertEquals(page.places(), look(page + stroke(40, 80, y = 180, size = 4)).strokes.places())
    }

    // ── I margini ──

    @Test
    fun `anche in una pagina storta si vede chi rientra e chi finisce prima`() {
        val page = listOf(
            stroke(100, 900, y = 100),
            stroke(100, 500, y = 140),
            stroke(140, 900, y = 180),
            stroke(100, 900, y = 220),
            stroke(100, 900, y = 260),
        )
        for (lean in listOf(0f, 0.1f, -0.1f)) {
            val layout = look(page.map { it.leaning(lean) })
            assertEquals(lean, layout.lean, 0.001f)
            assertEquals(listOf(2), layout.rows.indices.filter { layout.rows[it].indent > 1 })
            assertEquals(listOf(1), layout.rows.indices.filter { layout.rows[it].shortfall > 1 })
        }
    }

    /** Come si vede con il telefono un po' girato: andando a destra scende di [lean], andando in basso si sposta a sinistra. */
    private fun Stroke.leaning(lean: Float): Stroke {
        val y = middleAt(left)
        val middle = y + lean * (left + right) / 2
        return Stroke(left - lean * y, right - lean * y, thickness, doubleArrayOf(middle.toDouble(), (lean * width / 2).toDouble()))
    }

    @Test
    fun `anche in una pagina curva una riga corta segue quella che ha sopra`() {
        val rows = look(List(8) { arched(100, if (it == 4) 160 else 900, y = 100 + 40 * it) }).rows

        assertEquals("Sono tutte una sotto l'altra", listOf(0), rows.indices.filter { rows[it].gapAbove == null })
        assertEquals(listOf(4), rows.indices.filter { rows[it].shortfall > 1 })
    }

    /** Come in un libro aperto: in mezzo alla pagina la riga sta 60 punti più in basso che ai lati. */
    private fun arched(left: Int, right: Int, y: Int): Stroke {
        val heights = listOf(left, (left + right) / 2, right).map { y + 60 - 60 * ((it - 500) / 400.0).pow(2) }
        return Stroke(left.toFloat(), right.toFloat(), 14f, fitCurve(doubleArrayOf(-1.0, 0.0, 1.0), heights.toDoubleArray(), 2))
    }

    @Test
    fun `in un dialogo rientrano quasi tutte, ma il margine è quello delle altre`() {
        // Solo una riga su sei continua una battuta.
        val rows = look(List(18) { stroke(if (it % 6 == 3) 100 else 140, 600, y = 100 + 40 * it) }).rows

        assertEquals(listOf(3, 9, 15), rows.indices.filter { rows[it].indent < 0.5f })
    }

    // ── La lettera grande di un capitolo ──

    /** Larga da 100 a [right], alta da [top] a [bottom]. Riempie tutto il suo posto. */
    private fun letter(right: Int = 180, top: Int = 86, bottom: Int = 194) = Stroke(
        100f,
        right.toFloat(),
        thickness = (bottom - top) / INITIAL_HEIGHT,
        curve = doubleArrayOf((top + bottom) / 2.0),
        initial = blackLetter(right - 100, bottom - top),
    )

    /** Le righe di un capitolo: le prime tre accanto alla lettera, le altre sotto. */
    private fun chapter(start: Int = 200) = column(start, 900, top = 100, lines = 3) + column(100, 900, top = 220, lines = 5)

    /** Quello che si trova cercando la lettera [initial], che c'è solo se sta tutta nell'angolo dove si cerca. */
    private fun look(strokes: List<Stroke>, initial: Stroke) = layoutOf(strokes, photoWidth = 1000, photoHeight = 2000) { corner ->
        initial.takeIf { it.left > corner.left && it.right < corner.right && abs(corner.middleAt(it.left) - it.middleAt(it.left)) < corner.above }
    }

    @Test
    fun `la lettera grande sta davanti alla prima riga, e quelle accanto non sono rientrate`() {
        val initial = letter()
        val rows = look(chapter(), initial).rows

        assertEquals(listOf(0), rows.indices.filter { rows[it].hasInitial })
        assertEquals((listOf(initial) + chapter()).places(), rows.flatMap { it.strokes }.places())
        assertEquals("${rows.map { it.indent }}", emptyList<Row>(), rows.filter { it.indent > 0.3f })
    }

    @Test
    fun `se la prima riga è un po' più lontana delle altre, si vede`() {
        // Come in «A un tratto»: dopo la «A» c'è uno spazio.
        val lines = listOf(stroke(210, 900, y = 100)) + chapter().drop(1)

        assertEquals(10 / (14 * 2.5f), look(lines, letter()).rows.first().indent, 0.05f)
    }

    @Test
    fun `una lettera che sporge verso l'alto sta sulla prima riga, e la seconda comincia dal margine`() {
        val lines = listOf(stroke(160, 900, y = 100)) + column(100, 900, top = 140, lines = 6)
        val rows = look(lines, letter(right = 145, top = 40, bottom = 107)).rows

        assertEquals(listOf(true, false, false), rows.take(3).map { it.hasInitial })
        assertTrue("${rows.map { it.indent }}", rows.all { it.indent < 0.3f })
    }

    @Test
    fun `una riga che comincia dentro la lettera si taglia dove finisce lei`() {
        // La rete ha preso la lettera per l'inizio della prima riga e della terza.
        val lines = listOf(stroke(105, 900, y = 100), stroke(200, 900, y = 140), stroke(110, 900, y = 180)) + chapter().drop(3)
        val rows = look(lines, letter()).rows

        // La lettera finisce a 180, e quello che si trova comincia sempre a metà della prima lettera.
        val starts = rows.take(3).map { it.strokes.last().left }
        assertTrue("$starts", starts.all { it in 185f..200f })
        assertTrue("${rows.map { it.indent }}", rows.all { it.indent < 0.3f })
    }

    @Test
    fun `un pezzo della lettera non è una riga, ma se la lettera non c'è si legge`() {
        val piece = stroke(120, 150, y = 142)
        val strokes = listOf(letter()) + chapter()

        assertEquals(strokes.places(), look(chapter() + piece, letter()).strokes.places())
        assertTrue(piece in look(chapter() + piece).strokes)
    }

    @Test
    fun `la lettera grande si cerca solo dove può cominciare un capitolo`() {
        fun searches(strokes: List<Stroke>): List<Int> {
            val places = ArrayList<Int>()
            layoutOf(strokes, photoWidth = 1000, photoHeight = 2000) { corner -> null.also { places += corner.middleAt(corner.left).toInt() } }
            return places
        }

        assertEquals("In cima, e non fra una riga e l'altra", listOf(100), searches(column(100, 900, top = 100, lines = 8)))
        assertEquals("E dopo uno spazio", listOf(100, 460), searches(column(100, 900, top = 100, lines = 8) + column(100, 900, top = 460, lines = 5)))
    }

    // ── Le note ──

    /** Ventotto righe. Le ultime [notes] sono note. Con il telefono inclinato il fondo viene grande [zoom] volte la cima. */
    private fun page(notes: Int, zoom: Float = 1f): List<Stroke> {
        var y = 100f
        return List(28) { index ->
            val near = 1 + (zoom - 1) * index / 27
            // Le note sono più piccole e più fitte, dopo uno stacco.
            val (size, pitch) = if (index < 28 - notes) 14 to 40 else 12 to 32
            if (index == 28 - notes) y += 20 * near
            stroke(500 - 350 * near, 500 + 350 * near, y, size * near).also { y += pitch * near }
        }
    }

    private fun notesIn(page: List<Stroke>) = look(page).rows.count { it.isFinePrint }

    /** Con il telefono a 20 centimetri, inclinato di 20 gradi da una parte o dall'altra. */
    private val tilts = listOf(1.33f, 0.75f)

    @Test
    fun `le note sono le righe più piccole in fondo`() = assertEquals(3, notesIn(page(notes = 3)))

    @Test
    fun `sotto le note può esserci il numero della pagina`() {
        val page = page(notes = 3)
        val number = stroke(485, 515, y = page.last().middleAt(500f) + 60, size = 18)

        assertEquals(3, look(page + number).rows.dropLast(1).count { it.isFinePrint })
    }

    @Test
    fun `una pagina vista di sbieco non ha note`() {
        for (zoom in tilts) assertEquals(0, notesIn(page(notes = 0, zoom)))
    }

    @Test
    fun `le note si riconoscono anche di sbieco`() {
        for (zoom in tilts) assertEquals(3, notesIn(page(notes = 3, zoom)))
    }
}
