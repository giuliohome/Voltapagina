package com.giuliohome.voltapagina.eye

import kotlin.math.max

/**
 * La pagina ristampata: solo l'inchiostro delle righe, senza la carta, le ombre e il tavolo. Così si può rifare nei colori
 * del tema, anche chiara su scuro.
 */
class Print(
    val width: Int,
    val height: Int,
    /** Quanti punti della foto stanno in uno di questi. */
    val step: Float,
    /** Quanto inchiostro c'è in ogni punto, da 0 a 255. */
    val ink: ByteArray,
)

fun printOf(photo: Photo, strokes: List<Stroke>): Print {
    val step = max(1f, max(photo.width, photo.height) / LONG_SIDE)
    val small = photo.shrunkTo((photo.width / step).toInt(), (photo.height / step).toInt())
    val paper = Paper(small)
    val ink = ByteArray(small.width * small.height)
    for (stroke in strokes) {
        val margin = 0.35f * stroke.thickness
        val reach = REACH * stroke.height / step
        val from = ((stroke.inkLeft - margin) / step).toInt().coerceAtLeast(0)
        val to = ((stroke.inkRight + margin) / step).toInt().coerceAtMost(small.width - 1)
        for (x in from..to) {
            val middle = stroke.middleAt(x * step) / step
            for (y in (middle - reach).toInt().coerceAtLeast(0)..(middle + reach).toInt().coerceAtMost(small.height - 1)) {
                ink[y * small.width + x] = (255 * ((paper.inkAt(x, y) - PALEST) / (DARKEST - PALEST)).coerceIn(0f, 1f)).toInt().toByte()
            }
        }
    }
    return Print(small.width, small.height, step, ink)
}

private const val LONG_SIDE = 2000f

/** Quanto sale e scende dalla linea di mezzo, in altezze di riga. */
private const val REACH = 0.56f

// Quanto è più scuro della carta: sotto è ancora carta, sopra è tutto inchiostro.
private const val PALEST = 0.12f
private const val DARKEST = 0.5f
