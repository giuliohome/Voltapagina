package com.giuliohome.voltapagina.speech

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice as AndroidVoice
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Il motore vocale che dà Android: di solito quello scelto nelle impostazioni. Usa solo voci che parlano senza internet: con
 * le altre il testo del libro uscirebbe dal telefono.
 */
class PhoneEngine private constructor(
    private val tts: TextToSpeech,
    all: Set<AndroidVoice>,
    home: Locale,
    listener: EngineListener,
) : Engine {

    override val name: String? = engineOf(all, tts.defaultEngine)

    private val usable: Map<Voice, AndroidVoice> = usableVoices(all, tts.defaultVoice?.name, home)

    override val voices: List<Voice> = usable.keys.toList()

    override val isSpeaking: Boolean get() = tts.isSpeaking

    init {
        tts.setAudioAttributes(SpokenAudio)
        tts.setOnUtteranceProgressListener(Progress(listener))
    }

    override fun speak(id: String, text: String, voice: Voice, rate: Float, pitch: Float): Boolean {
        tts.setSpeechRate(rate)
        tts.setPitch(pitch)
        return tts.setVoice(usable.getValue(voice)) == TextToSpeech.SUCCESS &&
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, id) == TextToSpeech.SUCCESS
    }

    override fun rest(id: String, millis: Long) {
        tts.playSilentUtterance(millis, TextToSpeech.QUEUE_ADD, id)
    }

    override fun stop() {
        tts.stop()
    }

    override fun close() = tts.shutdown()

    /** Arriva dai thread del motore. */
    private class Progress(private val listener: EngineListener) : UtteranceProgressListener() {

        override fun onStart(id: String) = listener.onStart(id)

        override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) = listener.onWord(id, start, end)

        override fun onDone(id: String) = listener.onEnd(id)

        override fun onStop(id: String, interrupted: Boolean) = listener.onStop(id)

        override fun onError(id: String, errorCode: Int) = listener.onFail(id)

        @Deprecated("Lo vuole la classe da cui deriva")
        override fun onError(id: String) = listener.onFail(id)
    }

    companion object {
        /** Null se sul telefono non c'è un motore vocale, o se non risponde. */
        suspend fun open(context: Context, listener: EngineListener): Engine? {
            val answer = CompletableDeferred<Int>()
            // Se non c'è nessun motore la risposta arriva prima ancora che finisca il costruttore.
            val tts = TextToSpeech(context) { answer.complete(it) }
            var isOpen = false
            try {
                isOpen = withTimeoutOrNull(PATIENCE) { answer.await() } == TextToSpeech.SUCCESS
            } finally {
                if (!isOpen) tts.shutdown()
            }
            // Le voci sono null se il motore si è appena chiuso.
            return if (isOpen) PhoneEngine(tts, tts.voices.orEmpty(), context.resources.configuration.locales[0], listener) else null
        }

        private const val PATIENCE = 10_000L
    }
}

/** Con l'uso «contenuti multimediali» la voce segue il volume della musica, e va dove va la musica: cuffie, auto. */
internal val SpokenAudio: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()
