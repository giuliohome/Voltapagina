package com.giuliohome.voltapagina.data

import kotlinx.serialization.Serializable

/** Le scelte di chi usa l'app. È l'unica cosa che l'app salva: delle pagine non resta niente. */
@Serializable
data class Settings(
    val tone: Tone = Tone(),
    /** La lingua dei libri, come «it». Null se la riconosce l'app, pagina per pagina. */
    val language: String? = null,
    /** Se leggere anche le note in fondo alla pagina. */
    val readsNotes: Boolean = false,
    /** Se dire a voce che cosa fare quando non trova una pagina. */
    val givesHints: Boolean = true,
    /** Mentre legge fa vedere il testo in grande, invece della pagina. */
    val showsText: Boolean = false,
)

/** Come parla la voce. */
@Serializable
data class Tone(
    /** La voce scelta per ogni lingua, con il nome che le dà il motore vocale. Dove manca la sceglie l'app. */
    val voices: Map<String, String> = emptyMap(),
    /** 1 è la velocità normale, 2 il doppio. */
    val rate: Float = 1f,
    val pitch: Float = 1f,
)
