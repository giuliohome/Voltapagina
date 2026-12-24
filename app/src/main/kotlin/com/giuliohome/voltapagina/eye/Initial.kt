package com.giuliohome.voltapagina.eye

/**
 * L'angolo dove comincia un capitolo. La prima lettera può essere alta due, tre, quattro righe, e [Finder], che ha imparato a
 * cercare file di lettere, non la trova: a volte non la vede, a volte la prende per l'inizio di una riga.
 */
class Corner(
    val left: Float,
    val right: Float,
    /** Dove comincia la prima riga. La lettera comincia lì, o prima. */
    val start: Float,
    /** A che altezza sta la prima riga, sopra il punto [left]. */
    private val middle: Float,
    /** Quanto pendono le righe. */
    private val lean: Float,
    /** Quanto sono alte le lettere basse. */
    val letters: Float,
    /** Quanto c'è da guardare sopra la prima riga, e quanto sotto. */
    val above: Float,
    val below: Float,
) {
    fun middleAt(x: Float) = middle + lean * (x - left)
}

/** La lettera grande che sta in [corner]. Null se non c'è. */
fun Photo.initialIn(corner: Corner): Stroke? {
    val step = corner.letters / FINE
    val columns = ((corner.right - corner.left) / step).toInt()
    val rows = ((corner.above + corner.below) / step).toInt()
    if (columns < 1 || rows < 1) return null
    // Una copia piccola di quell'angolo, con le righe diritte.
    val copy = Photo(columns, rows, ByteArray(columns * rows) { at ->
        val x = corner.left + (at % columns + 0.5f) * step
        lightAt(x, corner.middleAt(x) - corner.above + (at / columns + 0.5f) * step).toInt().toByte()
    })
    val paper = Paper(copy)
    val ink = FloatArray(columns * rows) { paper.inkAt(it % columns, it / columns) }
    val blots = blobsIn(ink, columns, rows, INK)

    // Sta a cavallo della prima riga. Quello che tocca i bordi arriva da fuori: è un dito, un'ombra, una figura.
    val line = (corner.above / step).toInt()
    val latest = ((corner.start - corner.left) / step).toInt() + FINE
    val body = blots.filter { it.left in 1..latest && it.top in 1..line && it.bottom in line + FINE / 4..<rows }.maxByOrNull { it.height } ?: return null
    // Una riga, dalla cima della «l» al fondo della «p», è alta poco più di due lettere basse. E un filo diritto non è una «I».
    if (body.height < 2.6f * FINE || body.width / body.height.toFloat() !in 0.08f..1.7f) return null

    val parts = blots.filter { it === body || it.isPartOf(body) }
    val left = parts.minOf { it.left }
    val right = parts.maxOf { it.right }
    val top = parts.minOf { it.top }
    val bottom = parts.maxOf { it.bottom }
    val from = corner.left + left * step
    val to = corner.left + right * step
    val middles = listOf(from, to).map { (corner.middleAt(it) - corner.above + (top + bottom) / 2f * step).toDouble() }
    return Stroke(
        from,
        to,
        thickness = (bottom - top) * step / INITIAL_HEIGHT,
        curve = doubleArrayOf(middles.average(), (middles[1] - middles[0]) / 2),
        initial = parts.portrait(left..<right, top..<bottom) { x, y -> ink[y * columns + x] },
    )
}

/** Un accento sta poco sopra la lettera. Altri pezzi si staccano dove i tratti sono così sottili che nella copia si perdono. */
private fun Blob.isPartOf(body: Blob): Boolean {
    val isAccent = left > body.left && right < body.right && bottom <= body.top + 1 && body.top - bottom < body.height / 5
    val isLeg = height > 0.6f * body.height && left < body.right + body.height / 4 && right > body.left - body.height / 4
    return isAccent && area > body.area / 30 || isLeg
}

/** Solo queste macchie, con un punto di carta tutto intorno: le righe accanto non si devono vedere. */
private fun List<Blob>.portrait(columns: IntRange, rows: IntRange, inkAt: (Int, Int) -> Float): Photo {
    val width = columns.count() + 2 * EDGE
    val light = ByteArray(width * (rows.count() + 2 * EDGE)) { PAPER.toInt().toByte() }
    for (blob in this) for (run in blob.runs) for (x in run.from..<run.to) {
        light[(run.y - rows.first + EDGE) * width + x - columns.first + EDGE] = (PAPER * (1 - inkAt(x, run.y))).toInt().toByte()
    }
    return Photo(width, light.size / width, light)
}

/**
 * Da dove a dove arriva una lettera grande fra due altezze, contate dalla sua metà. Accanto alla prima riga una «A» è stretta,
 * e la coda di una «Q» può andare avanti sotto la prima parola. Null se lì la lettera non c'è.
 */
fun Stroke.inkBetween(from: Float, to: Float): ClosedFloatingPointRange<Float>? {
    val portrait = initial ?: return null
    val step = width / (portrait.width - 2 * EDGE)
    val rows = (portrait.height / 2 + from / step).toInt()..(portrait.height / 2 + to / step).toInt()
    val columns = (0..<portrait.width).filter { x -> rows.any { it in 0..<portrait.height && portrait.lightAt(x, it) < PAPER * (1 - INK) } }
    return if (columns.isEmpty()) null else left + (columns.first() - EDGE) * step..left + (columns.last() + 1 - EDGE) * step
}

/** Di quanti punti, nella copia, è alta una lettera bassa. */
private const val FINE = 12

/** Quanto è più scuro della carta l'inchiostro, anche se è colorato. */
private const val INK = 0.35f

/** Quanto è alta una lettera grande, rispetto alle lettere basse di una riga che la conterrebbe. */
internal const val INITIAL_HEIGHT = 1.875f

/** Quanto è chiara la carta di un ritratto, e quanta ce n'è intorno alla lettera. */
private const val PAPER = 215f
private const val EDGE = 1
