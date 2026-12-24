package com.giuliohome.voltapagina.page

import com.giuliohome.voltapagina.eye.Stroke
import kotlin.math.abs

/** Un pezzo di riga nella foto, da [from] a [to]. */
class Spot(val stroke: Stroke, val from: Float, val to: Float)

/** Una pagina letta, o la parte letta finora. Quando si allunga, quello che c'era già non cambia. */
class Page internal constructor(
    /** Un capoverso per riga. */
    val text: String,
    /** Le frasi intere. L'ultima può restare a metà solo se la pagina è finita. */
    val sentences: List<IntRange>,
    val isComplete: Boolean,
    /** Il numero stampato, se c'è. */
    val number: Int?,
    /** L'inizio di una parola che continua nella pagina dopo. */
    val leftover: String,
    /** Titoli correnti, quelli che si ripetono in cima a ogni pagina. */
    val heads: Set<String>,
    private val places: List<Place>,
    internal val grams: Set<String>,
    /** Ne è rimasto fuori un pezzo dalla foto. */
    internal val isCut: Boolean,
) {
    /** Dov'è nella foto ogni lettera del testo. Gli spazi aggiunti andando a capo non ci sono. */
    internal class Place(val stroke: Stroke?, val from: Float, val to: Float)

    /** Le righe della foto che sono finite nel testo, nell'ordine in cui si leggono. */
    val strokes: List<Stroke> = places.mapNotNull { it.stroke }.distinct()

    /** Dove stanno nella foto le lettere [letters]: un pezzo per ogni riga che attraversano. */
    fun spots(letters: IntRange): List<Spot> {
        val spots = ArrayList<Spot>()
        for (index in letters) {
            val place = places.getOrNull(index) ?: continue
            val stroke = place.stroke ?: continue
            val last = spots.lastOrNull()
            if (last != null && last.stroke === stroke) spots[spots.lastIndex] = Spot(stroke, last.from, place.to)
            else spots += Spot(stroke, place.from, place.to)
        }
        return spots
    }

    /** La lettera più vicina a un punto della foto, o null se lì non c'è testo. */
    fun letterAt(x: Float, y: Float): Int? {
        var best: Int? = null
        var least = Float.MAX_VALUE
        for ((index, place) in places.withIndex()) {
            val stroke = place.stroke ?: continue
            val across = maxOf(place.from - x, x - place.to, 0f)
            val down = abs(stroke.middleAt(x.coerceIn(place.from, place.to)) - y)
            if (across > 2 * stroke.height || down > stroke.height) continue
            if (across + down < least) {
                least = across + down
                best = index
            }
        }
        return best
    }

    /**
     * Vero se la riga [line], appena vista, è di questa pagina. Una foto un po' diversa dà qualche lettera diversa. Null se non
     * si capisce: è letta male, o è così corta che può trovarsi uguale in mille pagine.
     */
    internal fun has(line: String): Boolean? {
        val few = gramsOf(line)
        return when {
            few.size < 6 -> null
            has(few) -> true
            shareOf(few) > 0.2f -> null
            else -> false
        }
    }

    /** Vero se è una pagina di poche parole, proprio queste: una dedica, un titolo. */
    internal fun isJust(words: String): Boolean = gramsOf(words).let { has(it) && grams.size < 2 * it.size }

    /** Vero se in [words] ci sono le ultime righe di questa pagina. Una può essere stata letta male, perché tagliata a metà. */
    internal fun endsIn(words: String): Boolean {
        val found = gramsOf(words)
        val last = gramsOf(text.takeLast(150))
        return last.count(found::contains) > last.size / 2
    }

    /**
     * Ogni lettera sbagliata cambia cinque gruppi, e una foto brutta ne ha tante. Ma due pagine diverse ne hanno in comune
     * pochissimi. Solo le righe corte si possono somigliare di più, come «Capitolo secondo» e «Capitolo terzo».
     */
    private fun has(few: Set<String>) = shareOf(few) > if (few.size < 20) 0.5f else 0.3f

    /** Quanti dei gruppi [few] ci sono anche in questa pagina, da 0 a 1. */
    private fun shareOf(few: Set<String>) = if (few.isEmpty()) 0f else few.count(grams::contains) / few.size.toFloat()
}

/** Vero se la riga [line], appena vista, è di una di queste pagine. Null se non si capisce. */
internal fun List<Page>.have(line: String): Boolean? = map { it.has(line) }.let { if (true in it) true else if (null in it) null else false }

/**
 * Vero se le righe [lines], appena viste, sono in queste pagine. Una riga su quindici può non esserci: la prima volta era sfuggita,
 * o adesso è letta male. Se ne manca di più è un'altra pagina: in una filastrocca o in un libro di preghiere si somigliano.
 */
fun List<Page>.contain(lines: List<String>): Boolean {
    val words = lines.joinToString("")
    return if (lines.all { have(it) == null }) any { it.isJust(words) } else shareMissing(words) < 0.07f
}

/**
 * Quanta parte di [words] non è in queste pagine, da 0 a 1. Una lettera sbagliata qua e là non conta: contano quelle che
 * mancano tutte di fila, come una strofa nuova prima del ritornello.
 */
fun List<Page>.shareMissing(words: String): Float {
    val letters = lettersOf(words)
    val found = letters.windowed(5).joinToString("") { gram -> if (any { gram in it.grams }) " " else "x" }
    return Missing.findAll(found).sumOf { it.value.length } / letters.length.coerceAtLeast(1).toFloat()
}

/** Le lettere senza spazi e senza segni, a gruppi di cinque: bastano a riconoscere una riga letta un po' diversa. */
internal fun gramsOf(text: String): Set<String> {
    val letters = lettersOf(text)
    return if (letters.length < 5) setOf(letters) - "" else letters.windowed(5).toSet()
}

private fun lettersOf(text: String) = text.filter { it.isLetterOrDigit() }.lowercase()

/** Più di dieci di fila. Ogni tanto anche in un testo nuovo un gruppo si trova, per caso. */
private val Missing = Regex("x( ?x){10,}")
