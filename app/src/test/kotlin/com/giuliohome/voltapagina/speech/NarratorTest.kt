package com.giuliohome.voltapagina.speech

import com.giuliohome.voltapagina.data.Tone
import com.giuliohome.voltapagina.page.sentencesIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NarratorTest {

    private val floor = FakeFloor()
    private val engines = mutableListOf<FakeEngine>()
    private val engine get() = engines.last()

    /** Quelle del prossimo motore che si apre. Per l'italiano la migliore è Chiara. */
    private var voices = listOf(Voice("emma", "en"), Voice("chiara", "it"), Voice("marco", "it"), Voice("luca", "it"))

    /** Il nome del prossimo motore che si apre. */
    private var name = "google"

    /** Quanto ci mette ad aprirsi, in millisecondi. */
    private var slowness = 0L

    private val night = "Era notte. Pioveva forte, e nessuno usciva di casa. Poi qualcuno bussò."
    private var pages = 0

    private fun TestScope.narrator() = Narrator(backgroundScope, floor) { listener ->
        delay(slowness)
        FakeEngine(voices, listener, name).also { engines += it }
    }

    /** Arriva una pagina. La prima è la numero 1. */
    private fun TestScope.reads(text: String, narrator: Narrator = narrator(), language: String = "it"): Narrator {
        val page = ++pages
        val phrases = sentencesIn(text).map { letters ->
            Phrase(page, letters, text.substring(letters), language, endsParagraph = text.getOrNull(letters.last + 1) == '\n')
        }
        narrator.add(phrases)
        runCurrent()
        return narrator
    }

    /** Finisce la frase che sta dicendo. */
    private fun TestScope.goesOn() {
        engine.finishesOne()
        runCurrent()
    }

    /** Va avanti fino a [word]. */
    private fun TestScope.reaches(word: String) {
        while (word !in engine.queue.first().text.orEmpty()) goesOn()
        engine.starts()
        engine.says(word)
        runCurrent()
    }

    /** Dice tutto quello che c'è. */
    private fun TestScope.finishes() {
        while (engine.queue.isNotEmpty()) goesOn()
    }

    private val Narrator.pace get() = narration.value.pace

    /** La parola che si sente, ritrovata in [night]. */
    private val Narrator.word get() = narration.value.word?.let { night.substring(it) }

    // ── Il nastro ──

    @Test
    fun `ha sempre pronta la frase dopo, così non ci sono buchi`() = runTest {
        reads(night)
        assertEquals(listOf("Era notte.", "Pioveva forte, e nessuno usciva di casa."), engine.texts)

        val second = engine.queue.last()
        reaches("Pioveva")
        assertEquals(listOf("Pioveva forte, e nessuno usciva di casa.", "Poi qualcuno bussò."), engine.texts)
        assertSame("Non la ferma per ricominciarla", second, engine.queue.first())
    }

    @Test
    fun `fra un capoverso e l'altro fa una pausa`() = runTest {
        reads("Capitolo primo\nEra notte.")

        assertEquals("Il silenzio è quello senza testo", listOf("Capitolo primo", null, "Era notte."), engine.queue.map { it.text })
    }

    @Test
    fun `segue la parola sulla pagina, anche ripartendo da metà frase`() = runTest {
        val narrator = reads(night)
        narrator.goTo(page = 1, letter = night.indexOf("nessuno"))
        runCurrent()

        for (word in listOf("casa", "qualcuno")) {
            reaches(word)
            assertEquals(word, narrator.word)
        }
    }

    @Test
    fun `quando comincia un'altra frase, la parola di prima si spegne`() = runTest {
        val narrator = reads(night)
        reaches("notte")
        goesOn()
        engine.starts()
        runCurrent()

        assertNull(narrator.word)
    }

    @Test
    fun `finita la pagina tace, e con quella dopo ricomincia da sola`() = runTest {
        val narrator = reads(night)
        finishes()
        assertEquals(Pace.DONE, narrator.pace)
        assertFalse("Lascia la parola agli altri", floor.isTaken)

        reads("Era giorno.", narrator)
        assertEquals(listOf("Era giorno."), engine.texts)
    }

    @Test
    fun `se era in pausa, una pagina nuova non la fa ripartire`() = runTest {
        val narrator = reads(night)
        finishes()
        narrator.pause()
        reads("Era giorno.", narrator)

        assertEquals(Pace.PAUSED, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)
    }

    @Test
    fun `dice quante lettere mancano`() = runTest {
        val narrator = reads(night)
        reaches("casa")

        assertEquals("casa.".length + "Poi qualcuno bussò.".length, narrator.narration.value.left)
    }

    @Test
    fun `tiene solo le ultime tre pagine, senza perdere il segno`() = runTest {
        val narrator = narrator()
        for (text in listOf("Uno.", "Due.", "Tre.")) reads(text, narrator)
        reaches("Tre")
        reads("Quattro.", narrator)
        narrator.goTo(page = 1, letter = 0)
        runCurrent()
        assertEquals("La prima non c'è più", listOf("Tre.", "Quattro."), engine.texts)

        narrator.previous()
        runCurrent()
        assertEquals(listOf("Due.", "Tre."), engine.texts)

        reads("Cinque.", narrator)
        assertEquals("Quella che si sente resta", "Due.", narrator.narration.value.phrase?.text)
    }

    // ── Gli ordini ──

    @Test
    fun `dopo una pausa riprende dall'ultima virgola`() = runTest {
        val narrator = reads(night)
        reaches("usciva")
        narrator.pause()
        runCurrent()
        assertEquals(emptyList<String>(), engine.texts)
        assertFalse("Lascia la parola agli altri", floor.isTaken)

        narrator.play()
        runCurrent()
        assertEquals("e nessuno usciva di casa.", engine.texts.first())
    }

    @Test
    fun `se la virgola è lontana, riprende dalla parola`() = runTest {
        val narrator = reads("Insomma, ${"parlava e ".repeat(15)}non finiva mai.")
        reaches("finiva")
        narrator.pause()
        narrator.play()
        runCurrent()

        assertEquals("finiva mai.", engine.texts.first())
    }

    @Test
    fun `riprendendo non taglia a metà un numero`() = runTest {
        val narrator = reads("Quel giorno arrivarono 35.000 soldati.")
        reaches("soldati")
        narrator.pause()
        narrator.play()
        runCurrent()

        assertEquals("Quel giorno arrivarono 35.000 soldati.", engine.texts.first())
    }

    @Test
    fun `se sta già leggendo, chiederle di leggere non la interrompe`() = runTest {
        val narrator = reads(night)
        reaches("nessuno")
        narrator.play()
        runCurrent()

        assertEquals("nessuno", narrator.word)
    }

    @Test
    fun `in pausa ci si sposta senza che parli`() = runTest {
        val narrator = reads(night)
        narrator.pause()
        narrator.next()
        runCurrent()

        assertEquals("Pioveva forte, e nessuno usciva di casa.", narrator.narration.value.phrase?.text)
        assertEquals(emptyList<String>(), engine.texts)
    }

    @Test
    fun `indietro torna all'inizio della frase, o a quella prima se era appena cominciata`() = runTest {
        val narrator = reads(night)
        reaches("casa")
        narrator.previous()
        runCurrent()
        assertEquals("Pioveva forte, e nessuno usciva di casa.", engine.texts.first())

        reaches("forte")
        narrator.previous()
        runCurrent()
        assertEquals("Era notte.", engine.texts.first())
    }

    @Test
    fun `toccando una parola legge da lì, anche se era in pausa`() = runTest {
        val narrator = reads(night)
        val day = "Era giorno, e non pioveva più."
        reads(day, narrator)
        narrator.pause()
        narrator.goTo(page = 2, letter = day.indexOf("veva"))
        runCurrent()

        assertEquals(listOf("pioveva più."), engine.texts)
    }

    @Test
    fun `saltata la pagina, quella dopo si sente subito`() = runTest {
        val narrator = reads(night)
        narrator.clear()
        reads("Era giorno.", narrator)
        assertEquals(listOf("Era giorno."), engine.texts)

        narrator.pause()
        narrator.clear()
        reads("Era sera.", narrator)
        assertEquals("Anche se era in pausa", listOf("Era sera."), engine.texts)
    }

    @Test
    fun `saltando a una pagina che deve ancora arrivare, la aspetta`() = runTest {
        val narrator = reads(night)
        narrator.pause()
        narrator.skipTo(page = 2)
        runCurrent()
        assertEquals(Pace.DONE, narrator.pace)

        reads("Era giorno. Pioveva ancora.", narrator)
        assertEquals("Anche se era in pausa", "Era giorno.", engine.texts.first())

        narrator.skipTo(page = 1)
        runCurrent()
        assertEquals("E se c'è già ci va subito", "Era notte.", engine.texts.first())
    }

    @Test
    fun `gli avvisi rimasti indietro dopo un salto non contano più`() = runTest {
        val narrator = reads(night)
        reaches("qualcuno")
        narrator.goTo(page = 1, letter = night.indexOf("bussò"))
        // Il motore non sa ancora del salto, e finisce la frase.
        engine.says("bussò")
        engine.finishesOne()
        runCurrent()

        assertEquals(listOf("bussò."), engine.texts)
        assertNull(narrator.word)
    }

    // ── La voce ──

    @Test
    fun `velocità e tono nuovi si sentono subito, dalla stessa parola`() = runTest {
        val narrator = reads(night)
        reaches("nessuno")
        narrator.change(Tone(rate = 2f, pitch = 0.5f))
        runCurrent()

        val order = engine.queue.first()
        assertEquals("nessuno usciva di casa.", order.text)
        assertEquals(2f, order.rate)
        assertEquals(0.5f, order.pitch)
    }

    @Test
    fun `legge con la voce scelta, e se non c'è più con la migliore`() = runTest {
        val narrator = narrator()
        narrator.change(Tone(voices = mapOf("it" to "marco")))
        reads(night, narrator)
        assertEquals("marco", engine.queue.first().voice?.name)

        voices -= Voice("marco", "it")
        narrator.pause()
        narrator.wake()
        narrator.play()
        runCurrent()
        assertEquals("chiara", engine.queue.first().voice?.name)
    }

    @Test
    fun `senza una voce per quella lingua tace, e parte appena si installa`() = runTest {
        val narrator = reads("Il pleut.", language = "fr")
        assertEquals(Pace.MUTE, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)

        voices += Voice("zoé", "fr")
        narrator.wake()
        runCurrent()
        assertEquals(listOf("Il pleut."), engine.texts)
    }

    @Test
    fun `arrivata a una lingua senza voce lascia la parola agli altri`() = runTest {
        val narrator = reads(night)
        reads("Il pleut.", narrator, language = "fr")
        finishes()

        assertEquals(Pace.MUTE, narrator.pace)
        assertFalse(floor.isTaken)
    }

    // ── Gli altri suoni ──

    @Test
    fun `mentre suona una notifica aspetta, e poi riprende da sola`() = runTest {
        val narrator = reads(night)
        reaches("usciva")
        floor.cue(Cue.WAIT)
        runCurrent()
        assertEquals(Pace.HELD, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)

        floor.cue(Cue.GO)
        runCurrent()
        assertEquals("e nessuno usciva di casa.", engine.texts.first())
    }

    @Test
    fun `mentre aspetta, se glielo si chiede riparte subito`() = runTest {
        val narrator = reads(night)
        floor.cue(Cue.WAIT)
        narrator.play()
        runCurrent()

        assertEquals("Era notte.", engine.texts.first())
    }

    @Test
    fun `se parte un video, o si staccano le cuffie, si ferma finché non glielo si chiede`() = runTest {
        val narrator = reads(night)
        reaches("usciva")
        floor.cue(Cue.STOP)
        runCurrent()
        assertEquals(Pace.PAUSED, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)
        assertFalse(floor.isTaken)

        narrator.play()
        runCurrent()
        assertEquals("e nessuno usciva di casa.", engine.texts.first())
    }

    @Test
    fun `durante una telefonata non comincia, e non dà consigli`() = runTest {
        floor.isFree = false
        val narrator = reads(night)
        narrator.say("Volta pagina", "it")
        runCurrent()
        assertEquals(Pace.PAUSED, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)

        floor.isFree = true
        narrator.play()
        runCurrent()
        assertEquals("Era notte.", engine.texts.first())
    }

    @Test
    fun `chiederle di leggere durante una telefonata non la fa parlare sopra`() = runTest {
        val narrator = reads(night)
        floor.isFree = false
        floor.cue(Cue.WAIT)
        narrator.play()
        runCurrent()

        assertEquals(Pace.PAUSED, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)
    }

    // ── Il motore ──

    @Test
    fun `la prima pagina può arrivare mentre il motore si sta aprendo`() = runTest {
        slowness = 3_000
        val narrator = reads(night)
        assertEquals("Non dice che manca la voce", Pace.SPEAKING, narrator.pace)

        advanceTimeBy(4_000)
        assertEquals("Era notte.", engine.texts.first())
    }

    @Test
    fun `una frase che il motore non riesce a dire si salta`() = runTest {
        val narrator = reads(night)
        engine.failsOne()
        runCurrent()
        finishes()

        assertEquals(Pace.DONE, narrator.pace)
    }

    @Test
    fun `se il motore non riesce a dirne nessuna, si ferma, e poi ricomincia dalla prima`() = runTest {
        val narrator = reads(night + " " + night)
        repeat(3) {
            engine.failsOne()
            runCurrent()
        }

        assertEquals(Pace.PAUSED, narrator.pace)
        assertEquals(emptyList<String>(), engine.texts)

        narrator.play()
        runCurrent()
        assertEquals("Era notte.", engine.texts.first())
    }

    @Test
    fun `se un'altra app svuota la coda del motore, riprende la stessa frase`() = runTest {
        reads(night)
        reaches("usciva")
        engine.isSilenced()
        runCurrent()

        assertEquals(listOf("e nessuno usciva di casa.", "Poi qualcuno bussò."), engine.texts)
    }

    @Test
    fun `ogni volta che il motore muore ne apre un altro, e continua dalla stessa parola`() = runTest {
        reads(night)
        for (word in listOf("nessuno", "casa")) {
            reaches(word)
            engine.isSpeaking = false
            advanceTimeBy(10_000)
        }

        assertEquals(3, engines.size)
        assertEquals("casa.", engine.texts.first())
    }

    @Test
    fun `se il motore si è chiuso ne apre un altro, e lo aspetta anche se è lento`() = runTest {
        val narrator = reads(night)
        reaches("casa")
        engine.isBroken = true
        // La voce se ne accorge da sola dopo sei secondi. Chi ascolta fa prima, e torna all'inizio della frase.
        advanceTimeBy(4_000)
        slowness = 3_000
        narrator.previous()
        advanceTimeBy(4_000)

        assertEquals(Pace.SPEAKING, narrator.pace)
        assertEquals("Pioveva forte, e nessuno usciva di casa.", engine.texts.first())
    }

    @Test
    fun `se non parla neanche il secondo motore si ferma`() = runTest {
        val narrator = reads(night)
        repeat(2) {
            engine.isSpeaking = false
            advanceTimeBy(10_000)
        }

        assertEquals(2, engines.size)
        assertEquals(Pace.PAUSED, narrator.pace)
    }

    @Test
    fun `una frase lunga non si interrompe, anche se il motore non dice le parole`() = runTest {
        reads(night)
        engine.starts()
        advanceTimeBy(60_000)

        assertEquals(1, engines.size)
    }

    @Test
    fun `se nessuno volta pagina, dopo tre minuti chiude il motore, e per quella dopo lo riapre`() = runTest {
        val narrator = reads(night)
        finishes()
        narrator.say("Volta pagina", "it")
        runCurrent()
        finishes()

        advanceTimeBy(170_000)
        assertFalse(engine.isClosed)
        advanceTimeBy(11_000)
        assertTrue(engine.isClosed)

        reads("Era giorno.", narrator)
        assertFalse(engine.isClosed)
        assertEquals(listOf("Era giorno."), engine.texts)
    }

    @Test
    fun `tornare nell'app non interrompe la lettura, e neanche un consiglio`() = runTest {
        val narrator = reads(night)
        narrator.wake()
        finishes()
        narrator.say("Volta pagina", "it")
        narrator.wake()
        runCurrent()

        assertEquals("Il motore è ancora quello", 1, engines.size)
    }

    @Test
    fun `se sul telefono non c'è un motore vocale, non continua a cercarlo`() = runTest {
        var tries = 0
        val narrator = Narrator(backgroundScope, floor) {
            // Senza quest'attesa, se lo cercasse per sempre non finirebbe neanche la prova.
            delay(100)
            tries++
            null
        }
        reads(night, narrator)
        advanceTimeBy(1_000)

        assertEquals(1, tries)
        assertEquals(Pace.MUTE, narrator.pace)
    }

    @Test
    fun `sa quale motore ha aperto, anche dopo che si è chiuso`() = runTest {
        val narrator = narrator()
        narrator.wake()
        runCurrent()
        assertEquals("google", narrator.engineName)

        advanceTimeBy(200_000)
        assertTrue(engine.isClosed)
        assertEquals("google", narrator.engineName)

        name = "rhvoice"
        narrator.wake()
        runCurrent()
        assertEquals("Nelle impostazioni di Android l'hanno cambiato", "rhvoice", narrator.engineName)
    }

    // ── I consigli e le prove della voce ──

    @Test
    fun `un consiglio si sente solo se non sta leggendo`() = runTest {
        val narrator = reads(night)
        narrator.say("Volta pagina", "it")
        runCurrent()
        assertFalse("Volta pagina" in engine.texts)

        finishes()
        narrator.say("Volta pagina", "it")
        runCurrent()
        assertEquals(listOf("Volta pagina"), engine.texts)

        finishes()
        assertFalse("Poi lascia la parola agli altri", floor.isTaken)
    }

    @Test
    fun `una pagina che arriva durante un consiglio si sente subito dopo`() = runTest {
        val narrator = narrator()
        narrator.say("Volta pagina", "it")
        runCurrent()
        reads("Era giorno.", narrator)
        assertEquals(listOf("Volta pagina", "Era giorno."), engine.texts)

        goesOn()
        assertTrue("La fine del consiglio non le toglie la parola", floor.isTaken)
    }

    @Test
    fun `se il motore si è chiuso, il consiglio lo dice quello nuovo`() = runTest {
        val narrator = reads(night)
        finishes()
        engine.isBroken = true
        narrator.say("Volta pagina", "it")
        runCurrent()

        assertEquals(listOf("Volta pagina"), engine.texts)
    }

    @Test
    fun `in pausa si possono provare le voci, e poi riprende da dov'era`() = runTest {
        val narrator = reads(night)
        reaches("usciva")
        narrator.pause()
        repeat(2) { narrator.say("Ciao, leggo io", "it") }
        runCurrent()
        assertEquals("Una prova scaccia l'altra", listOf("Ciao, leggo io"), engine.texts)

        narrator.play()
        runCurrent()
        assertEquals("e nessuno usciva di casa.", engine.texts.first())
    }

    @Test
    fun `provando una voce si sente quella appena scelta`() = runTest {
        val narrator = reads(night)
        finishes()
        narrator.say("Ciao, leggo io", "it")
        // Nell'app la scelta passa prima dalle impostazioni, e arriva un attimo dopo.
        narrator.change(Tone(voices = mapOf("it" to "marco")))
        runCurrent()

        assertEquals(listOf("marco"), engine.queue.map { it.voice?.name })
    }

    @Test
    fun `una voce si può provare anche se per la lingua della pagina non ce n'è una`() = runTest {
        val narrator = reads("Il pleut.", language = "fr")
        narrator.say("Ciao, leggo io", "it")
        narrator.change(Tone(voices = mapOf("it" to "marco")))
        runCurrent()

        assertEquals(listOf("Ciao, leggo io"), engine.texts)
    }
}
