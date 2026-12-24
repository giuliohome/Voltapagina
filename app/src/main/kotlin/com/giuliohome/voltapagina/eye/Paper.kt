package com.giuliohome.voltapagina.eye

import kotlin.math.max
import kotlin.math.min

/** Quanto è chiara la carta in ogni punto: cambia con le ombre, e dove la pagina si piega. */
internal class Paper(private val photo: Photo) {

    private val columns = (photo.width + CELL - 1) / CELL
    private val rows = (photo.height + CELL - 1) / CELL

    /** In un quadratino la carta è quasi tutto: basta prendere i punti chiari, ma non i più chiari, che possono essere riflessi. */
    private val cells = IntArray(columns * rows) { cell ->
        val counts = IntArray(256)
        val left = cell % columns * CELL
        val top = cell / columns * CELL
        val right = minOf(left + CELL, photo.width)
        val bottom = minOf(top + CELL, photo.height)
        for (y in top..<bottom) for (x in left..<right) counts[photo.lightAt(x, y)]++
        var brighter = (right - left) * (bottom - top) / 6
        var light = 255
        while (light > 1 && brighter >= counts[light]) brighter -= counts[light--]
        light
    }

    /**
     * Un quadratino può stare tutto dentro una lettera grande: allora la carta è quella dei vicini. Poi si torna indietro di
     * uno, se no la carta in luce si allarga sopra all'ombra che le sta accanto.
     */
    private val light = around(around(cells, ::max), ::min).let { cells -> Photo(columns, rows, ByteArray(cells.size) { cells[it].toByte() }) }

    private fun around(cells: IntArray, choose: (Int, Int) -> Int) = IntArray(cells.size) { cell ->
        var best = cells[cell]
        for (row in cell / columns - 1..cell / columns + 1) {
            for (column in cell % columns - 1..cell % columns + 1) {
                if (row in 0..<rows && column in 0..<columns) best = choose(best, cells[row * columns + column])
            }
        }
        best
    }

    /** Quanto un punto è più scuro della carta che gli sta intorno: da 0, che è carta, a 1, che è nero. */
    fun inkAt(x: Int, y: Int): Float {
        val white = lightAt(x, y)
        return (white - photo.lightAt(x, y)) / white
    }

    private fun lightAt(x: Int, y: Int): Float = light.lightAt((x + 0.5f) / CELL - 0.5f, (y + 0.5f) / CELL - 0.5f)

    private companion object {
        const val CELL = 24
    }
}
