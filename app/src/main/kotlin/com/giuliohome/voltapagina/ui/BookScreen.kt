package com.giuliohome.voltapagina.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giuliohome.voltapagina.BookViewModel
import com.giuliohome.voltapagina.Gaze
import com.giuliohome.voltapagina.Place
import com.giuliohome.voltapagina.R
import com.giuliohome.voltapagina.Scene
import com.giuliohome.voltapagina.data.Settings

/** Il libro: la stanza buia dove si cerca una pagina, e sopra le pagine trovate, che si voltano come quelle vere. */
@Composable
fun BookScreen(viewModel: BookViewModel, settings: Settings, actions: PaperActions, modifier: Modifier = Modifier) {
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val gaze by viewModel.gaze.collectAsStateWithLifecycle()
    // Chiudendosi l'occhio lascia tutto com'era.
    val lastGaze = rememberLast(gaze.takeIf { it != Gaze.Closed }) ?: Gaze.Closed
    val room = MaterialTheme.bookColors.room
    TapWhenCaught(viewModel)
    BoxWithConstraints(modifier.fillMaxSize().background(room.ground)) {
        val edges = safeEdges()
        val stage = remember(maxWidth, maxHeight, edges) { stageFor(DpSize(maxWidth, maxHeight), edges) }

        val isWorking by viewModel.camera.isWorking.collectAsStateWithLifecycle()
        val isInRoom = scene == Scene.Room
        RoomView(lastGaze, isWorking, stage, viewModel::wake, viewModel::readAgain, Modifier.deaf(!isInRoom))
        Leaves(viewModel, scene, settings, stage, actions)

        val request by viewModel.camera.view.collectAsStateWithLifecycle()
        val shownGaze = if (isInRoom) lastGaze else gaze
        val isLive = isWorking && (shownGaze is Gaze.Looking || shownGaze == Gaze.Catching)
        Viewfinder(request, isLive, isInCorner = !isInRoom, stage)

        val lamp by viewModel.camera.lamp.collectAsStateWithLifecycle()
        if (isInRoom && isLive) lamp?.let { isOn -> LampTap(isOn, { viewModel.camera.light(!isOn) }, stage.window) }

        val ink by animateColorAsState(if (isInRoom) room.ink else MaterialTheme.bookColors.paper.ink, tween(TURNING), label = "impostazioni")
        IconTap(
            R.drawable.ic_settings,
            stringResource(R.string.settings),
            { viewModel.open(Place.SETTINGS) },
            Modifier.align(Alignment.TopEnd).offset(-edges.right - 6.dp, edges.top + 6.dp),
            ink,
        )
    }
}

/** Un colpetto quando una pagina è presa: chi guarda il libro, e non lo schermo, sa che può muoversi. */
@Composable
private fun TapWhenCaught(viewModel: BookViewModel) {
    val leaves by viewModel.leaves.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val newest = leaves.lastOrNull()?.id ?: 0
    // Quelle che c'erano già non contano: il telefono è stato girato, o l'app riaperta.
    var last by remember { mutableIntStateOf(newest) }
    LaunchedEffect(newest) {
        if (newest > last) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        last = newest
    }
}

/** Accende la luce del telefono. */
@Composable
private fun LampTap(isOn: Boolean, onClick: () -> Unit, window: DpRect) {
    val room = MaterialTheme.bookColors.room
    IconTap(
        R.drawable.ic_lamp,
        stringResource(if (isOn) R.string.lamp_off else R.string.lamp_on),
        onClick,
        Modifier
            .offset(window.right - Touch - 14.dp, window.bottom - Touch - 14.dp)
            .background(if (isOn) room.ink else room.ground.copy(alpha = 0.72f), CircleShape),
        if (isOn) room.ground else room.ink,
    )
}

// ── Le pagine ───────────────────────────────────────────────────────────

/**
 * Le pagine una sull'altra, come in un libro. Quella nuova esce dalla finestra della fotocamera. Quella finita si volta, e
 * scopre quella dopo o la finestra. Tornando indietro si rimette giù.
 */
@Composable
private fun Leaves(viewModel: BookViewModel, scene: Scene, settings: Settings, stage: Stage, actions: PaperActions) {
    val turning = updateTransition(scene, label = "pagine")
    turning.AnimatedContent(
        Modifier.fillMaxSize(),
        // Le pagine di prima stanno sopra. Quanto ci mettono ad andarsene lo dice l'animazione qui sotto.
        transitionSpec = { ContentTransform(EnterTransition.None, ExitTransition.None, targetContentZIndex = -targetState.number.toFloat(), sizeTransform = null) },
        contentKey = { it.number },
    ) { shown ->
        if (shown !is Scene.Paper) return@AnimatedContent
        val before = remember { turning.currentState.number }
        val after = turning.targetState.number
        val arriving = transition.animateFloat({ tween(if (before == 0) OPENING else TURNING, easing = if (before == 0) FastOutSlowInEasing else LeafEasing) }, label = "arriva") {
            if (it == EnterExitState.PreEnter) 0f else 1f
        }
        val leaving = transition.animateFloat({ tween(TURNING, easing = LeafEasing) }, label = "va") { if (it == EnterExitState.PostExit) 1f else 0f }
        val isNew = before == 0
        val comesBack = before > shown.number
        val staysBelow = after in 1..<shown.number

        // La voce può essere già in un'altra pagina: questa resta com'era.
        val narration by viewModel.narration.collectAsStateWithLifecycle()
        val own = rememberLast(narration.takeIf { it.phrase?.page == shown.number }) ?: narration
        PaperView(
            shown.leaf,
            own,
            settings.showsText,
            stage,
            opening = { if (isNew) arriving.value else 1f },
            actions,
            Modifier
                .graphicsLayer {
                    val turned = when {
                        comesBack && arriving.value < 1f -> 1 - arriving.value
                        staysBelow -> 0f
                        else -> leaving.value
                    }
                    if (turned == 0f) return@graphicsLayer
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    rotationY = -100f * turned
                    cameraDistance = 22f
                    alpha = ((1 - turned) / 0.25f).coerceAtMost(1f)
                }
                .deaf(after != shown.number),
        )
    }
}

/** Il numero della pagina che si vede. Nella stanza non ce n'è nessuna. */
private val Scene.number: Int get() = (this as? Scene.Paper)?.leaf?.id ?: 0

/** Quello che se ne sta andando, o che sta sotto la carta, non si può toccare, e TalkBack non lo trova. */
private fun Modifier.deaf(isDeaf: Boolean): Modifier = if (!isDeaf) this else clearAndSetSemantics {}.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

@Composable
private fun safeEdges(): Edges {
    val padding = WindowInsets.safeDrawing.asPaddingValues()
    return Edges(padding.calculateStartPadding(LayoutDirection.Ltr), padding.calculateTopPadding(), padding.calculateEndPadding(LayoutDirection.Ltr), padding.calculateBottomPadding())
}
