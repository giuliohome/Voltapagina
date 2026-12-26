package com.giuliohome.voltapagina.speech

import com.giuliohome.voltapagina.data.Tone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * La voce che legge. Ha un nastro di frasi, che si allunga mentre le pagine vengono lette, e un segno che dice dov'è
 * arrivata: può fermarsi, riprendere, tornare indietro, saltare a una parola.
 *
 * Gli ordini arrivano dallo schermo e gli avvisi dai thread del motore. Passano tutti da [scope], che fa una cosa alla volta:
 * così vanno in fila e lo schermo non aspetta mai il motore.
 */
class Narrator(
    private val scope: CoroutineScope,
    private val floor: Floor,
    private val openEngine: suspend (EngineListener) -> Engine?,
) {
    private val tape = ArrayList<Reel>()
    private var lastId = 0

    /** Il posto sul nastro della frase che si sente. Alla fine è uguale alla lunghezza del nastro. */
    private var at = 0

    /** Da che lettera è cominciata. Non è la prima se si è ripreso da metà. */
    private var from = 0

    /** La parola che si sente, contando le lettere dall'inizio della frase. */
    private var word: IntRange? = null

    /** Fin dove il motore ha già in mano le frasi. Ne ha sempre una in più: fra l'una e l'altra non ci sono buchi. */
    private var handed = 0

    /** Cambia ogni volta che si ricomincia da un altro punto: gli avvisi rimasti indietro non valgono più. */
    private var round = 0

    private var isPlaying = true
    private var isHeld = false
    private var tone = Tone()

    private var engine: Engine? = null
    private var opening: Job? = null
    private var resting: Job? = null
    private var watching: Job? = null

    /** Il motore non rispondeva più e se n'è aperto un altro. Se non parla neanche quello, ci si ferma. */
    private var isSecondTry = false

    /** Quante frasi di fila il motore non è riuscito a dire. */
    private var failures = 0

    /** Una frase che non sta sul nastro: un consiglio, o la prova della voce. */
    private var aside: Aside? = null

    private val current = MutableStateFlow(Narration())
    val narration: StateFlow<Narration> = current.asStateFlow()

    private val known = MutableStateFlow<List<Voice>?>(null)

    /** Le voci che si possono usare. Null finché il motore non ha risposto. */
    val voices: StateFlow<List<Voice>?> = known.asStateFlow()

    /** L'ultimo motore che si è aperto: una voce che manca va scaricata lì. Null se sul telefono non ce n'è uno che risponda. */
    @Volatile
    var engineName: String? = null
        private set

    private class Reel(val id: Int, val phrase: Phrase)

    private class Aside(val id: String, val text: String, val language: String)

    // ── Gli ordini ──

    /**
     * Apre il motore prima che serva: per sapere che voci ci sono, e per non far aspettare. Se era già aperto e tace lo
     * riapre: nelle impostazioni di Android possono averlo cambiato, o aver installato una voce.
     */
    fun wake() = inTurn {
        if (current.value.pace != Pace.SPEAKING && aside == null) close()
        if (engine == null) open()
    }

    /** Mette [phrases] in fondo al nastro. Se la voce aveva già finito, ricomincia da qui. */
    fun add(phrases: List<Phrase>) = inTurn {
        phrases.mapTo(tape) { Reel(++lastId, it) }
        trim()
        hand()
        show()
    }

    /** Butta il nastro. Quello che verrà aggiunto dopo si sente subito. */
    fun clear() = inTurn {
        tape.clear()
        aside = null
        speakUp()
        goOnFrom(0)
    }

    /** Se sta già leggendo non cambia niente: la frase che si sente non si interrompe. */
    fun play() = inTurn {
        if (isPlaying && !isHeld) return@inTurn
        speakUp()
        goOnFrom(at, from)
    }

    fun pause() = inTurn {
        val offset = breath()
        isPlaying = false
        isHeld = false
        aside = null
        goOnFrom(at, offset)
    }

    /** Alla frase dopo. */
    fun next() = inTurn { if (at < tape.size) goOnFrom(at + 1) }

    /** All'inizio della frase. Se era appena cominciata, a quella prima. */
    fun previous() = inTurn {
        val reached = word?.first ?: from
        goOnFrom(if (at < tape.size && reached > JUST_BEGUN) at else maxOf(at - 1, 0))
    }

    /** Alla prima frase della pagina [page]. Se non è ancora sul nastro la aspetta. */
    fun skipTo(page: Int) = inTurn {
        speakUp()
        val first = tape.indexOfFirst { it.phrase.page >= page }
        goOnFrom(if (first < 0) tape.size else first)
    }

    /** Dalla parola della pagina [page] che comprende la lettera [letter]. */
    fun goTo(page: Int, letter: Int) = inTurn {
        val index = tape.indexOfFirst { it.phrase.page == page && letter <= it.phrase.letters.last }
        if (index >= 0) {
            val phrase = tape[index].phrase
            val offset = (letter - phrase.letters.first).coerceAtLeast(0)
            speakUp()
            goOnFrom(index, phrase.text.lastIndexOf(' ', offset) + 1)
        }
    }

    /** Una velocità o una voce nuova si sentono subito, dalla parola a cui si era. */
    fun change(tone: Tone) = inTurn {
        if (tone != this.tone) {
            this.tone = tone
            if (current.value.pace == Pace.SPEAKING) goOnFrom(at, word?.first ?: from)
            // La prova di una voce può arrivare un attimo prima della scelta: si ridice con quella giusta.
            else aside?.let { interject(it.text, it.language) }
        }
    }

    /** Tutto quello che c'è sul nastro è in [language]. Se la frase che si sente era presa per un'altra, si cambia subito voce. */
    fun speak(language: String) = inTurn {
        val wasWrong = tape.drop(at).any { it.phrase.language != language }
        tape.replaceAll { Reel(it.id, it.phrase.copy(language = language)) }
        if (wasWrong) goOnFrom(at, word?.first ?: from)
    }

    /** Dice [text] fuori dal nastro, se la voce non sta già leggendo. */
    fun say(text: String, language: String) = inTurn { if (current.value.pace != Pace.SPEAKING) interject(text, language) }

    private fun inTurn(order: () -> Unit) {
        scope.launch { order() }
    }

    // ── Il nastro ──

    /** Da adesso può parlare. Se la parola l'aveva presa un altro la richiede: durante una telefonata Android dice di no. */
    private fun speakUp() {
        if (isHeld) floor.leave()
        isHeld = false
        isPlaying = true
    }

    /** Tace, e continua dalla frase [index], lettera [offset]. Se è in pausa resta lì senza parlare. */
    private fun goOnFrom(index: Int, offset: Int = 0) {
        engine?.stop()
        round++
        at = index.coerceIn(0, tape.size)
        from = offset
        word = null
        handed = at
        hand()
        show()
        if (current.value.pace != Pace.SPEAKING) quiet()
    }

    /** Dà al motore la frase da dire adesso e quella dopo. */
    private fun hand() {
        if (!isPlaying || isHeld || at == tape.size) return
        val engine = engine ?: return open()
        while (handed < tape.size && handed <= at + 1) {
            val reel = tape[handed]
            val voice = voiceFor(reel.phrase.language) ?: return
            if (!floor.take(::onCue)) {
                isPlaying = false
                return
            }
            val text = reel.phrase.text.substring(if (handed == at) from.coerceIn(0, reel.phrase.text.length) else 0)
            if (!engine.speak("$round.${reel.id}", text, voice, tone.rate, tone.pitch)) return revive()
            if (reel.phrase.endsParagraph) engine.rest(SILENCE_ID, PARAGRAPH)
            handed++
            aside = null
            watch()
        }
    }

    private fun voiceFor(language: String): Voice? {
        val native = known.value.orEmpty().filter { it.language == language }
        return native.find { it.name == tone.voices[language] } ?: native.firstOrNull()
    }

    private fun show() {
        val phrase = tape.getOrNull(at)?.phrase
        val start = phrase?.letters?.first ?: 0
        val reached = word?.first ?: from
        current.value = Narration(
            phrase,
            word?.let { start + it.first..start + it.last },
            pace = when {
                phrase == null -> Pace.DONE
                !isPlaying -> Pace.PAUSED
                isHeld -> Pace.HELD
                known.value != null && voiceFor(phrase.language) == null -> Pace.MUTE
                else -> Pace.SPEAKING
            },
            left = tape.drop(at).sumOf { it.phrase.text.length } - reached,
        )
    }

    /** Si può tornare indietro di qualche pagina. Quelle prima non servono più. */
    private fun trim() {
        val pages = tape.map { it.phrase.page }.distinct().takeLast(KEPT_PAGES)
        val old = tape.indices.takeWhile { it < at && tape[it].phrase.page !in pages }.size
        if (old == 0) return
        tape.subList(0, old).clear()
        at -= old
        handed -= old
    }

    /** Da dove riprendere: dall'ultima virgola prima della parola che si sentiva. Se è troppo lontana, da quella parola. */
    private fun breath(): Int {
        val text = tape.getOrNull(at)?.phrase?.text ?: return 0
        val reached = word?.first ?: return from
        // In «35.000» il punto non è una pausa.
        val stop = (reached - 1 downTo 0).firstOrNull { text[it] in BREATHS && !text[it + 1].isDigit() } ?: -1
        return if (reached - stop > TOO_FAR) reached else (stop + 1..reached).first { it == reached || text[it].isLetterOrDigit() }
    }

    // ── Fuori dal nastro ──

    /** Se ne stava già dicendo una, la nuova la scaccia. */
    private fun interject(text: String, language: String) {
        if (aside != null) engine?.stop()
        aside = Aside("aside ${++lastId}", text, language)
        sayAside()
    }

    private fun sayAside() {
        val aside = aside ?: return
        val engine = engine ?: return open()
        val voice = voiceFor(aside.language)
        when {
            voice == null || !floor.take(::onCue) -> this.aside = null
            engine.speak(aside.id, aside.text, voice, tone.rate, tone.pitch) -> watch()
            else -> revive()
        }
    }

    // ── Gli altri suoni ──

    private fun onCue(cue: Cue) = inTurn {
        when (cue) {
            Cue.GO -> if (isHeld) {
                isHeld = false
                goOnFrom(at, from)
            }
            Cue.WAIT -> if (isPlaying && at < tape.size) {
                val offset = breath()
                isHeld = true
                goOnFrom(at, offset)
            }
            Cue.STOP -> {
                val offset = breath()
                isPlaying = isPlaying && at == tape.size
                isHeld = false
                aside = null
                goOnFrom(at, offset)
            }
        }
    }

    // ── Il motore ──

    private fun open() {
        if (opening?.isActive == true) return
        opening = scope.launch {
            val opened = openEngine(ears)
            opening = null
            engine = opened
            engineName = opened?.name
            known.value = opened?.voices.orEmpty()
            quiet()
            // Se un motore non c'è, insistere non serve: lo cerca di nuovo [wake].
            if (opened == null) aside = null else hand()
            sayAside()
            show()
        }
    }

    private fun close() {
        watching?.cancel()
        engine?.close()
        engine = null
    }

    /** Un motore che si è chiuso da solo non si riprende: se ne apre un altro, e si continua da dove si era. */
    private fun revive() {
        close()
        if (isSecondTry) return giveUp()
        isSecondTry = true
        goOnFrom(at, word?.first ?: from)
        sayAside()
    }

    /** Si ferma. Quando si riprende, ricomincia dalla frase [index]. */
    private fun giveUp(index: Int = at) {
        isSecondTry = false
        failures = 0
        isPlaying = false
        aside = null
        goOnFrom(index, if (index == at) from else 0)
    }

    /** Non ha niente da dire: lascia la parola agli altri. Dopo un po' chiude il motore, che tiene occupata molta memoria. */
    private fun quiet() {
        watching?.cancel()
        // Mentre suona l'altra cosa resta in fila per riavere la parola.
        if (!isHeld) floor.leave()
        resting?.cancel()
        resting = scope.launch {
            delay(IDLE)
            if (current.value.pace != Pace.SPEAKING && aside == null) close()
        }
    }

    /** Se il motore si chiude mentre parla nessuno avvisa: bisogna guardare. */
    private fun watch() {
        resting?.cancel()
        watching?.cancel()
        watching = scope.launch {
            do delay(TOO_QUIET) while (engine?.isSpeaking == true)
            revive()
        }
    }

    private val ears = object : EngineListener {
        override fun onStart(id: String) = heard(id) { index ->
            if (index != at) {
                at = index
                from = 0
            }
            word = null
            hand()
            show()
        }

        override fun onWord(id: String, start: Int, end: Int) = heard(id) { index ->
            if (index == at && start < end) {
                word = from + start..<from + end
                show()
            }
        }

        override fun onEnd(id: String) = ended(id, isFailure = false)

        // Se l'abbiamo fermato noi, [round] è già un altro. Se è stato TalkBack, che per parlare zittisce tutti, si ridice.
        override fun onStop(id: String) {
            heard(id) { goOnFrom(at, breath()) }
            onEnd(id)
        }

        override fun onFail(id: String) = ended(id, isFailure = true)

        private fun ended(id: String, isFailure: Boolean) {
            heard(id) { index ->
                // Una frase che non riesce si salta. Se sono tante di fila è il motore che non va, e si torna alla prima.
                failures = if (isFailure) failures + 1 else 0
                if (failures == TOO_MANY) giveUp(index - TOO_MANY + 1)
                // Se il motore ha già quella dopo, la comincia da solo.
                else if (index + 1 == handed) goOnFrom(handed)
            }
            inTurn {
                if (aside?.id == id) {
                    aside = null
                    quiet()
                }
            }
        }
    }

    private fun heard(id: String, react: (Int) -> Unit) = inTurn {
        val index = tape.indexOfFirst { "$round.${it.id}" == id }
        if (index >= 0) {
            isSecondTry = false
            watch()
            react(index)
        }
    }

    private companion object {
        const val SILENCE_ID = "silence"

        /** Fra un capoverso e l'altro, in millisecondi. */
        const val PARAGRAPH = 350L
        const val IDLE = 180_000L
        const val TOO_QUIET = 6_000L
        const val TOO_MANY = 3

        const val KEPT_PAGES = 3

        /** Entro queste lettere la frase è appena cominciata. */
        const val JUST_BEGUN = 24
        const val TOO_FAR = 120
        const val BREATHS = ",;:.!?…()"
    }
}
