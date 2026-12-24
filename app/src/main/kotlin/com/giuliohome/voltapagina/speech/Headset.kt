package com.giuliohome.voltapagina.speech

import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * I tasti delle cuffie, con il filo e senza.
 *
 * Android li manda all'ultima app che ha suonato qualcosa. La voce però la suona il suo motore, che è un'altra app: per
 * questo, quando comincia a leggere, anche Voltapagina suona un attimo di silenzio.
 */
class Headset(private val context: Context, private val narrator: Narrator) {

    /** Dà retta ai tasti finché non viene annullata. */
    suspend fun listen() {
        val session = MediaSession(context, "Voltapagina")
        session.setCallback(Keys(narrator))
        session.isActive = true
        try {
            narrator.narration.map { it.pace == Pace.SPEAKING }.distinctUntilChanged().collectLatest { isSpeaking ->
                session.setPlaybackState(if (isSpeaking) Playing else Paused)
                if (isSpeaking) hush()
            }
        } finally {
            session.release()
        }
    }

    private suspend fun hush() {
        val track = AudioTrack.Builder()
            .setAudioAttributes(SpokenAudio)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(2 * SAMPLES)
            .build()
        try {
            track.write(ShortArray(SAMPLES), 0, SAMPLES)
            track.play()
            delay(1_000L * SAMPLES / RATE)
        } finally {
            track.release()
        }
    }

    /** Due colpi sull'unico tasto delle cuffie arrivano qui già come «avanti». */
    private class Keys(private val narrator: Narrator) : MediaSession.Callback() {

        override fun onPlay() = narrator.play()

        override fun onPause() = narrator.pause()

        override fun onStop() = narrator.pause()

        override fun onSkipToNext() = narrator.next()

        override fun onSkipToPrevious() = narrator.previous()
    }

    private companion object {
        const val RATE = 44_100
        const val SAMPLES = RATE / 5

        val Playing = stateOf(PlaybackState.STATE_PLAYING, speed = 1f)
        val Paused = stateOf(PlaybackState.STATE_PAUSED, speed = 0f)

        fun stateOf(state: Int, speed: Float): PlaybackState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
            )
            .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, speed)
            .build()
    }
}
