package com.giuliohome.voltapagina.speech

import android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED
import android.speech.tts.Voice as AndroidVoice
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** L'altra metà della promessa sulla privacy: una voce che parla in rete manderebbe il testo del libro a un server. */
class VoicesTest {

    @Test
    fun `parlano solo le voci che sono già sul telefono e non usano internet`() {
        val all = setOf(FakeVoice("rete", needsNetwork = true), FakeVoice("telefono"), FakeVoice("da scaricare", KEY_FEATURE_NOT_INSTALLED))
        // Nemmeno se è quella scelta in Android.
        assertEquals(listOf("telefono"), usableVoices(all, chosen = "rete", Locale.ITALY).keys.map { it.name })
    }

    @Test
    fun `riconosce il motore di Google dalle voci, anche se Android dice che è quello di Samsung`() {
        val google = setOf(FakeVoice("es-ES-language", KEY_FEATURE_NOT_INSTALLED), FakeVoice("es-es-x-eea-local", KEY_FEATURE_NOT_INSTALLED))
        assertEquals(GOOGLE_ENGINE, engineOf(google, claimed = "com.samsung.SMT"))
        // Fino ad Android 14 il motore di Samsung lo possono usare tutti.
        assertEquals("com.samsung.SMT", engineOf(setOf(FakeVoice("es-ES-SMTf00")), claimed = "com.samsung.SMT"))
    }

    /** Sul PC le classi di Android sono vuote: le risposte le dà questa. */
    private class FakeVoice(private val called: String, private vararg val extras: String, private val needsNetwork: Boolean = false) :
        AndroidVoice(called, Locale.ITALY, QUALITY_HIGH, LATENCY_NORMAL, needsNetwork, extras.toSet()) {

        override fun getName() = called

        override fun getLocale(): Locale = Locale.ITALY

        override fun isNetworkConnectionRequired() = needsNetwork

        override fun getFeatures() = extras.toSet()
    }
}
