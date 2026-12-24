package com.giuliohome.voltapagina

import com.giuliohome.voltapagina.data.SettingsStore
import com.giuliohome.voltapagina.eye.Camera
import com.giuliohome.voltapagina.eye.Frame
import com.giuliohome.voltapagina.eye.Glance
import com.giuliohome.voltapagina.eye.Sight
import com.giuliohome.voltapagina.eye.Watcher
import com.giuliohome.voltapagina.eye.printOf
import com.giuliohome.voltapagina.page.Framing
import com.giuliohome.voltapagina.page.Page
import com.giuliohome.voltapagina.page.PageBuilder
import com.giuliohome.voltapagina.page.contain
import com.giuliohome.voltapagina.page.languageOf
import com.giuliohome.voltapagina.page.shareMissing
import com.giuliohome.voltapagina.speech.Narrator
import com.giuliohome.voltapagina.speech.Pace
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Che cosa fa l'occhio. */
sealed interface Gaze {
    /** È chiuso: c'è ancora da leggere, o l'app non è sullo schermo. */
    data object Closed : Gaze

    /** Cerca una pagina nuova. [hint] è quello che può fare chi tiene il telefono. */
    data class Looking(val hint: Hint) : Gaze

    /** L'ha trovata, e la fotografa. */
    data object Catching : Gaze

    /** Non ha trovato niente per un pezzo, e si è chiuso per non consumare la batteria. */
    data object Asleep : Gaze
}

enum class Hint {
    /** Non si vede una pagina. */
    AIM,

    /** Si vede, ma mossa. */
    HOLD,

    /** Ne esce un pezzo dalla foto. */
    FARTHER,

    /** Le lettere sono troppo piccole. */
    CLOSER,

    /** C'è troppo buio. */
    LIGHT,

    /** Questa è già stata letta. */
    TURN,
}

/**
 * Chi legge il libro: cerca una pagina, la fa sentire, e quando sta per finire cerca quella dopo. Se la trova in tempo la
 * voce non si ferma nemmeno.
 *
 * Tutto quello che cambia sta in [scope], che fa una cosa alla volta. I lavori lunghi, guardare e leggere, vanno in [work].
 */
