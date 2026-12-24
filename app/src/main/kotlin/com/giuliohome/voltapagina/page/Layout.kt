package com.giuliohome.voltapagina.page

import com.giuliohome.voltapagina.eye.Corner
import com.giuliohome.voltapagina.eye.Stroke
import com.giuliohome.voltapagina.eye.fitCurve
import com.giuliohome.voltapagina.eye.inkBetween
import kotlin.math.abs

/** Quanto si vede della pagina. */
enum class Framing {
    /** Non c'è niente da leggere. */
    EMPTY,

    /** Poche parole: può essere un titolo, ma anche la scritta su una tazza. */
    SPARSE,

    /** Un pezzo di testo è rimasto fuori dalla foto. */
    CUT,

    WHOLE,
}

/** Le righe da leggere, nell'ordine giusto. */
class Layout(
    val framing: Framing,
    val rows: List<Row>,
    /** Quanto pende la pagina nella foto: di quanto scendono le righe andando a destra di uno. */
    val lean: Float = 0f,
) {
    /** Quanto sono alte le lettere basse, in punti della foto. Zero se non ci sono righe. */
    val letterHeight: Float get() = rows.map { it.longest.thickness }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
}

/**
 * Una riga della pagina. Di solito è un tratto solo. Sono di più, da sinistra, se in mezzo c'è uno spazio largo o se comincia
 * con una lettera grande.
 */
class Row(
    val strokes: List<Stroke>,
    /** Quanto è grande il carattere rispetto al resto della pagina. */
    val scale: Float,
    /** Sopra, nella stessa pagina, non c'è altro. */
    val isTop: Boolean,
    /** Sotto, nella stessa pagina, non c'è altro. */
    val isBottom: Boolean,
    /** Quanto è lontana dalla riga prima, in interlinee. Null se quella non le sta sopra: comincia una colonna. */
    val gapAbove: Float?,
    val gapBelow: Float?,
    /** Quanto comincia più a destra delle altre, in altezze di riga. */
    val indent: Float,
    /** Quanto finisce prima del margine destro, in altezze di riga. */
    val shortfall: Float,
    /** Il testo arriva quasi sempre al margine destro: allora una riga corta chiude un capoverso. */
    val isJustified: Boolean,
    /** Fa parte del gruppo di righe più piccole e più fitte in fondo alla pagina, che di solito sono le note. */
    val isFinePrint: Boolean,
) {
    /** Comincia con una lettera grande, alta più righe. */
    val hasInitial: Boolean get() = strokes.first().isInitial

    val longest: Stroke get() = strokes.maxBy { it.width }
}

/** [initialIn] dice se dove comincia un capitolo c'è una lettera grande. */
fun layoutOf(found: List<Stroke>, photoWidth: Int, photoHeight: Int, initialIn: (Corner) -> Stroke? = { null }): Layout {
    val usual = found.medianBy(weight = { it.width }) { it.thickness }
    // Più sottili ci sono i segni a margine e lo sporco.
    val strokes = found.filter { it.thickness > 0.5f * usual }
    if (strokes.isEmpty()) return Layout(Framing.EMPTY, emptyList())
    val lean = strokes.filter { it.width > 8 * it.thickness }.medianBy(weight = { it.width }) { it.slope }
    val pieces = strokes.map { Piece(it, lean, photoWidth, photoHeight) }

    // Una lettera grande, o un pezzo, può sembrare una riga corta in mezzo alle altre. Da lì non si legge: va cercata.
    val (short, lines) = pieces.partition { it.isLetterBeside(pieces) }
    val layout = layoutOf(lines, lean, initialIn)
    val initials = layout.rows.map { it.strokes.first() }.filter { it.isInitial }
    val others = short.filter { piece -> initials.none { piece.isInside(it) } }
    return if (others.isEmpty()) layout else layoutOf(lines + others, lean, initialIn)
}

private fun layoutOf(pieces: List<Piece>, lean: Float, initialIn: (Corner) -> Stroke?): Layout {
    // Un pezzo della pagina accanto si riconosce così: un bel po' del suo testo sta in righe che escono dalla foto.
    val (beside, whole) = columnsOf(pieces).partition { column ->
        column.filter { it.isCut }.sumOf { it.length } > 0.4 * column.sumOf { it.length }
    }
    val usable = whole.flatten()
    val length = usable.sumOf { it.length }
    val lengthBeside = beside.flatten().sumOf { it.length }
    // Qualche riga che esce di lato, o una così vicina al bordo che ce ne può essere un'altra fuori.
    val isTorn = usable.sumOf { if (it.isCut) it.length else 0.0 } > 0.1 * length || usable.any { it.isAtEdge }
    val heading = headingOf(usable)
    val rows = rowsOf(heading, usable, initialIn) + rowsOf(inReadingOrder(usable - heading), usable, initialIn)
    val framing = when {
        // Troppo per essere solo la pagina accanto.
        lengthBeside > 0.4 * length && lengthBeside > SPARSE_LENGTH -> Framing.CUT
        rows.isEmpty() -> Framing.EMPTY
        rows.size < 4 || length < SPARSE_LENGTH -> Framing.SPARSE
        isTorn -> Framing.CUT
        else -> Framing.WHOLE
    }
    return Layout(framing, rows, lean)
}

