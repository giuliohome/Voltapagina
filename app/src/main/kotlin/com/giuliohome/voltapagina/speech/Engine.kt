package com.giuliohome.voltapagina.speech

/** Una voce che parla senza internet. */
data class Voice(
    /** Il nome che le dà il motore vocale. */
    val name: String,
    /** In che lingua legge, come «it». */
    val language: String,
)

/** Un motore vocale aperto, ridotto a quello che serve a [Narrator]. */
interface Engine {
    /** L'app che lo contiene, come «com.google.android.tts». */
    val name: String?

    /** Per ogni lingua prima la migliore. Vuota se sul telefono non ce n'è nessuna. */
    val voices: List<Voice>

    val isSpeaking: Boolean

    /** Mette [text] in fondo alla coda. Falso se il motore non risponde più: ne serve uno nuovo. */
    fun speak(id: String, text: String, voice: Voice, rate: Float, pitch: Float): Boolean

    /** Mette in coda un silenzio. */
    fun rest(id: String, millis: Long)

    /** Tace subito e svuota la coda. */
    fun stop()

    fun close()
}

/** Gli avvisi di un motore vocale. Possono arrivare in ritardo, e a volte non arrivano. */
interface EngineListener {
    fun onStart(id: String)

    /** Si sentono adesso le lettere da [start] a [end] escluso. Non tutti i motori lo dicono. */
    fun onWord(id: String, start: Int, end: Int)

    fun onEnd(id: String)

    /** L'hanno fermato, qui o da un'altra app, o non è nemmeno cominciato. */
    fun onStop(id: String)

    /** Non è riuscito a dirlo. */
    fun onFail(id: String)
}

/** L'audio del telefono, che è uno solo: prima di parlare si prende la parola, e poi la si lascia. */
interface Floor {
    /** Falso se adesso non si può parlare. Quello che succede dopo lo dice [onCue]. */
    fun take(onCue: (Cue) -> Unit): Boolean

    fun leave()
}

enum class Cue {
    /** Si può parlare di nuovo. */
    GO,

    /** Per un momento suona un'altra cosa: l'avviso di una notifica, o il navigatore. */
    WAIT,

    /** Ha preso la parola qualcosa che non finisce presto, come un video. O si sono staccate le cuffie. */
    STOP,
}
