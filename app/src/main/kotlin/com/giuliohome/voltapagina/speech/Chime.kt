package com.giuliohome.voltapagina.speech

import android.content.Context
import android.media.SoundPool
import com.giuliohome.voltapagina.R

/** Il campanello di fine pagina: vuol dire «volta pagina», e si capisce senza guardare. */
class Chime(context: Context) {

    // Lo stesso volume e la stessa strada della voce: se si sente lei, si sente anche lui.
    private val sounds = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(SpokenAudio).build()
    private val bell = sounds.load(context, R.raw.chime, 1)

    fun ring() {
        sounds.play(bell, 1f, 1f, 1, 0, 1f)
    }
}