/**
 * Un tratto rimesso diritto, come se la foto non fosse storta: [start] ed [end] sono quanto sta a destra, [depth] quanto
 * sta in basso.
 */
private class Piece(val stroke: Stroke, val lean: Float, photoWidth: Int, photoHeight: Int) {
    private val center = (stroke.left + stroke.right) / 2
    val start = stroke.left + lean * stroke.middleAt(stroke.left)
    val end = stroke.right + lean * stroke.middleAt(stroke.right)
    val width get() = end - start
    val height get() = stroke.height
    val depth = depthAt((start + end) / 2)

    /** A che altezza sta senza badare all'inizio, che vicino a una lettera grande si sposta. */
    val clearDepth get() = depthAt(start + 0.4f * width)

    /** Più o meno quante lettere ha. */
    val length: Double = (stroke.width / stroke.thickness).toDouble()

    /** La rete si ferma un po' prima della fine delle parole: se con quel margine si esce dalla foto, il resto manca. */
    val isCut = stroke.left - 0.75f * stroke.thickness < 0.002f * photoWidth ||
        stroke.right + 0.75f * stroke.thickness > 0.998f * photoWidth

    /** Fra questa riga e il bordo di sopra o di sotto non ce ne sta un'altra. */
    val isAtEdge = length > 10 && listOf(stroke.left, stroke.right).any { stroke.middleAt(it) !in height..photoHeight - height }

    fun depthAt(place: Float): Float {
        val x = place - lean * stroke.middleAt(center)
        return stroke.middleAt(x) - lean * x
    }

    fun overlap(other: Piece) = minOf(end, other.end) - maxOf(start, other.start)

    /** Una sta sopra o sotto l'altra. */
    fun shares(other: Piece) = overlap(other) > 0.2f * minOf(width, other.width)

    /** Una lettera o due, con una riga che comincia accanto. */
    fun isLetterBeside(pieces: List<Piece>) = length < 2.5 && pieces.any {
        it.length > 10 && it.start - end in 0f..3 * it.height && abs(it.depthAt(it.start) - depth) < 1.6f * it.height
    }

    fun isInside(initial: Stroke) = center in initial.left..initial.right &&
        abs(stroke.middleAt(center) - initial.middleAt(center)) < initial.height / 2

    /** Stanno su due righe vicine, e una finisce più o meno dove l'altra comincia. */
    fun touches(other: Piece) = overlap(other) > -height && abs(depthTo(other)) in 0.8f * height..2 * height

    /** Quanto è più in basso l'altro, dove stanno uno sull'altro. */
    fun depthTo(other: Piece): Float {
        val middle = (maxOf(start, other.start) + minOf(end, other.end)) / 2
        return other.depthAt(middle) - depthAt(middle)
    }
}

// ── Le colonne ──────────────────────────────────────────────────────────

/** I tratti che stanno uno sotto l'altro, vicini. */
private fun columnsOf(pieces: List<Piece>): List<List<Piece>> {
    val columns = pieces.map { arrayListOf(it) }.toTypedArray()
    val home = IntArray(pieces.size) { it }
    for (a in pieces.indices) {
        for (b in 0..<a) {
            if (home[a] == home[b] || !pieces[a].shares(pieces[b])) continue
            if (abs(pieces[a].depthTo(pieces[b])) > 3 * maxOf(pieces[a].height, pieces[b].height)) continue
            val from = home[a]
            val to = home[b]
            for (i in home.indices) if (home[i] == from) home[i] = to
            columns[to] += columns[from]
            columns[from] = arrayListOf()
        }
    }
    return columns.filter { it.isNotEmpty() }
}

// ── L'ordine ────────────────────────────────────────────────────────────

/**
 * La riga in cima, staccata dal testo: di solito il titolo corrente e il numero. Viene prima di tutto, anche se una parte
 * sta più a destra del testo.
 */
