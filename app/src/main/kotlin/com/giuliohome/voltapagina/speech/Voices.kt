package com.giuliohome.voltapagina.speech

import android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED
import android.speech.tts.Voice as AndroidVoice
import java.util.Locale
import java.util.MissingResourceException

/**
 * Le voci che sono già sul telefono e parlano senza internet: con le altre il testo del libro uscirebbe dal telefono. Per
 * ogni lingua la prima è la migliore. [chosen] è il nome di quella scelta in Android.
 */
internal fun usableVoices(all: Set<AndroidVoice>, chosen: String?, home: Locale): Map<Voice, AndroidVoice> {
    val offline = all.filter { !it.isNetworkConnectionRequired && KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
    return offline.groupBy { languageOf(it.locale) }.flatMap { (language, voices) ->
        // Il motore di Google elenca anche un nome che vuol dire «quella scelta in Android»: è un doppione.
        val real = voices.filterNot { it.name.endsWith("-language") }.ifEmpty { voices }
        real.sortedWith(compareBy({ it.name != chosen }, { it.locale.country != home.countryFor(language) }, { -it.quality }, { it.name }))
            .map { Voice(it.name, language) to it }
    }.toMap()
}

/** Se il telefono è di un paese dove si parla quella lingua, la voce di lì. Se no, quella del paese che le dà il nome. */
private fun Locale.countryFor(spoken: String): String = country.takeIf { language == spoken && it.isNotEmpty() } ?: Homes[spoken].orEmpty()

private val Homes = mapOf("it" to "IT", "en" to "US", "fr" to "FR", "de" to "DE", "es" to "ES", "pt" to "PT")

/** «it» e «ita» sono la stessa lingua, e i motori usano l'una o l'altra. */
private fun languageOf(locale: Locale): String =
    if (locale.language.length == 2) locale.language else ShortNames[locale.language] ?: locale.language

private val ShortNames: Map<String, String> by lazy {
    Locale.getISOLanguages().associateBy { language ->
        try {
            Locale.forLanguageTag(language).isO3Language
        } catch (_: MissingResourceException) {
            language
        }
    }
}
