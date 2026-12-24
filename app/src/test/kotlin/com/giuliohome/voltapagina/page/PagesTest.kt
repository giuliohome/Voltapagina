package com.giuliohome.voltapagina.page

import com.giuliohome.voltapagina.eye.INITIAL_HEIGHT
import com.giuliohome.voltapagina.eye.Reading
import com.giuliohome.voltapagina.eye.Stroke
import com.giuliohome.voltapagina.eye.fitCurve
import com.giuliohome.voltapagina.eye.photoOf
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pagine intere. I tratti e le lettere vengono da foto finte ma verosimili, lette dalle reti vere: stanno in
 * `resources/pages`, e li scrive `OwnPhotosTest`. Accanto c'è quello che si deve sentire. Qui si prova quello che viene dopo
 * le reti: l'ordine, i capoversi, che cosa si salta.
 */
class PagesTest {

    @Test
    fun `l'inizio di un capitolo - il titolo e il testo, senza il numero`() {
        check("capitolo", number = 25)
    }

    @Test
    fun `un titolo su più righe - le parole centrate prima della battuta che viene sotto`() {
        check("pinocchio", number = 7)
    }

    @Test
    fun `una lettera grande, alta tre righe - fa parte della prima parola, e le righe accanto non sono rientrate`() {
        check("lettera", number = 13)
    }

    @Test
    fun `una lettera grande e poi il maiuscoletto - sono le prime due parole di una frase`() {
        check("maiuscoletto", number = 7)
    }

    @Test
    fun `due colonne - prima tutta quella a sinistra`() {
        check("colonne", number = 13)
    }

    @Test
    fun `i dialoghi - ogni battuta è un capoverso, e la pagina accanto resta fuori`() {
        check("dialoghi", number = 8)
    }

    @Test
    fun `le note in fondo non si leggono, e i loro numeri nemmeno`() {
        check("note", number = 14)
    }

    @Test
    fun `una poesia - il titolo corrente e il numero sulla stessa riga non si leggono`() {
        check("poesia", number = 31)
    }

    @Test
    fun `due pagine affiancate in inglese - la frase continua da una all'altra`() {
        check("inglese", number = 12)
    }

    @Test
    fun `un capitolo comincia a sinistra - il titolo corrente della pagina di destra, che sta più in alto, non si legge`() {
        check("aperto", number = 6)
    }

    @Test
    fun `il libro aperto, dopo la pagina di sinistra - si sente solo quella di destra`() {
        val first = check("continua-1", number = 88)
        // In fondo alla destra ricomincia, per prova, il testo della sinistra. Quello si sente: può essere un ritornello.
        check("continua-2", number = 88, before = listOf(first))
    }

    private fun check(name: String, number: Int, before: List<Page> = emptyList()): Page {
        val page = foundIn(name).read(before = before)
        assertEquals(heardIn(name), page.text.replace('’', '\'').replace(Regex("[“”]"), "\""))
        assertEquals(number, page.number)
        return page
    }

    private fun heardIn(name: String) = javaClass.getResourceAsStream("/pages/$name.txt")!!.bufferedReader().readText().trim()
}

internal class FoundPage(width: Int, height: Int, private val lines: List<Pair<Stroke, Reading>>) {
    // Le lettere grandi non le trova la rete: si cercano dopo, nell'angolo dove comincia un capitolo.
    val layout = layoutOf(lines.map { it.first }.filterNot { it.isInitial }, width, height) { corner ->
        lines.map { it.first }.firstOrNull { it.isInitial && it.left > corner.left && it.right < corner.right }
    }

    fun readingsOf(row: Row) = row.strokes.map { stroke -> lines.first { it.first === stroke }.second }

    fun read(readsNotes: Boolean = false, before: List<Page> = emptyList()): Page {
        val language = languageOf(lines.joinToString(" ") { it.second.text }) ?: "it"
        val builder = PageBuilder(language, readsNotes, before, lines.map { it.second.letterWidth }.sorted()[lines.size / 2])
        for (row in layout.rows) builder.add(row, readingsOf(row))
        return builder.page(isComplete = true)
    }
}

internal fun foundIn(name: String): FoundPage {
    val file = FoundPage::class.java.getResourceAsStream("/pages/$name.strokes")!!.bufferedReader().readLines()
    val lines = file.drop(1).filter { it.isNotBlank() }.map { line ->
        val (left, right, thickness, middles, rest) = line.removePrefix("*").split('\t', limit = 5)
        val (trust, edges, text) = rest.split('\t', limit = 3)
        val curve = middles.numbers()
        val stroke = Stroke(
            left.toFloat(),
            right.toFloat(),
            thickness.toFloat(),
            fitCurve(DoubleArray(curve.size) { it / 4.0 - 1 }, DoubleArray(curve.size) { curve[it].toDouble() }, 4),
            if (line.startsWith("*")) blackLetter(width = (right.toFloat() - left.toFloat()).toInt(), height = (thickness.toFloat() * INITIAL_HEIGHT).toInt()) else null,
        )
        stroke to Reading(text, edges.numbers(), trust.toFloat())
    }
    val (width, height) = file.first().split(' ').map { it.toInt() }
    return FoundPage(width, height, lines)
}

/** Il ritratto di una lettera grande che riempie tutto il suo posto, con un filo di carta intorno. */
internal fun blackLetter(width: Int, height: Int) = photoOf(width + 2, height + 2) { x, y -> if (x in 1..width && y in 1..height) 0 else 255 }

private fun String.numbers() = split(' ').map { it.toFloat() }.toFloatArray()