private fun headingOf(pieces: List<Piece>): List<Piece> {
    val top = pieces.minOfOrNull { it.depth } ?: return emptyList()
    val row = pieces.filter { it.depth < top + 0.6f * it.height }
    // Se alla stessa altezza c'è già del testo, quello che è staccato è il titolo di un'altra pagina.
    val isApart = row.none { piece -> pieces.any { it !== piece && it.shares(piece) && piece.depthTo(it) < 1.6f * piece.height } }
    // In un libro aperto la pagina di sinistra può cominciare più in basso: allora è il titolo di quella di destra.
    val isBesideText = pieces.any { piece ->
        piece.length > 10 && row.all { piece.end < it.start } && pieces.none { it.shares(piece) && row.any(it::shares) }
    }
    return if (isApart && !isBesideText) row.sortedBy { it.start } else emptyList()
}

/**
 * L'ordine di lettura, con due regole sole: chi sta sopra viene prima; di due colonne affiancate viene prima quella a sinistra,
 * se in mezzo non c'è una riga larga che le divide. Bastano per due pagine aperte, per le colonne e per i titoli che le
 * attraversano.
 */
private fun inReadingOrder(pieces: List<Piece>): List<Piece> {
    val all = pieces.indices
    fun table(check: (Piece, Piece) -> Boolean) = Array(pieces.size) { a -> BooleanArray(pieces.size) { b -> a != b && check(pieces[a], pieces[b]) } }
    val shares = table { a, b -> a.shares(b) }
    val isAbove = table { a, b -> a.shares(b) && a.depthTo(b) > 0 }
    val isBeside = table { a, b -> !a.shares(b) && abs(a.depthTo(b)) < 0.6f * a.height }

    /**
     * Le parole centrate di un titolo e la battuta breve che viene sotto non si toccano, ma sono nella stessa colonna: ci sono
     * righe che stanno sopra o sotto a tutte e due, e di fianco non c'è niente.
     */
    fun areInOneColumn(a: Int, b: Int) = all.any { shares[a][it] && shares[b][it] } && !isBeside[a][b] &&
        all.none { isBeside[a][it] && shares[b][it] || isBeside[b][it] && shares[a][it] }

    fun comesBefore(a: Int, b: Int): Boolean = when {
        shares[a][b] -> isAbove[a][b]
        areInOneColumn(a, b) -> pieces[a].depthTo(pieces[b]) > 0
        pieces[a].start >= pieces[b].start -> false
        else -> all.none { isAbove[a][it] && isAbove[it][b] || isAbove[b][it] && isAbove[it][a] }
    }

    val order = LinkedHashSet<Int>()
    val visited = BooleanArray(pieces.size)
    fun visit(at: Int) {
        if (visited[at]) return
        visited[at] = true
        for (other in all) if (other != at && comesBefore(other, at)) visit(other)
        order += at
    }
    for (at in all.sortedBy { pieces[it].depth }) visit(at)
    return order.map { pieces[it] }
}

// ── Le righe ────────────────────────────────────────────────────────────

/** Le righe fatte con i tratti [pieces], che sono già in ordine. [page] sono tutti quelli della pagina. */
private fun rowsOf(pieces: List<Piece>, page: List<Piece>, initialIn: (Corner) -> Stroke?): List<Row> {
    val lines = ArrayList<MutableList<Piece>>()
    for (piece in pieces) {
        val last = lines.lastOrNull()?.last()
        val isSameLine = last != null && piece.start > last.end - 0.5f * last.height &&
            abs(piece.depthAt(piece.start) - last.depthAt(last.end)) < 0.4f * maxOf(piece.height, last.height)
        if (isSameLine) lines.last() += piece else lines += mutableListOf(piece)
    }
    val usual = page.medianBy(weight = { it.width }) { it.stroke.thickness }
    return runsOf(lines).flatMap { it.toRows(page, usual, initialIn) }
}

/** Le righe che si leggono una sotto l'altra, prima di saltare a un'altra colonna. */
private fun runsOf(lines: List<List<Piece>>): List<List<List<Piece>>> {
    val runs = ArrayList<MutableList<List<Piece>>>()
    for (line in lines) {
        val run = runs.lastOrNull()
        // La riga proprio sopra può essere solo una parola centrata, che non sta sopra a niente: allora si guarda quella prima.
        val goesOn = run != null && (run.last().isOver(line) ||
            line.first().depth > run.last().first().depth && run.takeLast(2).first().isOver(line))
        if (goesOn) run += line else runs += mutableListOf(line)
    }
    return runs
}

private fun List<Piece>.isOver(line: List<Piece>) = line.any { below -> any { (it.shares(below) || it.touches(below)) && it.depthTo(below) > 0 } }

