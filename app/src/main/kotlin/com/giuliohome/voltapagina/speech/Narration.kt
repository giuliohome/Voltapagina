package com.giuliohome.voltapagina.speech

/** Una frase da dire. */
data class Phrase(
    /** La pagina da cui viene. */
    val page: Int,
    /** Le sue lettere nel testo della pagina. */
    val letters: IntRange,
    /** Come va detta. Lettera per lettera corrisponde a [letters], così si sa dov'è la parola che si sente. */
    val text: String,
    val language: String,
    /** Dopo comincia un capoverso: ci vuole una pausa più lunga. */
    val endsParagraph: Boolean = false,
)

/** A che punto è la lettura. */
data class Narration(
    /** La frase che si sente, o quella da cui si riprende. Null se non c'è niente da dire. */
    val phrase: Phrase? = null,
    /** Le lettere della parola che si sente adesso, nel testo della pagina. */
    val word: IntRange? = null,
    val pace: Pace = Pace.DONE,
    /** Quante lettere mancano alla fine di quello che c'è da dire. */
    val left: Int = 0,
)

enum class Pace {
    /** Ha detto tutto. Se arriva altro ricomincia da sola. */
    DONE,

    SPEAKING,

    /** Ferma, finché non le si chiede di riprendere. */
    PAUSED,

    /** Suona un'altra cosa: riprende da sola quando finisce. */
    HELD,

    /** Sul telefono non c'è una voce per la lingua della prossima frase. */
    MUTE;

    /** Legge, o riprende da sola: il tasto la ferma. */
    val isGoing: Boolean get() = this == SPEAKING || this == HELD
}
