package com.giuliohome.voltapagina.eye

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Quello che c'è scritto in una riga. */
class Reading(
    val text: String,
    /** Dove comincia ogni lettera nella foto, da sinistra. In fondo c'è anche dove finisce l'ultima. */
    val edges: FloatArray,
    /** Da 0 a 1: quanto è sicura la rete, in media. Con una foto mossa scende. */
    val trust: Float,
) {
    val isSure: Boolean get() = trust > 0.8f

    /** Quanto è larga una lettera, in media. */
    val letterWidth: Float get() = if (text.isEmpty()) 0f else (edges.last() - edges.first()) / text.length

    /** Solo le lettere che vanno bene a [keep], che riceve il loro posto nel testo. */
    fun filtered(keep: (Int) -> Boolean): Reading {
        val kept = text.indices.filter(keep)
        if (kept.size == text.length) return this
        val ends = FloatArray(kept.size + 1) { if (it < kept.size) edges[kept[it]] else edges[(kept.lastOrNull() ?: -1) + 1] }
        return Reading(kept.map { text[it] }.joinToString(""), ends, trust)
    }
}

/** Legge le lettere di una riga. [alphabet] sono quelle che la rete conosce, nel suo ordine. */
class Letters(private val net: Net, private val alphabet: String) {

    // La rete divide la riga in tanti passi, e a ogni passo dà un voto a ogni scelta. La prima vuol dire «qui non comincia nessuna
    // lettera», l'ultima è lo spazio.
    private val choices = alphabet.length + 2
    private val weights = HashMap<String?, FloatArray>()
    private val numerals = NumeralTwins.map { (letter, twins) -> letter to twins.map(alphabet::indexOf).filter { it >= 0 }.map { it + 1 }.toIntArray() }

    /** Una lettera, a che passo comincia, e quanto è sicura la rete. */
    private class Mark(val letter: Char, val step: Int, val trust: Float)

    /** Con la lingua del libro si sbaglia un po' meno: in inglese «daisó» è più facile che sia «daisy». */
    fun read(photo: Photo, stroke: Stroke, language: String? = null): Reading {
        if (stroke.initial != null) {
            val initial = initialIn(scoresOf(stroke.initial.asStrip()))
            return Reading(initial.letter.toString(), floatArrayOf(stroke.inkLeft, stroke.inkRight), initial.trust)
        }
        val length = stroke.width / stroke.thickness
        if (length < NUMERAL) {
            // Più larga del solito: con le «I» troppo strette, di «VIII» ne resterebbero due.
            val strip = photo.straighten(stroke, stretch = 1.6f)
            val scores = scoresOf(strip)
            numeralIn(scores)?.let { return readingOf(it, scores.size / choices, strip, stroke) }
        }
        val strip = photo.straighten(stroke, stretch = if (length < TITLE) 1.25f else 1f)
        val scores = scoresOf(strip)
        return readingOf(marksIn(scores, weights.getOrPut(language) { weightsFor(language) }), scores.size / choices, strip, stroke)
    }

    private fun scoresOf(strip: Strip) = net.run(strip.input, 1, 3, STRIP_HEIGHT, strip.width)

    /** Le lettere [marks], trovate dividendo in [steps] passi la striscia di [stroke]. */
    private fun readingOf(marks: List<Mark>, steps: Int, strip: Strip, stroke: Stroke): Reading {
        if (marks.isEmpty()) return Reading("", floatArrayOf(stroke.inkLeft), 0f)
        val stops = marks.map { strip.from + (it.step + 0.5f) * (strip.to - strip.from) / steps }
        // Una virgoletta può stare ancora più in fuori: ogni lettera deve finire dopo dove comincia.
        val edges = FloatArray(stops.size + 1) {
            when (it) {
                0 -> min(stroke.inkLeft, stops.first())
                stops.size -> max(stroke.inkRight, stops.last())
                else -> (stops[it - 1] + stops[it]) / 2
            }
        }
        return Reading(marks.joinToString("") { it.letter.toString() }, edges, marks.map { it.trust }.average().toFloat())
    }

    /** A ogni passo la scelta più votata. La stessa per più passi di fila è una lettera sola. */
    private fun marksIn(scores: FloatArray, weights: FloatArray): List<Mark> {
        val marks = ArrayList<Mark>()
        var last = 0
        for (step in 0..<scores.size / choices) {
            val start = step * choices
            var best = 0
            var highest = scores[start]
            for (choice in 1..<choices) {
                val score = scores[start + choice] * weights[choice]
                if (score > highest) {
                    best = choice
                    highest = score
                }
            }
            if (best != 0 && best != last) marks += Mark(if (best == choices - 1) ' ' else alphabet[best - 1], step, scores[start + best])
            last = best
        }
        return marks
    }

    /**
     * Le lettere di un numero romano, se non c'è altro. Da sole somigliano ad altri segni, e una «II» può sembrare una «ù»: a
     * scegliere solo fra quelle dei numeri ci si sbaglia molto meno. Null se non è un numero romano.
     */
    private fun numeralIn(scores: FloatArray): List<Mark>? {
        val marks = ArrayList<Mark>()
        var last: Char? = null
        for (step in 0..<scores.size / choices) {
            val start = step * choices
            val votes = numerals.map { (letter, twins) -> Mark(letter, step, twins.map { scores[start + it] }.sum()) }
            val best = votes.maxBy { it.trust }
            val nothing = scores[start]
            // Qui c'è un'altra lettera.
            if (nothing + votes.map { it.trust }.sum() < 0.2f || scores[start + choices - 1] > 0.5f) return null
            if (best.trust > nothing && best.letter != last) marks += best
            last = best.letter.takeIf { best.trust > nothing }
        }
        val isNumeral = marks.size > 0 && marks.all { it.trust > 0.3f } && Numeral.matches(marks.joinToString("") { it.letter.toString() })
        // Se le «I» sono proprio degli uno, è un numero scritto in cifre.
        val one = alphabet.indexOf('1') + 1
        val isInDigits = marks.all { it.letter in "I." } && marks.any { scores[it.step * choices + one] > 0.8f }
        return marks.takeIf { isNumeral && !isInDigits }
    }

