package com.giuliohome.voltapagina

import android.app.Application
import android.os.SystemClock
import com.giuliohome.voltapagina.data.JsonFile
import com.giuliohome.voltapagina.data.Settings
import com.giuliohome.voltapagina.data.SettingsStore
import com.giuliohome.voltapagina.eye.PhoneCamera
import com.giuliohome.voltapagina.eye.openEye
import com.giuliohome.voltapagina.speech.Chime
import com.giuliohome.voltapagina.speech.Headset
import com.giuliohome.voltapagina.speech.Narrator
import com.giuliohome.voltapagina.speech.PhoneEngine
import com.giuliohome.voltapagina.speech.PhoneFloor
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Monta gli oggetti che vivono quanto l'app. */
class VoltapaginaApp : Application() {

    /** Fa una cosa alla volta, e mai nel thread dello schermo: le cose restano in fila, e lo schermo non aspetta nessuno. */
    private val behind = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    val store by lazy { SettingsStore(JsonFile(File(noBackupFilesDir, "settings.json"), Settings.serializer()), behind) }

    val camera by lazy { PhoneCamera(this) }

    val narrator by lazy { Narrator(behind, PhoneFloor(this)) { PhoneEngine.open(this, it) } }

    val headset by lazy { Headset(this, narrator) }

    /** Quella del telefono: si crede che i libri siano in questa, finché non se ne vede uno. */
    val language: String get() = resources.configuration.locales[0].language

    val reader by lazy {
        val chime = Chime(this)
        val eye by lazy { openEye(this) }
        Reader(
            behind,
            Dispatchers.Default,
            camera,
            narrator,
            store,
            home = { language },
            ring = chime::ring,
            advise = { narrator.say(getString(if (camera.isWorking.value) it.spoken else R.string.say_no_camera), getString(R.string.ui_language)) },
            now = SystemClock::elapsedRealtime,
            openSight = { withContext(Dispatchers.IO) { eye } },
        )
    }

    override fun onCreate() {
        super.onCreate()
        behind.launch {
            store.settings.filterNotNull().map { it.tone }.distinctUntilChanged().collect(narrator::change)
        }
    }
}

private val Hint.spoken: Int
    get() = when (this) {
        Hint.AIM -> R.string.say_aim
        Hint.HOLD -> R.string.say_hold
        Hint.FARTHER -> R.string.say_farther
        Hint.CLOSER -> R.string.say_closer
        Hint.LIGHT -> R.string.say_light
        Hint.TURN -> R.string.say_turn
    }