private fun List<List<Piece>>.toRows(page: List<Piece>, usual: Float, initialIn: (Corner) -> Stroke?): List<Row> {
    val depths = FloatArray(size) { this[it].first().depth }
    val starts = FloatArray(size) { this[it].first().start }
    val ends = FloatArray(size) { this[it].last().end }
    val height = usual * 2.5f
    val left = marginOf(depths, starts, height)
    val right = marginOf(depths, FloatArray(size) { -ends[it] }, height)
    val gaps = FloatArray(size) { if (it == 0) 0f else this[it - 1].first().let { above -> gapBetween(above, this[it]) } }
    val pitch = gaps.drop(1).sorted().let { if (it.isEmpty()) height else it[it.size / 2] }
    val strokes = map { line -> line.mapTo(ArrayList()) { it.stroke } }
    placeInitials(strokes, left, gaps, pitch, usual, initialIn)
    val isJustified = size >= 4 && (0..<size).count { right[it] < height } >= 0.6f * size
    val finePrint = finePrintFrom(gaps)
    return mapIndexed { index, line ->
        Row(
            strokes[index],
            scale = line.medianBy(weight = { it.width }) { it.stroke.thickness } / usual,
            isTop = line.none { piece -> page.any { it !in line && it.shares(piece) && it.depthTo(piece) > 0 } },
            isBottom = line.none { piece -> page.any { it !in line && it.shares(piece) && it.depthTo(piece) < 0 } },
            gapAbove = if (index == 0) null else gaps[index] / pitch,
            gapBelow = if (index == lastIndex) null else gaps[index + 1] / pitch,
            indent = left[index] / height,
            shortfall = right[index] / height,
            isJustified,
            isFinePrint = index >= finePrint,
        )
    }
}

/**
 * Cerca le lettere grandi con cui comincia un capitolo, e le mette davanti alla prima riga: cambiano [strokes], i tratti di
 * ogni riga, e [left], quanto ogni riga sta più a destra del margine. Le righe accanto alla lettera non sono rientrate: le
 * lasciano il posto.
 */
private fun List<List<Piece>>.placeInitials(
    strokes: List<MutableList<Stroke>>,
    left: FloatArray,
    gaps: FloatArray,
    pitch: Float,
    usual: Float,
    initialIn: (Corner) -> Stroke?,
) {
    for (first in indices) {
        // Un capitolo comincia in cima, o staccato da quello che gli sta sopra.
        if (first > 0 && gaps[first] < 1.2f * pitch) continue
        val line = this[first].first()
        // In un titolo una maiuscola è grande quanto le altre lettere.
        val letters = maxOf(usual, line.stroke.thickness)
        val near = first..minOf(first + 6, lastIndex)
        val start = line.stroke.inkLeft
        val edge = near.minOf { this[it].first().stroke.inkLeft } - 1.2f * letters
        val corner = Corner(
            left = edge,
            right = start + if (left[first] < letters) 15 * letters else 2 * letters,
            start,
            middle = line.clearDepth + line.lean * edge,
            line.lean,
            letters,
            above = if (first == 0) 4 * pitch else minOf(4 * pitch, gaps[first] - 1.2f * this[first - 1].first().stroke.thickness),
            below = (near.count() - 1) * pitch + 2 * letters,
        )
        val initial = initialIn(corner) ?: continue
        val depth = initial.middleAt(initial.left) - line.lean * initial.left

        // Accanto alla lettera una riga comincia dopo. O sembra cominciare con lei: allora se ne taglia l'inizio.
        val apart = ArrayList<Int>()
        val mixed = HashMap<Int, Float>()
        for (index in near) {
            val middle = this[index].first().clearDepth - depth
            val ink = initial.inkBetween(middle - 0.9f * letters, middle + 0.5f * letters) ?: break
            val from = this[index].first().stroke.left
            if (from > ink.endInclusive + 0.6f * letters) apart += index
            else if (from > ink.start - 0.5f * letters) mixed[index] = ink.endInclusive
            else break
        }
        if (first !in apart && first !in mixed) continue

        for ((index, end) in mixed) {
            val from = end + 0.85f * letters
            // Un tratto che finisce subito era la lettera stessa.
            if (strokes[index].size > 1 && strokes[index][0].right < from + letters) strokes[index].removeAt(0)
            val guide = near.firstOrNull { it !in mixed }?.let { this[it].first().stroke }
            if (strokes[index][0].left < from && strokes[index][0].right > from) strokes[index][0] = strokes[index][0].cutAt(from, guide)
            left[index] = 0f
        }
        val space = apart.filter { it != first }.ifEmpty { apart }.maxOfOrNull { left[it] } ?: 0f
        for (index in apart) left[index] -= space
        strokes[first].add(0, initial)
    }
}

