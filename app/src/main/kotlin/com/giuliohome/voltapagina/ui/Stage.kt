package com.giuliohome.voltapagina.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/** Dove stanno le cose. Con lo schermo in piedi le parole vanno sotto, di traverso vanno di fianco. */
@Immutable
data class Stage(
    /** La finestra sul libro. Ha la forma della foto: quello che si vede dentro è quello che verrà letto. */
    val window: DpRect,
    /** La stessa finestra, piccola, mentre la voce finisce la pagina. Sta in cima: lì le righe sono già state lette. */
    val corner: DpRect,
    /** Che cosa fare. */
    val words: DpRect,
    /** Dove si vede la pagina ristampata: fino al bordo dello schermo, o ai tasti se stanno di fianco. */
    val sheet: DpRect,
    /** Dove se ne legge il testo, lontano dai bordi occupati da Android. */
    val page: DpRect,
    /** Il numero della pagina, nella riga in cima. */
    val number: DpRect,
    /** I tasti della voce. */
    val controls: DpRect,
    val isWide: Boolean,
)

/** Lo spazio occupato ai bordi da Android: l'ora, i tasti, la fotocamera. */
@Immutable
data class Edges(val left: Dp = 0.dp, val top: Dp = 0.dp, val right: Dp = 0.dp, val bottom: Dp = 0.dp)

fun stageFor(size: DpSize, edges: Edges): Stage = if (size.width > size.height) wideStage(size, edges) else tallStage(size, edges)

private fun tallStage(size: DpSize, edges: Edges): Stage {
    val left = edges.left + MARGIN
    val right = size.width - edges.right - MARGIN
    val top = edges.top + TOP_BAR
    val bottom = size.height - edges.bottom

    // In uno schermo basso si stringe la finestra: le parole devono restare grandi.
    val room = bottom - top
    val windowHeight = min((right - left) * 4 / 3, room - maxOf(room * 0.34f, 190.dp))
    val windowSize = DpSize(windowHeight * 3 / 4, windowHeight)
    val window = DpRect(DpOffset((left + right - windowSize.width) / 2, top), windowSize)

    val controls = DpRect(edges.left, bottom - CONTROLS, size.width - edges.right, bottom)
    return Stage(
        window,
        corner = DpRect(DpOffset(right - CORNER, top), DpSize(CORNER, CORNER * 4 / 3)),
        words = DpRect(left, window.bottom + 14.dp, right, bottom - 14.dp),
        sheet = DpRect(0.dp, top, size.width, controls.top),
        page = DpRect(edges.left, top, size.width - edges.right, controls.top),
        number = DpRect(DpOffset(left, edges.top), DpSize(200.dp, TOP_BAR)),
        controls,
        isWide = false,
    )
}

private fun wideStage(size: DpSize, edges: Edges): Stage {
    val left = edges.left + MARGIN
    val right = size.width - edges.right - MARGIN
    val top = edges.top + 12.dp
    val bottom = size.height - edges.bottom - 12.dp

    val windowWidth = min((right - left) * 0.58f, (bottom - top) * 4 / 3)
    val windowSize = DpSize(windowWidth, windowWidth * 3 / 4)
    val window = DpRect(DpOffset(left, (top + bottom - windowSize.height) / 2), windowSize)

    val controls = DpRect(size.width - edges.right - CONTROLS, edges.top + TOP_BAR, size.width - edges.right, bottom)
    val corner = DpSize(CORNER * 4 / 3, CORNER)
    return Stage(
        window,
        corner = DpRect(DpOffset(controls.left - corner.width, top), corner),
        words = DpRect(window.right + 24.dp, edges.top + TOP_BAR, right, bottom),
        sheet = DpRect(0.dp, edges.top, controls.left, size.height - edges.bottom),
        page = DpRect(edges.left, edges.top, controls.left, size.height - edges.bottom),
        number = DpRect(DpOffset(controls.left, edges.top), DpSize(70.dp, TOP_BAR)),
        controls,
        isWide = true,
    )
}

/** La riga in cima, con il pulsante delle impostazioni. */
private val TOP_BAR = 60.dp

private val MARGIN = 16.dp
private val CONTROLS = 124.dp
private val CORNER = 108.dp
