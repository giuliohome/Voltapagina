package com.giuliohome.voltapagina.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.MATCH_SYSTEM_ONLY
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import com.giuliohome.voltapagina.R
import java.util.Locale
import kotlinx.coroutines.delay

// ── Le porte verso le altre app ─────────────────────────────────────────

/** Un telefono può non avere quella giusta: allora si prova la successiva. */
private fun Context.openFirst(vararg intents: Intent) {
    for (intent in intents) {
        try {
            return startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Avanti con la prossima.
        } catch (_: SecurityException) {
            // Qualche produttore la chiude alle altre app.
        }
    }
}

fun Context.openLink(address: String) = openFirst(Intent(Intent.ACTION_VIEW, address.toUri()))

/** Dove si scaricano le voci del motore che usa l'app. Se non ha una pagina sua, quella di Android. */
fun Context.installVoice() =
    openFirst(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(speechEngine), Intent("com.android.settings.TTS_SETTINGS"))

/** Quello scelto in Android. Se nessuno ha mai scelto, il primo di quelli già sul telefono: fa così anche [TextToSpeech]. */
private val Context.speechEngine: String?
    get() = Settings.Secure.getString(contentResolver, Settings.Secure.TTS_DEFAULT_SYNTH)
        ?: packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), MATCH_SYSTEM_ONLY).firstOrNull()?.serviceInfo?.packageName

/** La pagina di questa app nelle impostazioni di Android: lì si ridà un permesso negato. */
fun Context.openOwnSettings() = openFirst(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))

val Context.canUseCamera: Boolean get() = checkSelfPermission(Manifest.permission.CAMERA) == PERMISSION_GRANTED

/** La lingua in cui l'app è scritta: su un telefono in francese è l'inglese. */
@Composable
fun appLocale(): Locale = Locale.forLanguageTag(stringResource(R.string.ui_language))

// ── Lo schermo ──────────────────────────────────────────────────────────

/** L'ora e i tasti di Android sono scuri o chiari secondo quello che hanno sotto. Cambiano quando il colore è a metà strada. */
@Composable
fun SystemBars(top: Color, bottom: Color) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    LaunchedEffect(top, bottom) {
        delay(200)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = top.luminance() > 0.4f
            isAppearanceLightNavigationBars = bottom.luminance() > 0.4f
        }
    }
}

/** Come è girato lo schermo. Passando da un lato a quello opposto Android non ridisegna niente: bisogna chiederlo. */
@Composable
fun rememberScreenRotation(): Int {
    val view = LocalView.current
    var rotation by remember { mutableIntStateOf(view.display?.rotation ?: 0) }
    DisposableEffect(view) {
        val displays = view.context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                rotation = view.display?.rotation ?: rotation
            }
        }
        displays.registerDisplayListener(listener, null)
        onDispose { displays.unregisterDisplayListener(listener) }
    }
    return rotation
}
