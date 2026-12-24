package com.giuliohome.voltapagina.eye

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Trova le righe di testo in una foto. Che cosa dicono lo legge poi [Letters]. */
class Finder(private val net: Net) {

    fun find(photo: Photo): Found {
        val shrink = minOf(1f, LONG_SIDE / max(photo.width, photo.height).toFloat())
        val width = netSize(photo.width * shrink)
        val height = netSize(photo.height * shrink)
        val small = photo.shrunkTo(width, height)
        val input = FloatArray(3 * width * height)
        for (channel in 0..2) {
            for (at in 0..<width * height) {
                val light = small.lightAt(at % width, at / width) / 255f
                input[channel * width * height + at] = (light - Mean[channel]) / Spread[channel]
            }
        }
        val likely = net.run(input, 1, 3, height, width)
        return strokesIn(likely, width, height, photo.width / width.toFloat(), photo.height / height.toFloat())
    }

    private fun netSize(side: Float) = max(1, (side / 32).roundToInt()) * 32

    private companion object {
        const val LONG_SIDE = 960

        // Come erano le foto con cui la rete ha imparato.
        val Mean = floatArrayOf(0.485f, 0.456f, 0.406f)
        val Spread = floatArrayOf(0.229f, 0.224f, 0.225f)
    }
}

/** Le righe trovate in una foto. */
class Found(
    val strokes: List<Stroke>,
    /** Le righe vanno dall'alto in basso: il telefono e il libro sono girati uno di traverso all'altro. */
    val isSideways: Boolean,
)

/**
 * Le righe in una mappa che dice, punto per punto, quanto è probabile che lì ci sia del testo. Un punto della mappa ne vale
 * [scaleX] × [scaleY] della foto.
 */
internal fun strokesIn(likely: FloatArray, width: Int, height: Int, scaleX: Float, scaleY: Float): Found {
    val blobs = blobsIn(likely, width, height, TEXT).flatMap { it.lines() }
    // I pezzi piccoli, come un numero di pagina, possono essere più alti che larghi: non dicono niente.
    val (tall, wide) = blobs.filter { it.area > 100 }.partition { it.height > it.width }
    return Found(
        blobs.mapNotNull { it.toStroke(likely, width, scaleX, scaleY) },
        isSideways = tall.sumOf { it.area } > 2 * wide.sumOf { it.area },
    )
}

/** Un pezzo di mappa tutto attaccato. */
internal class Blob {
    val runs = ArrayList<Run>()

    val left by lazy { runs.minOf { it.from } }
    val top by lazy { runs.minOf { it.y } }

    // Questi due sono già fuori.
    val right by lazy { runs.maxOf { it.to } }
    val bottom by lazy { runs.maxOf { it.y } + 1 }
    val width get() = right - left
    val height get() = bottom - top
    val area by lazy { runs.sumOf { it.to - it.from } }
}

/** Punti di fila sulla stessa altezza, da [from] a [to] escluso. */
internal class Run(val y: Int, val from: Int, val to: Int) {
    var blob = Blob().also { it.runs += this }
}

/** I pezzi dove la mappa vale più di [least]. */
internal fun blobsIn(map: FloatArray, width: Int, height: Int, least: Float): List<Blob> {
    var above = emptyList<Run>()
    val all = ArrayList<Run>()
    for (y in 0..<height) {
        val here = ArrayList<Run>()
        var x = 0
        while (x < width) {
            if (map[y * width + x] <= least) {
                x++
                continue
            }
            val from = x
            while (x < width && map[y * width + x] > least) x++
            here += Run(y, from, x)
        }
        for (run in here) for (other in above) if (run.from < other.to && other.from < run.to) join(run.blob, other.blob)
        all += here
        above = here
    }
    return all.map { it.blob }.distinct()
}

private fun join(a: Blob, b: Blob) {
    if (a === b) return
    val (small, large) = if (a.runs.size < b.runs.size) a to b else b to a
    for (run in small.runs) run.blob = large
    large.runs += small.runs
}

/**
 * Le righe che ci sono in questo pezzo: di solito una. Due vicine si possono toccare, e la lettera grande di un capitolo le
 * unisce tutte dalla sua parte. Ma quasi dappertutto, fra una e l'altra, si vede la carta.
 */
