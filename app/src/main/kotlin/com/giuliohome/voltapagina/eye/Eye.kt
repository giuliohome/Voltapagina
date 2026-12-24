package com.giuliohome.voltapagina.eye

import android.content.Context
import com.giuliohome.voltapagina.page.Framing
import com.giuliohome.voltapagina.page.Layout
import com.giuliohome.voltapagina.page.Row
import com.giuliohome.voltapagina.page.layoutOf

/** Chi sa leggere una foto. */
interface Sight {
    /** Uno sguardo veloce: dove sono le righe, e che cosa dicono le più lunghe. */
    fun glance(frame: Frame): Glance

    fun read(photo: Photo, row: Row, language: String): List<Reading>
}

/** Quello che si capisce da uno sguardo. */
class Glance(
    /** La foto girata in modo che il testo sia diritto. */
    val photo: Photo,
    val layout: Layout,
    /** Qualche riga presa da tutta la pagina, fra quelle che si leggono bene: basta per sapere in che lingua è, e se è già stata letta. */
    val lines: List<String>,
    /** Da 0 a 1: quanto si legge bene. */
    val clarity: Float,
    /** Di quanti quarti di giro, in senso orario, è girata rispetto allo schermo. */
    val turn: Int = 0,
    /** Quanto è larga di solito una lettera, in punti della foto. */
    val letterWidth: Float = 0f,
) {
    val isClear: Boolean get() = clarity >= CLEAR

    /** Quanto sono alte le lettere basse, in punti della foto. */
    val letterHeight: Float get() = layout.letterHeight

    val isDark: Boolean get() = photo.average() < DARK

    private companion object {
        const val CLEAR = 0.85f

        /** La fotocamera schiarisce da sola quello che vede: se resta così scuro, la luce non basta. */
        const val DARK = 50f
    }
}

/** L'occhio: due reti neurali, una che trova le righe e una che le legge. */
class Eye(internal val finder: Finder, internal val letters: Letters) : Sight {

    /** Come sta il testo rispetto allo schermo, in quarti di giro. Di solito resta com'era l'ultima volta. */
    private var usualTurn = 0

    override fun glance(frame: Frame): Glance {
        val first = attempt(frame, usualTurn)
        val others = when {
            first.isSideways -> listOf(1, 3)
            first.glance.layout.framing != Framing.EMPTY && !first.glance.isClear -> listOf(2)
            else -> emptyList()
        }
        val best = others.map { attempt(frame, (usualTurn + it) % 4).glance }.plus(first.glance).maxBy { it.clarity }
        if (best.isClear) usualTurn = best.turn
        return best
    }

    override fun read(photo: Photo, row: Row, language: String): List<Reading> = row.strokes.map { letters.read(photo, it, language) }

    private class Attempt(val glance: Glance, val isSideways: Boolean)

    private fun attempt(frame: Frame, turn: Int): Attempt {
        val photo = frame.photo.turned(frame.turn + turn)
        val found = finder.find(photo)
        val layout = layoutOf(if (found.isSideways) emptyList() else found.strokes, photo.width, photo.height, photo::initialIn)
        val readings = layout.rows.sample().map { letters.read(photo, it) }
        val clarity = if (readings.isEmpty()) 0f else readings.map { it.trust }.average().toFloat()
        val lines = readings.filter { it.isSure }.map { it.text }
        val letterWidth = readings.map { it.letterWidth }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        return Attempt(Glance(photo, layout, lines, clarity, turn, letterWidth), found.isSideways)
    }

    /**
     * Qualche riga presa da tutta la pagina: di ogni gruppo la più lunga. L'ultima colonna ha i suoi: può essere la pagina
     * accanto, che dove finisce un capitolo ha poche righe, e se non se ne legge una non si capisce che è nuova.
     */
    private fun List<Row>.sample(): List<Stroke> {
        val last = indexOfLast { it.gapAbove == null }.coerceAtLeast(0)
        return listOf(take(last), drop(last)).flatMap { rows -> rows.chunked(size / SAMPLE + 1) { part -> part.map { it.longest }.maxBy { it.width } } }
    }

    private companion object {
        /** Quante righe leggere, più o meno. */
        const val SAMPLE = 5
    }
}

/** L'occhio con le reti che stanno dentro l'app. */
fun openEye(context: Context): Eye {
    fun bytes(name: String) = context.assets.open("models/$name").use { it.readBytes() }
    return Eye(Finder(LocalNet(bytes("find.onnx"))), Letters(LocalNet(bytes("read.onnx")), bytes("letters.txt").decodeToString()))
}