class Reader(
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher,
    private val camera: Camera,
    private val narrator: Narrator,
    private val store: SettingsStore,
    /** La lingua dell'app: vale finché una pagina non dice la sua. */
    private val home: () -> String,
    /** Suona il campanello di fine pagina. */
    private val ring: () -> Unit,
    /** Dice un consiglio a voce. */
    private val advise: (Hint) -> Unit,
    private val now: () -> Long,
    private val openSight: suspend () -> Sight,
) {
    private val currentGaze = MutableStateFlow<Gaze>(Gaze.Closed)
    val gaze: StateFlow<Gaze> = currentGaze.asStateFlow()

    private val currentLeaves = MutableStateFlow<List<Leaf>>(emptyList())

    /** Le ultime pagine lette, dalla più vecchia: si può tornare indietro. */
    val leaves: StateFlow<List<Leaf>> = currentLeaves.asStateFlow()

    /** Le ultime pagine viste: servono a riconoscerle se sono ancora lì. */
    private val seen = LinkedHashMap<Int, Page>()
    private var lastId = 0
    private var usualLanguage: String? = null

    /** Sta leggendo la pagina trovata. Va avanti anche se intanto la voce è in pausa. */
    private var taking: Job? = null

    /** Le pagine fino a questa sono state saltate. L'occhio finisce di leggerle lo stesso, in silenzio: così poi le riconosce. */
    private var skipped = 0

    private val isAllowed = MutableStateFlow(false)
    private val isAsleep = MutableStateFlow(false)

    /** Cambia quando bisogna ricominciare a guardare da capo. */
    private val round = MutableStateFlow(0)

    init {
        scope.launch {
            // Si guarda solo quando la voce sta per finire. In pausa non serve: chi ascolta è da un'altra parte.
            val isTime = narrator.narration.map { it.pace == Pace.DONE || it.pace == Pace.SPEAKING && it.left <= NEARLY_DONE }
            combine(isAllowed, isAsleep, isTime, round) { allowed, asleep, isTime, round -> round.takeIf { allowed && !asleep && isTime } }
                .distinctUntilChanged()
                .collectLatest { round ->
                    currentGaze.value = if (isAsleep.value) Gaze.Asleep else Gaze.Closed
                    if (round != null) follow()
                }
        }
        // Dopo un po' che non c'è più niente da leggere l'occhio si addormenta. Se la voce riparte, anche dalle cuffie, si sveglia.
        scope.launch { narrator.narration.collect { if (it.pace == Pace.SPEAKING) wake() } }
        scope.launch { followLanguage() }
        scope.launch { ringAtTheEnd() }
        scope.launch { adviseWhenStuck() }
    }

    // ── Gli ordini ──

    /** Se si può usare la fotocamera: c'è il permesso, e la schermata è quella giusta. */
    fun allow(isAllowed: Boolean) {
        this.isAllowed.value = isAllowed
        if (isAllowed) isAsleep.value = false
    }

    /** Riapre l'occhio che si era addormentato. */
    fun wake() {
        isAsleep.value = false
    }

    /** Lascia perdere quello che resta di questa pagina. Se quella dopo l'ha già trovata passa a quella, se no la cerca. */
    fun skipPage() = inTurn {
        val heard = narrator.narration.value.phrase?.page ?: lastId
        val next = currentLeaves.value.find { it.id > heard }
        if (next != null) return@inTurn narrator.skipTo(next.id)
        skipped = heard
        startOver()
    }

    /** Di nuovo l'ultima pagina, dall'inizio. */
    fun readAgain() = inTurn {
        isAsleep.value = false
        val last = currentLeaves.value.lastOrNull { it.page.sentences.isNotEmpty() }
        if (last != null) return@inTurn narrator.skipTo(last.id)
        // Il testo non c'è più: bisogna rileggerlo dal libro.
        taking?.cancel()
        seen.clear()
        startOver()
    }

    private fun startOver() {
        currentLeaves.value = emptyList()
        narrator.clear()
        isAsleep.value = false
        round.value++
    }

    private fun inTurn(order: () -> Unit) {
        scope.launch { order() }
    }

    // ── Il giro ──

    private suspend fun follow() {
        while (true) {
            taking?.join()
            val found = withTimeoutOrNull(BORED) { look() }
            if (found == null) {
                isAsleep.value = true
                return
            }
            currentGaze.value = Gaze.Closed
            narrator.play()
            taking = scope.launch { take(found) }
        }
    }

    /** Guarda finché non trova una pagina che non ha ancora letto. */
    private suspend fun look(): Glance = coroutineScope {
        // Mentre si aprono le reti la fotocamera è già accesa.
        val opening = scope.async { openSight() }
        val watcher = Watcher()
        // Da quando si vede qualcosa da leggere, ma non bene o non tutto.
        var doubtfulSince: Long? = null
        var isTurning = false
        currentGaze.value = Gaze.Looking(if (seen.isEmpty()) Hint.AIM else Hint.TURN)
        camera.frames.mapNotNull { frame ->
            if (!watcher.isTime(frame.photo, now())) return@mapNotNull null
            val sight = opening.await()
            // Davanti a una pagina già letta si è mosso qualcosa: quasi sempre è stata voltata, e intanto si fotografa.
            val early = if (isTurning) async { camera.shoot() } else null
            val glance = sight.lookAt(frame)
            var hint = judge(sight, glance)
            val isPage = glance.layout.rows.isNotEmpty() && hint != Hint.TURN
            val since = doubtfulSince ?: now()
            doubtfulSince = since.takeIf { isPage }
            val waited = now() - since
            // Dopo un po' ci si accontenta: magari di più non si può fare.
            if (hint == null || isPage && waited >= if (hint == Hint.FARTHER) PATIENCE_IF_CUT else PATIENCE) {
                val shot = photograph(sight, early, acceptsCut = waited >= PATIENCE_IF_CUT)
                if (shot.glance != null) return@mapNotNull shot.glance
                hint = shot.hint
                if (hint != Hint.FARTHER) doubtfulSince = now()
            }
            early?.cancel()
            currentGaze.value = Gaze.Looking(hint)
            isTurning = hint == Hint.TURN
            watcher.looked(now(), isEnough = isTurning)
            null
        }.first()
    }

    /** Che cosa non va in quello che si vede. Null se va tutto bene. */
    private suspend fun judge(sight: Sight, glance: Glance): Hint? = when {
        glance.layout.framing == Framing.EMPTY -> if (glance.isDark) Hint.LIGHT else Hint.AIM
        sight.knows(glance) -> Hint.TURN
        glance.layout.framing == Framing.CUT -> Hint.FARTHER
        // Le lettere piccole si leggono meglio nella foto grande.
        !glance.isClear && glance.letterHeight > SMALL -> if (glance.isDark) Hint.LIGHT else Hint.HOLD
        glance.layout.framing == Framing.SPARSE -> Hint.HOLD
        else -> null
    }

    /** Vero se è una pagina già letta. Se è nuova di solito bastano poche righe a capirlo, ma prima di dire di no si guardano tutte. */
    private suspend fun Sight.knows(glance: Glance): Boolean {
        val pages = seen.values.toList()
        if (pages.shareMissing(glance.lines.joinToString("")) > 0.3f) return false
        val readings = withContext(work) { glance.layout.rows.flatMap { read(glance.photo, it, usualLanguage ?: home()) } }
        return pages.contain(readings.filter { it.isSure }.map { it.text })
    }

    /** Com'è andata con la foto grande. Se non c'è una pagina nuova [glance] è null, e [hint] dice che cosa si può fare. */
    private class Shot(val glance: Glance?, val hint: Hint)

    /** Fa la foto grande, se non è già in arrivo. Se viene mossa ne fa un'altra, e alla fine tiene la migliore. */
    private suspend fun photograph(sight: Sight, early: Deferred<Frame?>?, acceptsCut: Boolean): Shot {
        currentGaze.value = Gaze.Catching
        var best: Glance? = null
        var hint = Hint.HOLD
        repeat(TRIES) { turn ->
            val frame = early.takeIf { turn == 0 }?.await() ?: camera.shoot() ?: return@repeat
            val glance = sight.lookAt(frame)
            when {
                sight.knows(glance) -> return Shot(null, Hint.TURN)
                glance.layout.framing == Framing.CUT && !acceptsCut -> return Shot(best, Hint.FARTHER)
                glance.isClear -> return Shot(glance, hint)
                glance.layout.framing == Framing.EMPTY -> hint = Hint.AIM
                glance.layout.rows.isEmpty() -> hint = Hint.FARTHER
                glance.clarity >= READABLE -> if (glance.clarity > (best?.clarity ?: 0f)) best = glance
                glance.isDark -> hint = Hint.LIGHT
                glance.letterHeight < SMALL -> hint = Hint.CLOSER
                else -> hint = Hint.HOLD
            }
        }
        return Shot(best, hint)
    }

    private suspend fun Sight.lookAt(frame: Frame): Glance = withContext(work) { glance(frame) }

    /** Legge la pagina, una riga alla volta. La voce comincia appena c'è una frase intera. */
    private suspend fun take(glance: Glance) = coroutineScope {
        val sight = openSight()
        val settings = store.read()
        val language = settings.language ?: languageOf(glance.lines.joinToString(" ")) ?: usualLanguage ?: home()
        usualLanguage = language
        val id = ++lastId
        val builder = PageBuilder(language, settings.readsNotes, seen.values.toList(), glance.letterWidth, glance.layout.framing == Framing.CUT)
        val print = async(work) { printOf(glance.photo, glance.layout.rows.flatMap { it.strokes }) }
        var handed = 0
        suspend fun show(page: Page) {
            // Intanto possono averne scelta un'altra.
            val leaf = Leaf(id, page, glance.layout, print.await(), store.read().language ?: language, glance.turn)
            seen[id] = page
            seen.keys.take(maxOf(0, seen.size - KEPT)).forEach(seen::remove)
            if (id <= skipped) return
            // Con pagine di poche parole ne arrivano altre tre mentre si sente ancora questa: non si butta.
            val heard = narrator.narration.value.phrase?.page ?: id
            currentLeaves.value = (currentLeaves.value.filter { it.id != id } + leaf).filter { it.id >= minOf(heard, id - KEPT + 1) }
            narrator.add((handed..<page.sentences.size).map(leaf::phrase))
            handed = page.sentences.size
        }
        for (row in glance.layout.rows) {
            builder.add(row, withContext(work) { sight.read(glance.photo, row, language) })
            show(builder.page(isComplete = false))
        }
        show(builder.page(isComplete = true))
    }

    /** Una lingua scelta nelle impostazioni vale subito, anche per le pagine già lette: l'app può averla riconosciuta male. */
    private suspend fun followLanguage() = store.settings.filterNotNull().map { it.language }.distinctUntilChanged().collect { language ->
        if (language == null) return@collect
        currentLeaves.value = currentLeaves.value.map { it.copy(language = language) }
        narrator.speak(language)
    }

    // ── Quando la pagina è finita ──

    /** Il campanello dice di voltare pagina. Se quella dopo è già pronta non serve. */
    private suspend fun ringAtTheEnd() {
        var before = Pace.DONE
        narrator.narration.map { it.pace }.distinctUntilChanged().collect { pace ->
            val isOver = before == Pace.SPEAKING && pace == Pace.DONE && currentLeaves.value.isNotEmpty() && taking?.isActive != true
            if (isOver) ring()
            before = pace
        }
    }

    /** Se da un po' non trova la pagina e la voce tace, il consiglio lo dice anche a voce. Uno stesso consiglio una volta sola. */
    private suspend fun adviseWhenStuck() = coroutineScope {
        val said = HashSet<Hint>()
        launch { narrator.narration.collect { if (it.pace == Pace.SPEAKING) said.clear() } }
        var stuckSince: Long? = null
        // Mentre fotografa vale ancora il consiglio di prima.
        combine(currentGaze.filter { it != Gaze.Catching }, narrator.narration) { gaze, narration ->
            (gaze as? Gaze.Looking)?.hint?.takeIf { narration.pace == Pace.DONE }
        }.distinctUntilChanged().collectLatest { hint ->
            val since = stuckSince ?: now()
            stuckSince = since.takeIf { hint != null }
            if (hint == null) return@collectLatest
            // Quello che si vede può cambiare di continuo: vale il consiglio che resta.
            delay(maxOf(since + STUCK - now(), STEADY))
            if (store.read().givesHints && said.add(hint)) advise(hint)
        }
    }

    private companion object {
        /** Con così poche lettere da leggere, più o meno mezzo minuto, si comincia a guardare se la pagina è cambiata. */
        const val NEARLY_DONE = 350
        const val BORED = 180_000L
        const val STUCK = 6_000L
        const val STEADY = 1_500L
        const val PATIENCE = 2_500L

        /** Leggere una pagina tagliata vuol dire saltarne dei pezzi: prima ci vuole il tempo di sentire il consiglio e di spostarsi. */
        const val PATIENCE_IF_CUT = 8_000L
        const val TRIES = 3
        const val KEPT = 3

        /** Sotto non si capisce che cosa c'è scritto: meglio non leggere che leggere male. */
        const val READABLE = 0.75f

        /** Lettere così basse, in punti della foto, si leggono male. */
        const val SMALL = 9f
    }
}
