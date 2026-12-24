package com.giuliohome.voltapagina

import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.Q
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.giuliohome.voltapagina.speech.Pace
import com.giuliohome.voltapagina.ui.VoltapaginaScreen
import com.giuliohome.voltapagina.ui.VoltapaginaTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: BookViewModel by viewModels { BookViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { viewModel.settings.value == null }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Sotto i tre tasti continua la schermata.
        if (SDK_INT >= Q) window.isNavigationBarContrastEnforced = false
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.headset.listen() }
        }
        setContent {
            VoltapaginaTheme { VoltapaginaScreen(viewModel) }
        }
    }

    /** Non si vede più: la voce si ferma qui, e riprende quando glielo si chiede. */
    override fun onStop() {
        super.onStop()
        // Se manca una voce non c'è niente da fermare: di solito si sta andando a installarla, e al ritorno deve partire.
        if (!isChangingConfigurations && viewModel.narration.value.pace != Pace.MUTE) viewModel.pause()
    }
}
