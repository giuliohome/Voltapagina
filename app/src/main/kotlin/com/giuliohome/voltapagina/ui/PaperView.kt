package com.giuliohome.voltapagina.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.giuliohome.voltapagina.Leaf
import com.giuliohome.voltapagina.R
import com.giuliohome.voltapagina.speech.Narration
import com.giuliohome.voltapagina.speech.Pace

/** Quello che si può fare mentre legge. */
@Stable
class PaperActions(
    val playOrPause: () -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    val readFrom: (Leaf, letter: Int) -> Unit,
    /** Lascia perdere questa pagina e ne cerca un'altra. */
    val skipPage: () -> Unit,
    /** Dalla pagina al testo in grande, e ritorno. */
    val switchText: () -> Unit,
    val installVoice: () -> Unit,
)

/** Una pagina, mentre si sente. */
@Composable
fun PaperView(
    leaf: Leaf,
    narration: Narration,
    showsText: Boolean,
    stage: Stage,
    /** Da 0, quando è ancora nella finestra della fotocamera, a 1. */
    opening: () -> Float,
    actions: PaperActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.bookColors
    val window = with(density) { stage.window.toRect() }
    // Una pagina corta è quasi finita appena comincia, e la finestrella si apre subito: il testo comincia lì sotto.
    val place = if (leaf.layout.rows.size <= SHORT) stage.page.copy(top = stage.corner.bottom) else stage.page
    val page = with(density) { place.toRect() }
    Box(
        modifier.fillMaxSize().drawBehind {
            val part = opening()
            val sheet = lerp(window, size.toRect(), part)
            drawRoundRect(colors.paper.ground, sheet.topLeft, sheet.size, CornerRadius(lerp(WINDOW_CORNER.toPx(), 0f, part)))
        },
    ) {
        if (showsText) {
            BigText(leaf, narration, { actions.readFrom(leaf, it) }, Modifier.at(place).graphicsLayer { alpha = opening() })
        } else {
            val sheet = with(density) { stage.sheet.toRect() }
            // Prima dei tasti di fianco la pagina sfuma: le righe devono finire lì.
            val margin = if (stage.isWide) SIDE_SHADE else MARGIN
            val area = with(density) { Rect(page.left + SPINE.toPx(), page.top, page.right - margin.toPx(), page.bottom) }
            PageView(leaf, narration, window, sheet, area, opening, { actions.readFrom(leaf, it) })
        }
        val late = Modifier.graphicsLayer { alpha = ((opening() - 0.6f) / 0.4f).coerceIn(0f, 1f) }
        leaf.page.number?.let { number ->
            // Di traverso c'è poco posto: solo il numero, come nei libri.
            val label = if (stage.isWide) "$number" else stringResource(R.string.page_number, number)
            Box(Modifier.at(stage.number).then(late), Alignment.CenterStart) { OneLine(label, Near.button, color = colors.paper.note) }
        }
        if (narration.pace == Pace.MUTE) VoiceMissing(leaf.language, actions, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().then(late))
        else Controls(narration.pace, showsText, stage.isWide, actions, Modifier.at(stage.controls).then(late))
        // Il segnalibro scende con la lettura.
        Ribbon(leaf, narration, stage, opening)
    }
}

// ── Il segnalibro ───────────────────────────────────────────────────────

/** Un nastro che arriva fin dove è arrivata la voce: si vede quanto manca anche senza leggere. */
@Composable
private fun Ribbon(leaf: Leaf, narration: Narration, stage: Stage, opening: () -> Float) {
    val color = MaterialTheme.bookColors.voice.beam
    val letters = leaf.page.text.length
    val reached = narration.word?.first ?: narration.phrase?.letters?.first ?: 0
    val part by animateFloatAsState(if (letters == 0) 0f else reached / letters.toFloat(), label = "segnalibro")
    Box(
        Modifier.fillMaxSize().drawBehind {
            val end = lerp(stage.page.top.toPx() + 12.dp.toPx(), stage.page.bottom.toPx() - 8.dp.toPx(), part)
            drawRibbon(stage.page.left.toPx() + 5.dp.toPx(), 9.dp.toPx(), end * opening(), color)
        },
    )
}

