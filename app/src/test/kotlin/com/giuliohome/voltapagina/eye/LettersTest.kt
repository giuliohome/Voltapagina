package com.giuliohome.voltapagina.eye

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LettersTest {

    /** Una riga da 130 a 270. Alla rete si dà anche un po' di margine: in tutto da 100 a 300. */
    private val stroke = Stroke(left = 130f, right = 270f, thickness = 40f, curve = doubleArrayOf(50.0))

    /**
     * Quello che si legge se la rete vede le lettere di [votes], una per ogni pezzetto della riga. Il puntino vuol dire
     * «nessuna». [trust] è quanto è sicura delle altre.
     */
    private fun read(votes: String, trust: Float = 1f): Reading {
        val alphabet = "abcdefghijklmnopqrstuvwxyz,"
        val choices = "·$alphabet "
        val scores = FloatArray(votes.length * choices.length)
        for ((step, vote) in votes.withIndex()) scores[step * choices.length + choices.indexOf(vote)] = if (vote == '·') 1f else trust
        return Letters({ _, _ -> scores }, alphabet).read(photoOf(400, 100) { _, _ -> 255 }, stroke)
    }

    /** Le strisce che arrivano alla rete, riga per riga: vero dove c'è del nero. */
    private fun stripsOf(photo: Photo, stroke: Stroke): List<List<List<Boolean>>> {
        val strips = ArrayList<List<List<Boolean>>>()
        val net = Net { input, (_, _, height, width) ->
            strips += List(height) { row -> List(width) { column -> input[row * width + column] < 0 } }
            FloatArray(3)
        }
        Letters(net, alphabet = "a").read(photo, stroke)
        return strips
    }

    private fun stripOf(photo: Photo, stroke: Stroke) = stripsOf(photo, stroke).last()

    // ── Le lettere ──

    @Test
    fun `una lettera vista più volte di fila è una sola, ma le doppie restano`() {
        assertEquals("ano", read("aannnoo").text)
        assertEquals("anno", read("aann·noo").text)
    }

    @Test
    fun `gli spazi dividono le parole`() {
        assertEquals("la casa", read("l·a·  ·casa").text)
    }

    @Test
    fun `si fida quanto la rete si fida delle lettere, e per niente se non ce ne sono`() {
        assertEquals(0.6f, read("·a··b··c··", trust = 0.6f).trust, 0.001f)
        assertEquals(0f, read("··········").trust, 0f)
    }

    @Test
    fun `nel dubbio sceglie la lettera che in quella lingua si usa`() {
        fun readIn(language: String?, trust: Float): String {
            // Per una lettera sola: quanto la rete crede che non ci sia niente, che sia una «y», che sia una «ó», che sia uno spazio.
            val letters = Letters({ _, _ -> floatArrayOf(0f, 1 - trust, trust, 0f) }, alphabet = "yó")
            return letters.read(photoOf(400, 100) { _, _ -> 255 }, stroke, language).text
        }

        assertEquals("y", readIn("en", trust = 0.6f))
        assertEquals("ó", readIn("es", trust = 0.6f))
        assertEquals("Senza sapere la lingua vince il voto più alto", "ó", readIn(null, trust = 0.6f))
        assertEquals("Un nome straniero ben stampato resta com'è", "ó", readIn("en", trust = 0.95f))
    }

    // ── I numeri romani ──

    /** Quello che si legge in [stroke] se la rete dà i voti di [steps], un pezzetto dopo l'altro. */
    private fun readVotes(vararg steps: Map<Char, Float>, stroke: Stroke = this.stroke): Reading {
        val alphabet = "IlVX.ùoO01"
        val choices = "·$alphabet "
        val scores = steps.flatMap { votes -> choices.map { votes[it] ?: 0f } }.toFloatArray()
        return Letters({ _, _ -> scores }, alphabet).read(photoOf(400, 100) { _, _ -> 255 }, stroke)
    }

    private val nothing = mapOf('·' to 1f)

    @Test
    fun `una «II» da sola può sembrare una «ù», ma se può essere un numero lo è`() {
        val unsure = mapOf('ù' to 0.5f, 'I' to 0.25f, 'l' to 0.15f, '·' to 0.1f)

        assertEquals("II", readVotes(unsure, nothing, unsure).text)
        assertEquals("VII.", readVotes(mapOf('V' to 0.9f), unsure, nothing, unsure, mapOf('.' to 0.8f)).text)
    }

    @Test
    fun `una parola o un numero in cifre restano come sono`() {
        val one = mapOf('1' to 0.9f, 'I' to 0.1f)

        assertEquals("11", readVotes(one, nothing, one).text)
        assertEquals("lo", readVotes(mapOf('l' to 0.9f), mapOf('o' to 0.9f)).text)
        assertEquals("Non esiste", "XXXX", readVotes(*Array(7) { if (it % 2 == 0) mapOf('X' to 0.6f, '1' to 0.4f) else nothing }).text)
    }

    @Test
    fun `una riga corta si allarga, soprattutto se può essere un numero`() {
        // Alla rete si dà anche un po' di margine, tre quarti di lettera da ogni parte.
        fun widthsOf(length: Int) = stripsOf(photoOf(2000, 60) { _, _ -> 255 }, Stroke(20f, 20f + 20 * length, 20f, doubleArrayOf(30.0)))
            .map { it.first().size / (length + 1.5f) }

        val usual = widthsOf(80).single()
        assertEquals(1.25f, widthsOf(20).single() / usual, 0.03f)
        val (numeral, words) = widthsOf(10)
        assertEquals("Prima si cerca un numero romano", 1.6f, numeral / usual, 0.03f)
        assertEquals("Poi delle parole", 1.25f, words / usual, 0.03f)
    }

    // ── La lettera grande di un capitolo ──

    /** Tutta nera, con un filo di carta intorno. */
    private val portrait = photoOf(50, 75) { x, y -> if (x in 1..48 && y in 1..73) 0 else 255 }
    private val initial = Stroke(left = 10f, right = 60f, thickness = 40f, curve = doubleArrayOf(50.0), portrait)

    @Test
    fun `una lettera grande è una sola, ed è una maiuscola`() {
        // Da sola una «O» somiglia a uno zero, e una «I» a un uno.
        val round = readVotes(nothing, mapOf('0' to 0.5f, 'o' to 0.3f, 'O' to 0.1f), mapOf('V' to 0.6f), stroke = initial)
        assertEquals("O", round.text)
        assertEquals("I", readVotes(mapOf('1' to 0.4f, 'l' to 0.4f, 'V' to 0.5f), stroke = initial).text)

        assertEquals("Il suo posto è quello che occupa nella foto", listOf(10f, 60f), round.edges.toList())
    }

    @Test
    fun `della lettera grande si legge il ritratto, non la foto`() {
        // La foto è tutta bianca.
        val strip = stripOf(photoOf(400, 100) { _, _ -> 255 }, initial)

        assertTrue(strip[24][strip[24].size / 2])
        assertEquals("Carta ai lati", listOf(false, false), listOf(strip[24].first(), strip[24].last()))
        assertEquals("E sopra e sotto", listOf(false, false), listOf(strip.first(), strip.last()).map { true in it })
    }

    // ── Il loro posto ──

    @Test
    fun `le lettere si dividono tutta la riga, ognuna fino a metà strada dalla prossima`() {
        // Ogni pezzetto è largo 20: le lettere stanno a 150, a 190 e a 250.
        val edges = read("··a·b··c··").edges.toList()

        assertEquals(listOf(170f, 220f), edges.subList(1, 3))
        assertTrue("$edges", edges.first() <= stroke.left && edges.last() >= stroke.right)
    }

    @Test
    fun `una lettera non finisce mai prima di cominciare, nemmeno se sporge dalla riga`() {
        // La riga trovata è un po' più corta delle parole: qui la prima lettera sta a 110, e la virgola a 290.
        val edges = read("ab······c,").edges.toList()

        assertTrue("$edges", edges.zipWithNext().all { (from, to) -> from <= to })
    }

    @Test
    fun `tolti i segni a margine, le lettere restano dov'erano`() {
        val reading = Reading("|ecco<", floatArrayOf(0f, 10f, 20f, 30f, 40f, 50f, 60f), trust = 1f).filtered { it in 1..4 }

        assertEquals("ecco", reading.text)
        assertEquals(listOf(10f, 20f, 30f, 40f, 50f), reading.edges.toList())
    }

    // ── La striscia ──

    @Test
    fun `nella striscia ci stanno anche le lettere che salgono e che scendono`() {
        // Le lettere basse sono alte 20. Questa sporge di 10 sopra e di 10 sotto.
        val stroke = Stroke(left = 50f, right = 250f, thickness = 20f, curve = doubleArrayOf(99.5))
        val strip = stripOf(photoOf(300, 200) { x, y -> if (x in 140..159 && y in 80..119) 0 else 255 }, stroke)

        assertEquals("Quaranta punti dell'altezza della riga", 48 * 40 / stroke.height, strip.count { true in it }.toFloat(), 1f)
    }

    @Test
    fun `una riga curva arriva alla rete diritta`() {
        // Ai lati sta 40 punti più in basso che in mezzo, ed è alta solo 10.
        val curved = Stroke(left = 50f, right = 350f, thickness = 10f, curve = doubleArrayOf(60.0, 0.0, 40.0))
        val strip = stripOf(photoOf(400, 160) { x, y -> if (abs(y - curved.middleAt(x.toFloat())) <= 5) 0 else 255 }, curved)

        for (column in strip.first().indices) {
            assertEquals("A metà della striscia, che è alta 48", 23.5, strip.indices.filter { strip[it][column] }.average(), 2.0)
        }
    }

    @Test
    fun `in una riga storta le lettere restano in piedi`() {
        // La riga scende di un punto ogni due. In mezzo c'è una «I», che le sta perpendicolare.
        val leaning = Stroke(left = 50f, right = 250f, thickness = 20f, curve = doubleArrayOf(100.0, 50.0))
        val strip = stripOf(photoOf(300, 200) { x, y -> if (abs((x - 150) + (y - 100) / 2f) <= 3) 0 else 255 }, leaning)

        val middle = strip.first().indices.average()
        for (row in strip) assertEquals(middle, row.indices.filter { row[it] }.average(), 1.0)
    }
}
