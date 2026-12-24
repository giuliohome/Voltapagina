package com.giuliohome.voltapagina.eye

import kotlin.math.ceil
import kotlin.math.floor

/** Una foto in grigio. Per leggere basta la luce, e senza i colori pesa un quarto. */
class Photo(val width: Int, val height: Int, private val light: ByteArray) {

    init {
        require(light.size == width * height) { "${light.size} punti per una foto di $width × $height" }
    }

    /** Da 0, nero, a 255. */
    fun lightAt(x: Int, y: Int): Int = light[y * width + x].toInt() and 0xFF

    /** Fra un punto e l'altro, la media pesata dei quattro più vicini. Fuori dalla foto continua il bordo. */
    fun lightAt(x: Float, y: Float): Float {
        val nearX = x.coerceIn(0f, width - 1f)
        val nearY = y.coerceIn(0f, height - 1f)
        val left = nearX.toInt()
        val top = nearY.toInt()
        val right = minOf(left + 1, width - 1)
        val bottom = minOf(top + 1, height - 1)
        val toRight = nearX - left
        val toBottom = nearY - top
        val above = lightAt(left, top) * (1 - toRight) + lightAt(right, top) * toRight
        val below = lightAt(left, bottom) * (1 - toRight) + lightAt(right, bottom) * toRight
        return above * (1 - toBottom) + below * toBottom
    }

    /** Rimpicciolita. Ogni punto nuovo è la media di quelli che copre: saltandone qualcuno si perderebbero i tratti sottili. */
    fun shrunkTo(newWidth: Int, newHeight: Int): Photo {
        if (newWidth == width && newHeight == height) return this
        val stepX = width.toDouble() / newWidth
        val stepY = height.toDouble() / newHeight
        val small = ByteArray(newWidth * newHeight)
        val band = FloatArray(width)
        for (row in 0..<newHeight) {
            // Prima si schiacciano le righe che finiscono in questa, poi le colonne.
            band.fill(0f)
            overlaps(row, stepY, height) { y, share ->
                val start = y * width
                for (x in 0..<width) band[x] += share * (light[start + x].toInt() and 0xFF)
            }
            for (column in 0..<newWidth) {
                var sum = 0f
                overlaps(column, stepX, width) { x, share -> sum += share * band[x] }
                small[row * newWidth + column] = (sum / (stepX * stepY) + 0.5).toInt().coerceAtMost(255).toByte()
            }
        }
        return Photo(newWidth, newHeight, small)
    }

    /** Girata in senso orario di [quarters] quarti di giro. */
    fun turned(quarters: Int): Photo {
        val turns = Math.floorMod(quarters, 4)
        if (turns == 0) return this
        val isUpright = turns == 2
        val newWidth = if (isUpright) width else height
        val newHeight = if (isUpright) height else width
        val turned = ByteArray(light.size)
        for (y in 0..<newHeight) {
            for (x in 0..<newWidth) {
                turned[y * newWidth + x] = when (turns) {
                    1 -> light[(height - 1 - x) * width + y]
                    2 -> light[(height - 1 - y) * width + width - 1 - x]
                    else -> light[x * width + width - 1 - y]
                }
            }
        }
        return Photo(newWidth, newHeight, turned)
    }
}

/** I punti coperti dal numero [index] quando ognuno ne copre [step], e quanta parte di ciascuno. */
private inline fun overlaps(index: Int, step: Double, size: Int, visit: (Int, Float) -> Unit) {
    val from = index * step
    val to = minOf(from + step, size.toDouble())
    for (at in floor(from).toInt()..<minOf(ceil(to).toInt(), size)) {
        val share = minOf(to, at + 1.0) - maxOf(from, at.toDouble())
        if (share > 0) visit(at, share.toFloat())
    }
}
