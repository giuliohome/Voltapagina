package com.giuliohome.voltapagina.ui

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.SurfaceRequest
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.compose.ui.util.lerp

/**
 * Quello che vede la fotocamera. Mentre cerca riempie la finestra. Mentre la voce finisce una pagina sta in un angolo, e
 * quando ha finito torna nella finestra.
 */
@Composable
fun Viewfinder(request: SurfaceRequest?, isLive: Boolean, isInCorner: Boolean, stage: Stage, modifier: Modifier = Modifier) {
    val visible by animateFloatAsState(if (isLive) 1f else 0f, if (isLive) tween(300) else snap(), label = "si vede")
    val inCorner by animateFloatAsState(if (isInCorner) 1f else 0f, if (isLive) tween(TURNING, easing = LeafEasing) else snap(), label = "angolo")
    if (request == null) return
    CameraXViewfinder(
        request,
        modifier
            .at(stage.window)
            .graphicsLayer {
                val scale = lerp(1f, stage.corner.width / stage.window.width, inCorner)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                translationX = inCorner * (stage.corner.left - stage.window.left).toPx()
                translationY = inCorner * (stage.corner.top - stage.window.top).toPx()
                alpha = visible
                clip = true
                shape = WindowShape
            }
            .fillMaxSize(),
        // Con l'altro modo l'immagine sta in una finestra sua, che non si può arrotondare né mettere sotto a una pagina.
        implementationMode = ImplementationMode.EMBEDDED,
        // A schermo diviso la foto può avere un'altra forma: si deve vedere tutta.
        contentScale = ContentScale.Fit,
    )
}

/** Quanto sono tondi gli angoli della finestra. */
internal val WINDOW_CORNER = 28.dp
internal val WindowShape = RoundedCornerShape(WINDOW_CORNER)