private fun Blob.lines(): List<Blob> {
    val map = FloatArray(width * height)
    for (run in runs) map.fill(1f, (run.y - top) * width + run.from - left, (run.y - top) * width + run.to - left)
    // Colonna per colonna: quanti pezzi attraversa, e quanto è alto il più alto.
    val counts = IntArray(width)
    val tallest = IntArray(width)
    for (x in 0..<width) {
        var length = 0
        for (y in 0..<height) {
            length = if (map[y * width + x] > 0) length + 1 else 0
            if (length == 1) counts[x]++
            tallest[x] = max(tallest[x], length)
        }
    }
    val apart = (0..<width).filter { counts[it] > 1 }
    if (apart.size < 0.6f * width) return listOf(this)

    val usual = apart.map { tallest[it] }.sorted()[apart.size / 2]
    fun isJoined(x: Int) = tallest[x] > 1.6f * usual
    var from = 0
    while (from < width) {
        var to = from
        while (to < width && isJoined(to)) to++
        // Dove si toccano appena, una colonna è come quella prima. Dove restano unite a lungo non sono righe.
        val isTouch = from > 0 && to - from <= usual
        for (y in 0..<height) for (x in from..<to) map[y * width + x] = if (isTouch) map[y * width + from - 1] else 0f
        from = to + 1
    }
    return blobsIn(map, width, height, 0f).map { line ->
        Blob().also { blob -> line.runs.mapTo(blob.runs) { Run(it.y + top, it.from + left, it.to + left) } }
    }
}

private fun Blob.toStroke(likely: FloatArray, mapWidth: Int, scaleX: Float, scaleY: Float): Stroke? {
    // Più piccolo di così è sporco.
    if (width < 4 || height < 2 || area < 12) return null

    // Colonna per colonna: quanti punti ci sono, e a che altezza stanno in media.
    val counts = IntArray(width)
    val sums = DoubleArray(width)
    var trust = 0.0
    for (run in runs) {
        for (x in run.from..<run.to) {
            counts[x - left]++
            sums[x - left] += run.y.toDouble()
            trust += likely[run.y * mapWidth + x]
        }
    }
    if (trust / area < SURE) return null

    // La media dei valori di mezzo: più precisa del solo valore centrale, e le lettere strane non contano.
    val thickness = counts.sorted().let { it.subList(it.size / 4, it.size - it.size / 4) }.average().toFloat()
    val degree = when {
        width < 6 * thickness -> 1
        width < 14 * thickness -> 2
        else -> 4
    }
    val curve = fitCurve(
        DoubleArray(width) { it * 2.0 / (width - 1) - 1 },
        DoubleArray(width) { (sums[it] / counts[it] + 0.5) * scaleY - 0.5 },
        degree,
    )
    return Stroke((left + 0.5f) * scaleX - 0.5f, (left + width - 0.5f) * scaleX - 0.5f, thickness * scaleY, curve)
}

/** Il polinomio che passa più vicino ai punti. Prima il termine noto. */
internal fun fitCurve(x: DoubleArray, y: DoubleArray, degree: Int): DoubleArray {
    val size = degree + 1
    // Un sistema di equazioni: a destra, nell'ultima colonna, quello che deve venire.
    val rows = Array(size) { DoubleArray(size + 1) }
    for (i in x.indices) {
        val powers = DoubleArray(2 * size - 1)
        powers[0] = 1.0
        for (k in 1..<powers.size) powers[k] = powers[k - 1] * x[i]
        for (row in 0..<size) {
            for (column in 0..<size) rows[row][column] += powers[row + column]
            rows[row][size] += powers[row] * y[i]
        }
    }
    for (pivot in 0..<size) {
        val best = (pivot..<size).maxBy { abs(rows[it][pivot]) }
        rows[pivot] = rows[best].also { rows[best] = rows[pivot] }
        if (abs(rows[pivot][pivot]) < 1e-9) continue
        for (row in 0..<size) {
            if (row == pivot) continue
            val times = rows[row][pivot] / rows[pivot][pivot]
            for (column in pivot..size) rows[row][column] -= times * rows[pivot][column]
        }
    }
    return DoubleArray(size) { if (abs(rows[it][it]) < 1e-9) 0.0 else rows[it][size] / rows[it][it] }
}

/** Sopra questa probabilità un punto è testo. */
private const val TEXT = 0.3f

/** Un pezzo che in media ne ha meno non è una riga: è una macchia, o una figura. */
private const val SURE = 0.55
