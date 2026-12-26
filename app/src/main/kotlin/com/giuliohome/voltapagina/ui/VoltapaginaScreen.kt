package com.giuliohome.voltapagina.ui

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.giuliohome.voltapagina.BookViewModel
import com.giuliohome.voltapagina.Gaze
import com.giuliohome.voltapagina.Place
import com.giuliohome.voltapagina.R
import com.giuliohome.voltapagina.Scene
import com.giuliohome.voltapagina.data.Settings
import com.giuliohome.voltapagina.speech.Pace
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class Sheet { LANGUAGE, PRIVACY, ABOUT }

/** L'app: il libro, e le impostazioni che gli scorrono sopra. Prima di tutto però ci vuole la fotocamera. */
@Composable
fun VoltapaginaScreen(viewModel: BookViewModel) {
    val settings = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    val activity = LocalActivity.current
    var canLook by remember { mutableStateOf(context.canUseCamera) }
    var isDenied by rememberSaveable { mutableStateOf(false) }
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { isGranted ->
        canLook = isGranted
        // La prima volta può essere solo un tocco fuori dalla domanda: Android non dice se l'ha vietato qualcuno.
        isDenied = hasAsked && !isGranted && activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
        hasAsked = true
    }
    LifecycleResumeEffect(Unit) {
        // Si può cambiare idea anche nelle impostazioni di Android.
        canLook = context.canUseCamera
        onPauseOrDispose {}
    }
    if (!canLook) return WelcomeScreen(isDenied, onAllow = { ask.launch(Manifest.permission.CAMERA) }, onOpenSettings = context::openOwnSettings)

    val place = viewModel.place
    LifecycleStartEffect(viewModel, place) {
        viewModel.allow(place == Place.BOOK)
        onStopOrDispose { viewModel.allow(false) }
    }
    val rotation = rememberScreenRotation()
    LaunchedEffect(rotation) { viewModel.camera.turnTo(rotation) }
    KeepVoiceAwake(viewModel)

    val paperActions = remember(viewModel, context) {
        PaperActions(
            viewModel::playOrPause,
            viewModel::previous,
            viewModel::next,
            viewModel::readFrom,
            viewModel::skipPage,
            switchText = { viewModel.change { copy(showsText = !showsText) } },
            installVoice = { context.installVoice(viewModel.engineName) },
        )
    }
    val gaze by viewModel.gaze.collectAsStateWithLifecycle()
    val narration by viewModel.narration.collectAsStateWithLifecycle()
    val isBusy = gaze is Gaze.Looking || gaze == Gaze.Catching || narration.pace == Pace.SPEAKING
    Box(if (isBusy) Modifier.keepScreenOn() else Modifier) {
        BookScreen(viewModel, settings, paperActions)
        SettingsPanel(viewModel, settings)
    }
    Bars(viewModel, isCovered = place == Place.SETTINGS)
}

/** Apre il motore vocale prima che serva. Se manca una voce, ogni tanto guarda se è stata installata. */
@Composable
private fun KeepVoiceAwake(viewModel: BookViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.wakeVoice()
            viewModel.lacksVoice.collectLatest { lacksVoice ->
                while (lacksVoice) {
                    delay(10_000L)
                    viewModel.wakeVoice()
                }
            }
        }
    }
}

@Composable
private fun Bars(viewModel: BookViewModel, isCovered: Boolean) {
    val colors = MaterialTheme.bookColors
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val ground = if (scene == Scene.Room) colors.room.ground else colors.paper.ground
    SystemBars(if (isCovered) colors.voice.ground else ground, if (isCovered) colors.paper.ground else ground)
}

// ── Le impostazioni ─────────────────────────────────────────────────────

/** Arrivano da destra, sopra il libro. Il gesto «indietro» le rimanda via, seguendo il dito. */
@Composable
private fun SettingsPanel(viewModel: BookViewModel, settings: Settings) {
    val isOpen = viewModel.place == Place.SETTINGS
    val shown = remember { Animatable(if (isOpen) 1f else 0f) }
    LaunchedEffect(isOpen) { shown.animateTo(if (isOpen) 1f else 0f, tween(PANEL, easing = LeafEasing)) }
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(isOpen) { gesture ->
        try {
            gesture.collect { shown.snapTo(1 - 0.35f * it.progress) }
            viewModel.open(Place.BOOK)
        } catch (e: CancellationException) {
            // Il dito ha cambiato idea.
            scope.launch { shown.animateTo(1f) }
            throw e
        }
    }
    if (!isOpen && shown.value == 0f) return

    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val context = LocalContext.current
    val actions = remember(viewModel, context) {
        SettingsActions(
            viewModel::change,
            viewModel::tryVoice,
            installVoice = { context.installVoice(viewModel.engineName) },
            chooseLanguage = { sheet = Sheet.LANGUAGE },
            openPrivacy = { sheet = Sheet.PRIVACY },
            openAbout = { sheet = Sheet.ABOUT },
        )
    }
    val back: () -> Unit = { viewModel.open(Place.BOOK) }
    val room = MaterialTheme.bookColors.room
    val close = stringResource(R.string.back)
    val title = stringResource(R.string.settings)
    Box(Modifier.fillMaxSize()) {
        // Dove c'è posto il libro si vede ancora: toccandolo si torna lì.
        Spacer(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.6f * shown.value }
                .background(room.ground)
                .clickable(null, null, onClick = back)
                .semantics { contentDescription = close },
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .semantics { paneTitle = title }
                .graphicsLayer { translationX = (1 - shown.value) * size.width }
                .widthIn(max = 560.dp)
                .fillMaxHeight()
                .fillMaxWidth(),
        ) {
            val voices by viewModel.voices.collectAsStateWithLifecycle()
            val leaves by viewModel.leaves.collectAsStateWithLifecycle()
            SettingsScreen(settings, voices, viewModel.languageOf(settings, leaves), actions, WindowInsets.safeDrawing.asPaddingValues(), back)
            // Dove Android ha i tre tasti le righe non ci passano sotto: non si leggerebbero né loro né i tasti.
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.tappableElement)
                    .background(MaterialTheme.bookColors.paper.ground),
            )
        }
    }
    when (sheet) {
        Sheet.LANGUAGE -> LanguageSheet(settings.language, { chosen -> viewModel.change { copy(language = chosen) } }) { sheet = null }
        Sheet.PRIVACY -> PrivacySheet { sheet = null }
        Sheet.ABOUT -> AboutSheet { sheet = null }
        null -> Unit
    }
}

private const val PANEL = 420
