package com.giuliohome.voltapagina.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/** Un libro dura a lungo: la musica delle altre app si ferma, non si abbassa soltanto. */
class PhoneFloor(private val context: Context) : Floor {

    private val audio = context.getSystemService(AudioManager::class.java)

    @Volatile
    private var onCue: ((Cue) -> Unit)? = null

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(SpokenAudio)
        // Una voce più bassa sotto a un'altra non si capisce: meglio aspettare che finisca.
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ onCue?.invoke(cueOf(it)) }, Handler(Looper.getMainLooper()))
        .build()

    /** Le cuffie si sono staccate: il resto lo sentirebbero tutti. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            onCue?.invoke(Cue.STOP)
        }
    }

    override fun take(onCue: (Cue) -> Unit): Boolean {
        if (this.onCue == null) {
            // Durante una telefonata Android dice di no.
            if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
            ContextCompat.registerReceiver(
                context,
                unplugged,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        this.onCue = onCue
        return true
    }

    override fun leave() {
        if (onCue == null) return
        onCue = null
        context.unregisterReceiver(unplugged)
        audio.abandonAudioFocusRequest(request)
    }

    private fun cueOf(change: Int) = when (change) {
        AudioManager.AUDIOFOCUS_GAIN -> Cue.GO
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> Cue.WAIT
        else -> Cue.STOP
    }
}