/** Questo tratto, ma da [start] in poi. La lettera grande ne aveva spostato l'inizio: lì segue la curva di [guide], una riga vicina. */
private fun Stroke.cutAt(start: Float, guide: Stroke?): Stroke {
    val (near, far) = listOf(0.4f, 0.9f).map { left + it * width }
    fun gapAt(x: Float) = if (guide == null) 0f else middleAt(x) - guide.middleAt(x)
    fun placeAt(x: Float) = (guide ?: this).middleAt(x) + gapAt(near) + (gapAt(far) - gapAt(near)) * (x - near) / (far - near)
    val middles = DoubleArray(9) { placeAt(start + (right - start) * it / 8).toDouble() }
    return Stroke(start, right, thickness, fitCurve(DoubleArray(9) { it / 4.0 - 1 }, middles, 4))
}

private fun gapBetween(above: Piece, line: List<Piece>): Float {
    val below = line.maxBy { above.overlap(it) }
    return if (above.overlap(below) > 0) above.depthTo(below) else below.depth - above.depth
}

/**
 * Da che riga cominciano le note. Se non ce ne sono, dopo l'ultima. Con il telefono inclinato la pagina rimpicciolisce un po'
 * alla volta. Le note invece cominciano tutto d'un colpo: uno stacco, e poi righe più piccole e più fitte di quelle sopra.
 */
private fun List<List<Piece>>.finePrintFrom(gaps: FloatArray): Int {
    val sizes = map { line -> line.medianBy(weight = { it.width }) { it.stroke.thickness } }
    // Sotto le note può esserci il numero della pagina.
    val end = if (last().sumOf { it.length } < 6) size - 1 else size
    return (maxOf(4, size / 3 + 1)..<end).firstOrNull { first ->
        val notes = first..<minOf(first + 3, end)
        val pitch = gaps.slice(first - 3..<first).sorted()[1]
        val isSmaller = sizes.slice(notes).average() < 0.95 * sizes.slice(first - 3..<first).average()
        gaps[first] > 1.25f * pitch && isSmaller && notes.drop(1).all { gaps[it] < 0.95f * pitch }
    } ?: size
}

/**
 * Il margine di una colonna: per ogni riga, quanto comincia più in là. La foto può essere storta e la pagina curva: il
 * margine è una linea che si trova togliendo a poco a poco le righe rientrate.
 */
private fun marginOf(depths: FloatArray, starts: FloatArray, height: Float): FloatArray {
    val usual = starts.sorted()[starts.size / 4]
    var kept = starts.indices.filter { starts[it] < usual + height }
    var beyond = FloatArray(starts.size) { starts[it] - starts.min() }
    if (kept.size < 4) return beyond
    val top = depths.min().toDouble()
    val span = (depths.max() - top).coerceAtLeast(1.0)
    fun at(index: Int) = (depths[index] - top) / span * 2 - 1
    repeat(6) {
        val reach = (depths[kept.last()] - depths[kept.first()]) / span
        val degree = if (kept.size >= 10 && reach > 0.7) 2 else if (kept.size >= 4 && reach > 0.4) 1 else 0
        val margin = fitCurve(DoubleArray(kept.size) { at(kept[it]) }, DoubleArray(kept.size) { starts[kept[it]].toDouble() }, degree)
        beyond = FloatArray(starts.size) { index ->
            val value = margin.foldRight(0.0) { part, sum -> sum * at(index) + part }
            (starts[index] - value).toFloat()
        }
        // Se qualcuna sta molto più in fuori, il margine passa di lì e le altre rientrano: succede nei dialoghi.
        val room = if (beyond.any { it < -0.45f * height }) 0f else 0.3f * height
        val closer = starts.indices.filter { beyond[it] < room }
        if (closer.size < 3 || closer == kept) return beyond
        kept = closer
    }
    return beyond
}

/** Il valore di mezzo, dove chi pesa di più conta di più. */
private inline fun <T> List<T>.medianBy(weight: (T) -> Float, value: (T) -> Float): Float {
    if (isEmpty()) return 0f
    val sorted = map { value(it) to weight(it) }.sortedBy { it.first }
    var left = sorted.sumOf { it.second.toDouble() } / 2
    for ((each, share) in sorted) {
        left -= share
        if (left <= 0) return each
    }
    return sorted.last().first
}

/** Con meno lettere di così non è una pagina. */
private const val SPARSE_LENGTH = 80.0