    /** La maiuscola più votata. Da sola la O sembra uno zero e la I un uno: i voti di chi le somiglia vanno a lei. */
    private fun initialIn(scores: FloatArray): Mark = (0..<scores.size / choices).map { step ->
        val votes = HashMap<Char, Float>()
        for ((index, letter) in alphabet.withIndex()) {
            val initial = if (letter == '0') 'O' else if (letter in "1l|") 'I' else letter.uppercaseChar()
            votes[initial] = (votes[initial] ?: 0f) + scores[step * choices + 1 + index]
        }
        votes.maxBy { it.value }.let { Mark(it.key, step, it.value) }
    }.maxBy { it.trust }

    /** Quanto conta il voto dato a ogni lettera. Una che in quella lingua non c'è può stare in un nome, ma ci vuole un voto alto. */
    private fun weightsFor(language: String?): FloatArray {
        val usual = MarkedLetters[language]
        return FloatArray(choices) {
            val letter = alphabet.getOrNull(it - 1)
            if (usual == null || letter == null || letter <= '\u007F' || !letter.isLetter() || letter.lowercaseChar() in usual) 1f else 0.1f
        }
    }

    private companion object {
        /** Una riga più corta, in altezze delle lettere basse, può essere un titolo. */
        const val TITLE = 30

        /** Una più corta ancora può essere solo un numero. */
        const val NUMERAL = 12

        /** Le lettere dei numeri romani, e i segni con cui si confondono. */
        val NumeralTwins = mapOf('I' to "Il|1", 'V' to "V", 'X' to "Xx×", 'L' to "L", 'C' to "C", '.' to ".")
        val Numeral = Regex("""(?!\.)(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})\.?""")
    }
}

/** Le lettere con un segno che si trovano nei libri di ogni lingua. */
private val MarkedLetters = mapOf(
    "it" to "àèéìíîòóùúªº",
    "en" to "àçèéêëïôöæœ",
    "fr" to "àâæçèéêëîïôœùûüÿ",
    "de" to "àäéèöüß",
    "es" to "áçéíñóúüªº",
    "pt" to "àáâãçéêíóôõúüªº",
)

/** Una riga raddrizzata, nella forma che vuole la rete. Va dal punto [from] al punto [to] della foto. */
private class Strip(val width: Int, val input: FloatArray, val from: Float, val to: Float)

/**
 * Segue la curva della riga e ne fa una striscia diritta: le lettere restano intere anche vicino alla piega. Con [stretch] più
 * grande di uno si allargano.
 */
private fun Photo.straighten(stroke: Stroke, stretch: Float = 1f): Strip {
    val step = stroke.height / STRIP_HEIGHT
    val margin = 0.75f * stroke.thickness
    val from = stroke.left - margin
    val to = stroke.right + margin
    val width = max(6, ceil((to - from) / step * stretch / 8).toInt()) * 8
    val input = FloatArray(3 * STRIP_HEIGHT * width)
    // Se la foto è molto più fitta della striscia si fa la media di più punti, come quando si rimpicciolisce.
    val samples = if (step > 1.4f) ceil(step).toInt() else 1
    val stepX = (to - from) / (width - 1)
    for (column in 0..<width) {
        val x = from + column * stepX
        val middle = stroke.middleAt(x)
        val slope = stroke.slopeAt(x)
        val length = sqrt(1 + slope * slope)
        for (row in 0..<STRIP_HEIGHT) {
            var light = 0f
            for (i in 0..<samples) {
                val down = (row - (STRIP_HEIGHT - 1) / 2f + (i + 0.5f) / samples - 0.5f) * step
                for (j in 0..<samples) {
                    val along = ((j + 0.5f) / samples - 0.5f) * step
                    light += lightAt(x + (along - slope * down) / length, middle + (slope * along + down) / length)
                }
            }
            light /= samples * samples
            for (channel in 0..2) input[(channel * STRIP_HEIGHT + row) * width + column] = minOf(light * Tint[channel], 255f) / 127.5f - 1
        }
    }
    return Strip(width, input, from, to)
}

/** Una lettera sola, in mezzo alla striscia, alta tre quarti e con tanta carta ai lati: così la rete la riconosce quasi sempre. */
private fun Photo.asStrip() = straighten(Stroke(-0.4f * height, width + 0.4f * height, height / INITIAL_HEIGHT, doubleArrayOf((height - 1) / 2.0)))

private const val STRIP_HEIGHT = 48

/**
 * Il blu, il verde e il rosso di una carta un po' calda. La rete ha imparato da foto a colori: con il grigio puro sbaglia un
 * po' di più, soprattutto gli apostrofi. Con questa tinta, sulle stesse pagine, legge bene quanto con i colori veri.
 */
private val Tint = floatArrayOf(0.75f, 0.97f, 1.12f)
