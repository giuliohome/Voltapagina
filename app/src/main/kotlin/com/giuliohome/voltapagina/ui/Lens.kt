package com.giuliohome.voltapagina.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import com.giuliohome.voltapagina.eye.Stroke
import com.giuliohome.voltapagina.page.Layout
import com.giuliohome.voltapagina.page.Row
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * Come si guarda una foto: il suo punto [center] sta nel punto [at] dello schermo, ingrandito di [scale] e girato in senso
 * orario di [turn] gradi.
 */
@Immutable
data class Lens(val center: Offset, val at: Offset, val scale: Float, val turn: Float) {

    fun toScreen(point: Offset): Offset = (point - center).turned(turn) * scale + at

    fun toPhoto(point: Offset): Offset = ((point - at) / scale).turned(-turn) + center
}

private fun Offset.turned(degrees: Float): Offset {
    val angle = degrees * PI.toFloat() / 180
    return Offset(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle))
}

/** A metà strada fra due modi di guardare. [part] va da 0 a 1. */
fun lerp(from: Lens, to: Lens, part: Float) = Lens(
    lerp(from.center, to.center, part),
    lerp(from.at, to.at, part),
    // Così ingrandire e rimpicciolire vanno alla stessa velocità.
    exp(lerp(ln(from.scale), ln(to.scale), part)),
    lerp(from.turn, to.turn, part),
)

/** Tutta la foto, com'era nella finestra [window] della fotocamera. [quarters] sono i quarti di giro fatti per raddrizzarla. */
fun lensOn(window: Rect, photoWidth: Float, photoHeight: Float, quarters: Int): Lens {
    val (across, down) = if (quarters % 2 == 0) photoWidth to photoHeight else photoHeight to photoWidth
    return Lens(
        Offset(photoWidth / 2, photoHeight / 2),
        window.center,
        minOf(window.width / across, window.height / down),
        turn = -90f * if (quarters == 3) -1 else quarters,
    )
}

/**
 * Le colonne di una pagina, e dove guardare mentre si leggono: quella che si sente è larga quanto lo schermo, con le righe
 * diritte. Se non ci sta tutta in altezza, scorre con la riga.
 */
class Columns(layout: Layout) {

    private val rows = layout.rows
    private val lines = rows.flatMap { it.strokes }
    private val letters = layout.letterHeight
    private val columns = columnsIn(layout)

    /** [line] è la riga che si sente, [room] lo spazio sullo schermo, [largest] quanto possono diventare alte le lettere basse. */
    fun lensFor(line: Stroke?, room: Rect, largest: Float): Lens? {
        val heard = (line ?: lines.firstOrNull())?.let(::lineOf) ?: return null
        val column = columns.maxBy { it.frame.sharedWith(heard.frame(it.turn)) }
        val row = heard.frame(column.turn)
        // Un titolo può essere più largo della sua colonna, o starne fuori.
        val span = if (column.frame.sharedWith(row) > 0) column.frame.around(row) else row
        val whole = column.lines.filter { it.sharedWith(span) > 0.5f * it.width }
        val top = whole.minOf { it.top }
        val bottom = whole.maxOf { it.bottom }

        val scale = minOf(room.width / span.width, largest / letters)
        val seen = room.height / scale
        val middle = if (seen >= bottom - top) (top + bottom) / 2
        else (row.center.y + (0.5f - EYE_LEVEL) * seen).coerceIn(top + seen / 2, bottom - seen / 2)
        return Lens(Offset(span.center.x, middle).turned(-column.turn), room.center, scale, column.turn)
    }

    /** Una lettera grande si legge con la sua riga: a guardare lei, la pagina scorrerebbe giù e poi di nuovo su. */
    private fun lineOf(stroke: Stroke) = if (stroke.isInitial) rows.first { stroke in it.strokes }.longest else stroke

    /** I titoli e le righe sparse non fanno una colonna da soli. */
    private fun columnsIn(layout: Layout): List<Column> {
        val runs = ArrayList<MutableList<Row>>()
        for (row in layout.rows) if (row.gapAbove == null || runs.isEmpty()) runs += mutableListOf(row) else runs.last() += row
        return runs.filter { it.size >= 3 }.ifEmpty { runs }.map { Column(it.flatMap { row -> row.strokes }, layout.lean) }
    }

    /** Delle righe una sotto l'altra. In un libro aperto ogni pagina pende a modo suo. */
    private inner class Column(own: List<Stroke>, lean: Float) {
        val turn = -atan(leanOf(own) ?: lean) * 180 / PI.toFloat()
        val frame = own.map { it.frame(turn) }.reduce { a, b -> a.around(b) }

        /** Tutte le righe della foto, viste diritte come queste. */
        val lines = this@Columns.lines.map { it.frame(turn) }
    }

    private companion object {
        /** La riga che si sente sta un po' sopra la metà: sotto si vede che cosa viene dopo. */
        const val EYE_LEVEL = 0.42f
    }
}

/** Quanto pendono queste righe. Null se sono poche: da quelle corte non si capisce. */
private fun leanOf(lines: List<Stroke>): Float? =
    lines.filter { it.width > 8 * it.thickness }.map { it.slope }.sorted().let { if (it.size < 5) null else it[it.size / 2] }

/** Il rettangolo che contiene la riga, quando la foto è girata di [turn] gradi. */
private fun Stroke.frame(turn: Float): Rect {
    val points = listOf(left, (left + right) / 2, right).map { Offset(it, middleAt(it)).turned(turn) }
    return Rect(points.first().x, points.minOf { it.y } - height / 2, points.last().x, points.maxOf { it.y } + height / 2)
}

private fun Rect.sharedWith(other: Rect) = minOf(right, other.right) - maxOf(left, other.left)

private fun Rect.around(other: Rect) = Rect(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))