private fun DrawScope.drawRibbon(left: Float, width: Float, end: Float, color: Color) = drawPath(
    Path().apply {
        moveTo(left, 0f)
        lineTo(left + width, 0f)
        lineTo(left + width, end)
        lineTo(left + width / 2, end - 0.7f * width)
        lineTo(left, end)
        close()
    },
    color,
)

// ── I tasti ─────────────────────────────────────────────────────────────

@Composable
private fun Controls(pace: Pace, showsText: Boolean, isWide: Boolean, actions: PaperActions, modifier: Modifier = Modifier) {
    val paper = MaterialTheme.bookColors.paper
    val skip = @Composable { IconTap(R.drawable.ic_camera, stringResource(R.string.new_page), actions.skipPage, tint = paper.note) }
    val text = @Composable {
        IconTap(if (showsText) R.drawable.ic_page else R.drawable.ic_text, stringResource(if (showsText) R.string.show_page else R.string.big_text), actions.switchText, tint = paper.note)
    }
    val previous = @Composable { IconTap(R.drawable.ic_previous, stringResource(R.string.previous), actions.previous, tint = paper.ink) }
    val next = @Composable { IconTap(R.drawable.ic_next, stringResource(R.string.next), actions.next, tint = paper.ink) }
    if (isWide) {
        Column(modifier, Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { previous(); next() }
            PlayButton(pace.isGoing, actions.playOrPause)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { skip(); text() }
        }
    } else {
        Row(modifier.padding(horizontal = 10.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            skip(); previous()
            PlayButton(pace.isGoing, actions.playOrPause)
            next(); text()
        }
    }
}

/** Il tasto della voce: tondo quando è ferma, più squadrato mentre parla. */
@Composable
private fun PlayButton(isSpeaking: Boolean, onClick: () -> Unit) {
    val voice = MaterialTheme.bookColors.voice
    val corner by animateIntAsState(if (isSpeaking) 34 else 50, MaterialTheme.motionScheme.fastSpatialSpec(), label = "angoli")
    Box(
        Modifier
            .size(92.dp)
            .clip(RoundedCornerShape(corner))
            .background(voice.beam)
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        Icon(
            painterResource(if (isSpeaking) R.drawable.ic_pause else R.drawable.ic_play),
            stringResource(if (isSpeaking) R.string.pause else R.string.play),
            Modifier.size(38.dp),
            voice.onBeam,
        )
    }
}

/** Al posto dei tasti, quando sul telefono non c'è una voce per questa lingua. */
@Composable
private fun VoiceMissing(language: String, actions: PaperActions, modifier: Modifier = Modifier) {
    val voice = MaterialTheme.bookColors.voice
    val locale = appLocale()
    Column(
        // Anche dove non c'è un tasto si ferma qui: la pagina sotto non si deve toccare.
        modifier.padding(16.dp).widthIn(max = 520.dp).clip(MaterialTheme.shapes.extraLarge).background(voice.ground).pointerInput(Unit) {}.padding(20.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.voice_missing, languageName(language, locale)), color = voice.ink, style = Near.text)
        WordButton(stringResource(R.string.voice_install), voice.chosen, voice.onChosen, actions.installVoice)
        WordButton(stringResource(R.string.new_page), voice.track, voice.ink, actions.skipPage)
    }
}

// ── Voltare pagina ──────────────────────────────────────────────────────

/** Quanto dura voltare una pagina, e quanto aprirne una appena trovata. In millisecondi. */
internal const val TURNING = 560
internal const val OPENING = 720

/** Una pagina voltata parte piano, e poi cade da sola. */
internal val LeafEasing = CubicBezierEasing(0.45f, 0f, 0.3f, 1f)

/** Quante righe ha al massimo una pagina corta. */
private const val SHORT = 16

/** Lo spazio a sinistra del testo: ci passa il segnalibro. */
private val SPINE = 22.dp
private val MARGIN = 18.dp
