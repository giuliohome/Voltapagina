package com.giuliohome.voltapagina

import com.giuliohome.voltapagina.data.JsonFile
import com.giuliohome.voltapagina.data.Settings
import com.giuliohome.voltapagina.data.SettingsStore
import com.giuliohome.voltapagina.eye.Camera
import com.giuliohome.voltapagina.eye.Frame
import com.giuliohome.voltapagina.eye.Glance
import com.giuliohome.voltapagina.eye.Photo
import com.giuliohome.voltapagina.eye.Reading
import com.giuliohome.voltapagina.eye.Sight
import com.giuliohome.voltapagina.eye.Stroke
import com.giuliohome.voltapagina.page.Framing
import com.giuliohome.voltapagina.page.Layout
import com.giuliohome.voltapagina.page.Row
import com.giuliohome.voltapagina.page.layoutOf
import com.giuliohome.voltapagina.speech.FakeEngine
import com.giuliohome.voltapagina.speech.FakeFloor
import com.giuliohome.voltapagina.speech.Narrator
import com.giuliohome.voltapagina.speech.Pace
import com.giuliohome.voltapagina.speech.Voice
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    // Le pagine del libro. Ogni riga è una frase.

    private val nothing = emptyList<String>()

    /** Corta: c'è così poco da leggere che l'occhio si riapre subito. */
    private val tale = listOf(
        "C'era una volta un pezzo di legno.",
        "Non era un legno di lusso, ma un semplice pezzo da catasta.",
        "Un bel giorno capitò nella bottega di un vecchio falegname.",
        "Tutti lo chiamavano maestro Ciliegia, per via del suo naso.",
    )

    /** Lunga: l'occhio si riapre solo verso la fine. */
    private val lake = listOf(
        "Quel ramo del lago di Como volge a mezzogiorno, tra due catene di monti.",
        "Poi si ristringe, e prende corso e figura di fiume.",
        "La costiera scende appoggiata a due monti contigui.",
        "L'uno è detto di san Martino, l'altro il Resegone.",
        "Per un buon pezzo la costa sale con un pendio lento e continuo.",
        "Poi si rompe in poggi e in valloncelli, in erte e in ispianate.",
        "Il lembo estremo è quasi tutto ghiaia e ciottoloni.",
        "Il resto è campi e vigne, sparse di terre, di ville, di casali.",
    )

    private val alice = listOf(
        "Alice was beginning to get very tired of sitting by her sister on the bank.",
        "Once or twice she had peeped into the book her sister was reading.",
        "But it had no pictures or conversations in it.",
    )

    /** Non si capisce in che lingua è. */
    private val names = listOf(
        "Renzo Tramaglino, Lucia Mondella, Agnese.",
        "Perpetua, don Abbondio, don Rodrigo.",
    )

    // ── Pagina dopo pagina ──

    @Test
    fun `la voce comincia dalla prima frase, mentre l'occhio sta ancora leggendo le altre`() = story {
        begins(lake)
        assertEquals(lake.take(1), voice.texts)
        assertFalse(leaves.single().page.isComplete)

        waits(5)
        assertEquals(lake, listen())
    }

    @Test
    fun `mentre legge la fotocamera è spenta, e si riaccende quando manca poco`() = story {
        reads(lake)
        assertFalse(camera.isOn)

        says(lake.size - 1)
        assertTrue(camera.isOn)
    }

    @Test
    fun `la stessa pagina non la rilegge, e dice di voltarla`() = story {
        reads(tale)
        // Il telefono si è spostato: adesso un pezzo è fuori.
        sees(view(tale, Framing.CUT))
        waits(1)
        assertEquals(Gaze.Looking(Hint.TURN), gaze)

        waits(60)
        assertEquals(1, leaves.size)
    }

    @Test
    fun `se capisce solo dalla foto grande che è la stessa pagina, non la rilegge`() = story {
        reads(tale)
        // Da lontano le lettere si confondono, e sembrano altre parole.
        sees(view(names, clarity = 0.5f, letterHeight = 6f))
        camera.shots += view(tale)
        waits(3)

        assertEquals(Gaze.Looking(Hint.TURN), gaze)
        assertEquals(1, leaves.size)
    }

    @Test
    fun `una pagina già letta la guarda una volta sola, finché non si muove qualcosa`() = story {
        reads(tale)
        val looks = camera.looks
        waits(60)

        assertEquals(looks, camera.looks)
    }

    @Test
    fun `una pagina di poche parole si sente una volta sola, e dopo dice di voltarla`() = story {
        for (page in listOf(listOf("A mia madre.", "E a Laura."), listOf("Fine."))) {
            sees(view(page, Framing.SPARSE))
            waits(20)

            assertEquals(page, listen())
            assertEquals(Gaze.Looking(Hint.TURN), gaze)
        }
    }

    @Test
    fun `la pagina voltata in tempo si attacca a quella prima, senza campanello`() = story {
        reads(tale)
        reads(lake)

        assertEquals(tale + lake, listen())
        assertEquals("Suona solo dopo la seconda", 1, rings)
    }

    @Test
    fun `quando trova la pagina nuova la voce non si interrompe`() = story {
        reads(tale)
        val speaking = voice.queue.first()
        reads(lake)

        assertSame("La frase che si sente non ricomincia", speaking, voice.queue.first())
    }

    @Test
    fun `se nessuno volta pagina il campanello suona una volta sola, quando la voce tace`() = story {
        reads(tale)
        says(tale.size - 1)
        assertEquals(0, rings)

        listen()
        waits(60)
        assertEquals(1, rings)
    }

    @Test
    fun `se la pagina dopo è già stata trovata la aspetta in silenzio, senza campanello`() = story {
        reads(tale)
        finds(lake)
        listen()
        waits(5)

        assertEquals(0, rings)
        assertEquals(lake, listen())
    }

    // ── Che cosa vede ──

    @Test
    fun `dice che cosa non va in quello che vede`() = story {
        val hints = mapOf(
            view(nothing, light = 30) to Hint.LIGHT,
            view(lake, clarity = 0.5f) to Hint.HOLD,
            view(nothing) to Hint.AIM,
            view(names, Framing.SPARSE) to Hint.HOLD,
            view(lake, Framing.CUT) to Hint.FARTHER,
        )
        for ((view, hint) in hints) {
            sees(view)
            waits(1)
            assertEquals(Gaze.Looking(hint), gaze)
        }
    }

    @Test
    fun `se al buio la pagina si intravede, chiede più luce e non di stare fermi`() = story {
        sees(view(lake, clarity = 0.5f, light = 30))
        waits(1)
        assertEquals(Gaze.Looking(Hint.LIGHT), gaze)

        waits(9)
        assertEquals("Lo dice anche a voce", listOf(Hint.LIGHT), advice)
    }

    @Test
    fun `da lontano prova con la foto grande, e se non basta dice di avvicinarsi`() = story {
        sees(view(lake, clarity = 0.5f, letterHeight = 6f))
        waits(3)
        assertEquals(Gaze.Looking(Hint.CLOSER), gaze)

        camera.shots += view(lake)
        waits(5)
        assertEquals(lake, listen())
    }

    @Test
    fun `se la pagina resta tagliata prima lo dice, poi legge quello che c'è`() = story {
        sees(view(lake, Framing.CUT))
        waits(7)
        assertEquals(listOf(Hint.FARTHER), advice)
        assertEquals(emptyList<Leaf>(), leaves)

        waits(5)
        assertEquals(lake, listen())
    }

    @Test
    fun `se la pagina esce solo dalla foto grande, aspetta che ci stia tutta`() = story {
        camera.shots += view(lake, Framing.CUT)
        reads(lake)

        assertEquals(Framing.WHOLE, leaves.single().layout.framing)
    }

    @Test
    fun `se non si vede mai bene, perché il libro è vecchio o c'è poca luce, dopo un po' legge lo stesso`() = story {
        for (view in listOf(view(lake, clarity = 0.8f), view(tale, clarity = 0.8f, light = 30))) {
            sees(view)
            waits(7)

            assertEquals(view.lines, listen())
        }
    }

    @Test
    fun `una foto mossa si rifà, e la prima che viene bene basta`() = story {
        val shots = listOf(0.8f, 1f, 1f).map { view(tale, clarity = it) }
        camera.shots += shots
        reads(tale)

        assertSame(shots[1].layout, leaves.single().layout)
        assertEquals(1, camera.shots.size)
    }

    @Test
    fun `dopo tre foto mosse tiene la migliore`() = story {
        val shots = listOf(0.76f, 0.8f, 0.78f, 1f).map { view(tale, clarity = it) }
        camera.shots += shots
        reads(tale)

        assertSame(shots[1].layout, leaves.single().layout)
        assertEquals("La quarta non la fa", 1, camera.shots.size)
    }

    @Test
    fun `quello che non si capisce non lo legge`() = story {
        sees(view(tale, clarity = 0.7f))
        waits(60)

        assertEquals(emptyList<Leaf>(), leaves)
    }

    // ── I consigli a voce ──

    @Test
    fun `dopo sei secondi il consiglio lo dice anche a voce, una volta sola`() = story {
        sees(nothing)
        waits(5)
        assertEquals(emptyList<Hint>(), advice)

        waits(2)
        assertEquals(listOf(Hint.AIM), advice)

        waits(60)
        assertEquals(listOf(Hint.AIM), advice)
    }

    @Test
    fun `un consiglio diverso lo dice, uno già detto no`() = story {
        for (light in listOf(200, 30, 200)) {
            sees(view(nothing, light = light))
            waits(10)
        }

        assertEquals(listOf(Hint.AIM, Hint.LIGHT), advice)
    }

    @Test
    fun `il consiglio si sente anche se intanto continua a provare con le foto`() = story {
        sees(view(lake, clarity = 0.5f, letterHeight = 6f))
        waits(60)

        assertEquals(listOf(Hint.CLOSER), advice)
    }

    @Test
    fun `se la mano trema e quello che non va cambia di continuo, i consigli arrivano lo stesso`() = story {
        repeat(5) {
            for (view in listOf(view(nothing), view(lake, clarity = 0.5f))) {
                sees(view)
                waits(2)
            }
        }

        assertEquals(setOf(Hint.AIM, Hint.HOLD), advice.toSet())
    }

    @Test
    fun `dopo un'altra pagina lo stesso consiglio si sente di nuovo`() = story {
        for (page in listOf(tale, lake)) {
            reads(page)
            listen()
            waits(10)
        }

        assertEquals(listOf(Hint.TURN, Hint.TURN), advice)
    }

    @Test
    fun `mentre la voce legge non dà consigli`() = story {
        reads(tale)
        waits(60)

        assertEquals(Gaze.Looking(Hint.TURN), gaze)
        assertEquals(emptyList<Hint>(), advice)
    }

    @Test
    fun `se i consigli a voce sono spenti tace`() = story(Settings(givesHints = false)) {
        sees(nothing)
        waits(60)

        assertEquals(emptyList<Hint>(), advice)
    }

    // ── Quando l'occhio si chiude ──

    @Test
    fun `dopo tre minuti senza trovare niente si addormenta, finché non lo si sveglia`() = story {
        sees(nothing)
        waits(170)
        assertTrue(camera.isOn)

        waits(20)
        assertEquals(Gaze.Asleep, gaze)
        assertFalse(camera.isOn)

        reader.wake()
        waits(1)
        assertTrue(camera.isOn)
    }

    @Test
    fun `se dormiva, tornando nella schermata si sveglia`() = story {
        sees(nothing)
        waits(200)
        reader.allow(false)
        reader.allow(true)
        waits(1)

        assertTrue(camera.isOn)
    }

    @Test
    fun `se dormiva, tornando indietro con le cuffie si sveglia`() = story {
        reads(tale)
        listen()
        waits(200)
        assertEquals(Gaze.Asleep, gaze)

        narrator.previous()
        reads(lake)
        assertEquals(tale.takeLast(1) + lake, listen())
    }

    @Test
    fun `uscendo dalla schermata l'occhio si chiude, ma la voce arriva in fondo alla pagina`() = story {
        begins(lake)
        reader.allow(false)
        waits(5)

        assertEquals(lake, listen())
        assertFalse(camera.isOn)
    }

    @Test
    fun `in pausa finisce di leggere la pagina, ma non ne cerca un'altra`() = story {
        begins(tale)
        narrator.pause()
        waits(5)
        assertTrue(leaves.single().page.isComplete)
        assertFalse(camera.isOn)

        narrator.play()
        waits(1)
        assertTrue(camera.isOn)
    }

    // ── Gli ordini ──

    @Test
    fun `una pausa a pagina finita non vale per quella dopo`() = story {
        reads(tale)
        listen()
        narrator.pause()
        reads(lake)

        assertEquals(lake, listen())
    }

    @Test
    fun `una pausa mentre trova la pagina dopo resta una pausa`() = story {
        reads(tale)
        finds(lake)
        narrator.pause()
        waits(5)

        assertEquals(Pace.PAUSED, narrator.narration.value.pace)
    }

    @Test
    fun `saltando la pagina butta il resto e ne cerca un'altra, senza campanello`() = story {
        reads(lake)
        reader.skipPage()
        waits(1)
        assertEquals(nothing, voice.texts)
        assertEquals(Gaze.Looking(Hint.TURN), gaze)
        assertEquals(0, rings)

        reads(tale)
        assertEquals(tale, listen())
    }

    @Test
    fun `una pagina saltata non torna, nemmeno se l'occhio non l'aveva letta tutta`() = story {
        begins(lake)
        reader.skipPage()
        waits(5)

        assertEquals(nothing, listen())
    }

    @Test
    fun `saltando la pagina, se quella dopo è già davanti si sente quella`() = story {
        reads(tale)
        reads(alice)
        reader.skipPage()
        waits(5)

        assertEquals(alice, listen())
    }

    @Test
    fun `saltando la pagina mentre trova quella dopo, si sente quella`() = story {
        reads(tale)
        finds(lake)
        reader.skipPage()
        waits(5)

        assertEquals(lake, listen())
    }

    @Test
    fun `rilegge l'ultima pagina dall'inizio`() = story {
        reads(tale)
        reads(lake)
        listen()
        reader.readAgain()
        waits(1)

        assertEquals(lake, listen())
    }

    @Test
    fun `una pagina saltata la può rileggere dal libro`() = story {
        reads(lake)
        reader.skipPage()
        waits(1)
        reader.readAgain()
        waits(5)

        assertEquals(lake, listen())
    }

    @Test
    fun `mentre rilegge l'occhio è chiuso, e non si addormenta`() = story {
        reads(lake)
        listen()
        reader.readAgain()
        waits(200)

        assertEquals(Gaze.Closed, gaze)
    }

    @Test
    fun `se l'occhio dormiva, rileggendo la pagina si sveglia`() = story {
        reads(tale)
        listen()
        waits(200)
        assertEquals(Gaze.Asleep, gaze)

        reader.readAgain()
        waits(1)
        assertEquals(Gaze.Looking(Hint.TURN), gaze)
    }

    // ── Le pagine ──

    @Test
    fun `di due pagine affiancate, se una l'ha già letta si sente solo l'altra`() = story {
        reads(tale)
        reads(tale, lake)

        assertEquals(tale + lake, listen())
    }

    @Test
    fun `di due pagine affiancate, quella già letta non si risente nemmeno se è un dialogo`() = story {
        val talk = tale.flatMap { listOf(it, "– Sì.") }
        reads(talk)
        listen()
        reads(talk, lake)

        assertEquals(lake, listen())
    }

    @Test
    fun `la pagina accanto si sente anche se è corta, come la fine di un capitolo`() = story {
        reads(lake)
        listen()
        reads(lake, names)

        assertEquals(names, listen())
    }

    @Test
    fun `di una filastrocca legge ogni pagina, anche se cambia una riga sola`() = story {
        val refrain = listOf("che picchiò il cane,", "che morse il gatto,", "che si mangiò il capretto", "che per due soldi mio padre comprò.")
        val before = listOf("Venne il bastone,") + refrain
        val after = listOf("Venne l'acqua,", "che spense il fuoco,", "che bruciò il bastone,") + refrain
        for (page in listOf(before, after)) {
            reads(page)
            assertEquals(page.joinToString(" "), listen().single())
        }
    }

    @Test
    fun `riconosce la lingua di ogni pagina, e nel dubbio tiene quella di prima`() = story(home = "fr") {
        val towns = listOf("Pescarenico, Lecco, Monza, Bergamo.", "Milano, Gorgonzola, Venezia.")
        val languages = listOf(names, alice, towns).map { page ->
            reads(page)
            language.also { listen() }
        }

        assertEquals("All'inizio vale quella dell'app", listOf("fr", "en", "en"), languages)
    }

    @Test
    fun `una lingua scelta nelle impostazioni vale per ogni pagina`() = story(Settings(language = "fr")) {
        reads(tale)

        assertEquals("fr", language)
    }

    @Test
    fun `scegliendo una lingua cambia subito anche la pagina che si sente, e il resto se l'occhio la sta ancora leggendo`() = story(home = "fr") {
        begins(names)
        assertEquals("fr", language)

        store.change { copy(language = "it") }
        waits(5)
        assertEquals("it", leaves.single().language)
        assertEquals(listOf("it", "it"), voice.queue.map { it.voice?.language })
    }

    @Test
    fun `tiene le ultime tre pagine`() = story {
        for (page in listOf(tale, lake, alice, names)) {
            reads(page)
            listen()
        }

        assertEquals(listOf(lake, alice, names).map { it.joinToString(" ") }, leaves.map { it.page.text })
    }

    @Test
    fun `la pagina che si sente resta sullo schermo, anche se intanto ne arrivano altre tre`() = story {
        val book = listOf(
            listOf("C'era una volta un gatto nero.", "Viveva sul tetto di una chiesa."),
            listOf("Una mattina trovò una barca.", "Ci salì sopra e partì per il mare."),
            listOf("Il mare era tutto azzurro.", "I pesci lo salutavano contenti."),
            listOf("Sull'isola trovò una bambina.", "Insieme mangiarono il gelato."),
        )
        for (page in book) reads(page)

        assertEquals(1, (sceneOf(leaves, narrator.narration.value) as? Scene.Paper)?.leaf?.id)
    }

    @Test
    fun `tornando a una pagina di molto prima la rilegge`() = story {
        for (page in listOf(tale, lake, alice, names)) {
            reads(page)
            listen()
        }
        reads(tale)

        assertEquals(tale, listen())
    }

    @Test
    fun `le note in fondo si sentono solo se lo si chiede nelle impostazioni`() = story {
        val note = "1 Così comincia il romanzo."
        val heard = listOf(tale to false, lake to true).map { (page, readsNotes) ->
            store.change { copy(readsNotes = readsNotes) }
            sees(view(page + note, notes = 1))
            waits(5)
            listen()
        }

        assertEquals(listOf(tale, lake + note), heard)
    }

    // ── Il telefono e il libro ──

    private fun story(settings: Settings = Settings(), home: String = "it", tell: suspend Phone.() -> Unit) = runTest {
        val phone = Phone(this, home)
        phone.store.change { settings }
        phone.narrator.wake()
        phone.reader.allow(true)
        phone.tell()
    }

    private var scenes = 0

    /**
     * Quello che si vede inquadrando [page], e accanto [beside]. Se non si dice altro si legge bene: con [clarity] sotto 0.85
     * è un po' mosso, e sotto 0.75 non si capisce più. Le ultime [notes] righe sono più piccole.
     */
    private fun view(
        page: List<String>,
        framing: Framing = if (page.isEmpty()) Framing.EMPTY else Framing.WHOLE,
        clarity: Float = 1f,
        letterHeight: Float = 20f,
        light: Int = 200,
        notes: Int = 0,
        beside: List<String> = emptyList(),
    ): Glance {
        scenes++
        // Strisce ogni volta diverse: così l'occhio si accorge che davanti è cambiato qualcosa.
        val photo = Photo(32, 24, ByteArray(32 * 24) { (if (it / scenes % 2 == 0) light + 20 else light - 20).toByte() })
        val strokes = listOf(page, beside).flatMapIndexed { side, lines ->
            lines.indices.map {
                // Prima delle note c'è un po' di spazio.
                val isNote = it >= lines.size - notes
                Stroke(100f + 1000 * side, 900f + 1000 * side, if (isNote) 0.8f * letterHeight else letterHeight, doubleArrayOf(letterHeight * (if (isNote) 3.0 * it + 1.5 else 3.0 * it)))
            }
        }
        return Glance(photo, Layout(framing, layoutOf(strokes, photoWidth = 2000, photoHeight = 1000).rows), page + beside, clarity)
    }

    /** Un telefono sopra un libro. Che cosa inquadra, quanto tempo passa e quando la voce parla lo decide la prova. */
    private inner class Phone(private val scope: TestScope, home: String) {

        val camera = FakeCamera()
        val advice = mutableListOf<Hint>()
        var rings = 0

        private val engines = mutableListOf<FakeEngine>()
        val voice get() = engines.last()
        val language get() = voice.queue.first().voice?.language
        val narrator = Narrator(scope.backgroundScope, FakeFloor()) { listener ->
            FakeEngine(listOf("it", "en", "fr").map { Voice(it, it) }, listener).also { engines += it }
        }

        val store = SettingsStore(
            JsonFile(File(folder.root, "settings.json"), Settings.serializer(), StandardTestDispatcher(scope.testScheduler)),
            scope.backgroundScope,
        )

        /** Un decimo di secondo per ogni sguardo e per ogni riga da leggere. */
        private val work = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                scope.backgroundScope.launch {
                    delay(100)
                    block.run()
                }
            }
        }

        val reader = Reader(
            scope.backgroundScope,
            work,
            camera,
            narrator,
            store,
            home = { home },
            ring = { rings++ },
            advise = { advice += it },
            now = { scope.testScheduler.currentTime },
            openSight = { camera },
        )
        val gaze get() = reader.gaze.value
        val leaves get() = reader.leaves.value

        fun waits(seconds: Int) {
            scope.advanceTimeBy(seconds * 1000L)
            scope.runCurrent()
        }

        fun sees(view: Glance) {
            camera.view = view
        }

        fun sees(page: List<String>) = sees(view(page))

        /** Inquadra [page], e accanto [beside], e aspetta che sia letta. Cinque secondi bastano, se l'occhio è aperto. */
        fun reads(page: List<String>, beside: List<String> = emptyList()) {
            sees(view(page, beside = beside))
            waits(5)
        }

        /** Inquadra [page] e si ferma appena l'occhio l'ha trovata: non ne ha ancora letto niente. */
        suspend fun finds(page: List<String>) {
            sees(page)
            withTimeout(5_000) { reader.gaze.first { it == Gaze.Closed } }
            scope.runCurrent()
        }

        /** Inquadra [page] e si ferma appena la voce comincia: l'occhio ha letto solo le prime righe. */
        suspend fun begins(page: List<String>) {
            sees(page)
            withTimeout(5_000) { narrator.narration.first { it.phrase != null } }
            scope.runCurrent()
        }

        /** La voce dice [sentences] frasi, e comincia quella dopo. */
        fun says(sentences: Int) {
            repeat(sentences) {
                voice.finishesOne()
                scope.runCurrent()
            }
            voice.starts()
            scope.runCurrent()
        }

        /** Le frasi che si sentono da qui al silenzio. */
        fun listen(): List<String> = buildList {
            while (voice.queue.isNotEmpty()) {
                voice.queue.first().text?.let(::add)
                voice.finishesOne()
                scope.runCurrent()
            }
        }
    }
}

/** Una fotocamera e un occhio finti: che cosa c'è davanti, e quanto se ne capisce, lo decide la prova. */
private class FakeCamera : Camera, Sight {

    lateinit var view: Glance

    /** Le prossime foto grandi. Quando finiscono, vengono come quello che ha davanti. */
    val shots = ArrayDeque<Glance>()

    var isOn = false

    /** Quante volte l'occhio ha guardato. */
    var looks = 0

    private val glances = HashMap<Photo, Glance>()

    override val frames = flow {
        isOn = true
        try {
            while (true) {
                emit(frameOf(view))
                delay(100)
            }
        } finally {
            isOn = false
        }
    }

    override suspend fun shoot(): Frame {
        delay(500)
        return frameOf(shots.removeFirstOrNull() ?: view)
    }

    private fun frameOf(view: Glance) = Frame(view.photo).also { glances[view.photo] = view }

    override fun glance(frame: Frame) = glances.getValue(frame.photo).also { looks++ }

    override fun read(photo: Photo, row: Row, language: String): List<Reading> {
        val view = glances.getValue(photo)
        val text = view.lines[view.layout.rows.indexOf(row)]
        return listOf(Reading(text, FloatArray(text.length + 1), trust = 1f))
    }
}
