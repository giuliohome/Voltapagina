package com.giuliohome.voltapagina.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.giuliohome.voltapagina.Leaf
import com.giuliohome.voltapagina.eye.Print
import com.giuliohome.voltapagina.page.Spot
import com.giuliohome.voltapagina.sentenceIn
import com.giuliohome.voltapagina.speech.Narration
import java.nio.ByteBuffer
import kotlin.math.ceil
import androidx.compose.ui.graphics.drawscope.Stroke as Outline

/**
 * La pagina com'è nel libro, ristampata nei colori del tema. La frase che si sente è più scura, e la parola è illuminata:
 * toccandone un'altra la voce riparte da lì. Quello che la voce salta resta pallido.
 */
@Composable
fun PageView(
    leaf: Leaf,
    narration: Narration,
    /** Dove stava nella finestra della fotocamera. */
    window: Rect,
    /** Dove si vede mentre si legge: di traverso si ferma prima dei tasti. */
    sheet: Rect,
    /** Dove sta la colonna che si sente. */
    area: Rect,
    /** Da 0, quando è ancora nella finestra, a 1. */
    opening: () -> Float,
    onTap: (letter: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.bookColors
    val image = remember(leaf.print) { leaf.print.toImage() }
    val columns = remember(leaf.layout) { Columns(leaf.layout) }

    val sentence = leaf.sentenceIn(narration)
    val sentenceSpots = remember(leaf.page, sentence) { sentence?.let(leaf.page::spots).orEmpty() }
    val wordSpots = remember(leaf.page, narration.word) { narration.word?.takeIf { sentence != null }?.let(leaf.page::spots).orEmpty() }
    val line = (wordSpots.firstOrNull() ?: sentenceSpots.firstOrNull())?.stroke

    val largest = with(density) { 14.dp.toPx() }
    // La riga che si sente non deve finire dove sfuma, nemmeno se è la prima o l'ultima.
    val clear = with(density) { Rect(area.left, area.top + SHADE.toPx(), area.right, area.bottom - SHADE.toPx()) }
    val target = remember(columns, line, clear) { columns.lensFor(line, clear, largest) } ?: return
    val lens = rememberGliding(target)
    val atFirst = remember(leaf.print, window) {
        lensOn(window, leaf.print.width * leaf.print.step, leaf.print.height * leaf.print.step, leaf.turn)
    }

    val read = remember(leaf.page) { outlineOf(leaf.page.strokes.map { Spot(it, it.inkLeft, it.inkRight) }) }
    val heard = remember(sentenceSpots) { outlineOf(sentenceSpots) }
    val beam = rememberBeam(wordSpots.firstOrNull())
    val lit = remember { Path() }

    val tapped by rememberUpdatedState(onTap)
    Spacer(
        modifier
            .fillMaxSize()
            .semantics {
                text = AnnotatedString(sentence?.let(leaf.page.text::substring).orEmpty())
                // Se non trova niente da fare TalkBack tocca il centro della pagina, e la voce salterebbe lì.
                onClick { sentence?.let { tapped(it.first) }; true }
            }
            .pointerInput(leaf.page, area) {
                detectTapGestures { finger ->
                    // Sotto i tasti la pagina continua, ma non si vede: chi tocca lì cercava un tasto.
                    if (finger !in area) return@detectTapGestures
                    val point = lens.value.toPhoto(finger)
                    leaf.page.letterAt(point.x, point.y)?.let(tapped)
                }
            }
            .drawBehind {
                val part = opening()
                val shown = if (part < 1f) lerp(atFirst, lens.value, part) else lens.value
                val frame = lerp(window, sheet, part)
                clipRect(frame.left, frame.top, frame.right, frame.bottom) {
                    through(shown) {
                        fun ink(color: Color, alpha: Float) = scale(leaf.print.step, Offset.Zero) {
                            drawImage(image, alpha = alpha, colorFilter = ColorFilter.tint(color))
                        }
                        ink(colors.paper.ink, SKIPPED)
                        clipPath(read) { ink(colors.paper.ink, READ) }
                        clipPath(heard) { ink(colors.paper.ink, 1f) }
                        // Una parola spezzata sta su due righe: la luce scivola nella prima, e intanto si accende l'altra.
                        lit.rewind()
                        lit.addOutlineOf(listOfNotNull(beam.value) + wordSpots.drop(1), BEAM_REACH, BEAM_MARGIN)
                        if (!lit.isEmpty) {
                            drawPath(lit, colors.voice.beam)
                            // Gli angoli tondi li fa il bordo.
                            drawPath(lit, colors.voice.beam, style = Outline(0.5f * wordSpots.thickness, join = StrokeJoin.Round))
                            clipPath(lit) { ink(colors.voice.onBeam, 1f) }
                        }
                    }
                }
                if (part == 1f) drawShades(sheet, colors.paper.ground)
            },
    )
}

// ── Da dove si guarda ───────────────────────────────────────────────────

/** Va con calma da un modo di guardare all'altro. */
@Composable
private fun rememberGliding(target: Lens): State<Lens> {
    val current = remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val start = current.value
        if (start == target) return@LaunchedEffect
        animate(0f, 1f, animationSpec = tween(700, easing = FastOutSlowInEasing)) { part, _ -> current.value = lerp(start, target, part) }
    }
    return current
}

private inline fun DrawScope.through(lens: Lens, crossinline draw: DrawScope.() -> Unit) = withTransform({
    val corner = lens.toScreen(Offset.Zero)
    translate(corner.x, corner.y)
    rotate(lens.turn, Offset.Zero)
    scale(lens.scale, lens.scale, Offset.Zero)
}) { draw() }

/** Le righe tagliate a metà sfumano: si capisce che la pagina continua. */
internal fun DrawScope.drawShades(sheet: Rect, ground: Color) {
    val depth = SHADE.toPx()
    val clear = ground.copy(alpha = 0f)
    drawRect(Brush.verticalGradient(listOf(ground, clear), sheet.top, sheet.top + depth), sheet.topLeft, Size(sheet.width, depth))
    drawRect(Brush.verticalGradient(listOf(clear, ground), sheet.bottom - depth, sheet.bottom), Offset(sheet.left, sheet.bottom - depth), Size(sheet.width, depth))
    // Di fianco ci sono i tasti. Se invece finisce lo schermo, le righe finiscono con lui.
    if (sheet.right < size.width) {
        val width = SIDE_SHADE.toPx()
        drawRect(Brush.horizontalGradient(listOf(clear, ground), sheet.right - width, sheet.right), Offset(sheet.right - width, sheet.top), Size(width, sheet.height))
    }
}

// ── La luce ─────────────────────────────────────────────────────────────

/** Scivola da una parola alla successiva. Quando va a capo si riaccende dall'altra parte. */
@Composable
private fun rememberBeam(target: Spot?): State<Spot?> {
    val beam = remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val start = beam.value
        if (target == null || start?.stroke !== target.stroke) {
            beam.value = target
            return@LaunchedEffect
        }
        animate(0f, 1f, animationSpec = tween(160, easing = FastOutSlowInEasing)) { part, _ ->
            beam.value = Spot(target.stroke, lerp(start.from, target.from, part), lerp(start.to, target.to, part))
        }
    }
    return beam
}

private val List<Spot>.thickness get() = minOfOrNull { it.stroke.thickness } ?: 0f

private fun outlineOf(spots: List<Spot>) = Path().apply { addOutlineOf(spots, reach = 0.52f, margin = 0.3f) }

/** Il contorno di questi pezzi di riga, nei punti della foto. Segue la curva della pagina. */
private fun Path.addOutlineOf(spots: List<Spot>, reach: Float, margin: Float) {
    for (spot in spots) {
        val stroke = spot.stroke
        // Una lettera grande ha le altre righe tutte intorno: lì ci sta solo lei.
        val reach = if (stroke.isInitial) 0.38f else reach
        val margin = if (stroke.isInitial) 0f else margin
        val from = spot.from - margin * stroke.thickness
        val to = spot.to + margin * stroke.thickness
        val steps = ceil((to - from) / (2 * stroke.height)).toInt().coerceAtLeast(1)
        fun xAt(step: Int) = lerp(from, to, step / steps.toFloat())
        for (step in 0..steps) {
            val y = stroke.middleAt(xAt(step)) - reach * stroke.height
            if (step == 0) moveTo(xAt(step), y) else lineTo(xAt(step), y)
        }
        for (step in steps downTo 0) lineTo(xAt(step), stroke.middleAt(xAt(step)) + reach * stroke.height)
        close()
    }
}

// ── La stampa ───────────────────────────────────────────────────────────

/** Solo l'inchiostro: il colore si sceglie quando si disegna. */
private fun Print.toImage(): ImageBitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
    bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(ink))
    // Su uno schermo piccolo si rimpicciolisce molto, e senza questo i tratti sottili si spezzano.
    bitmap.setHasMipMap(true)
    return bitmap.asImageBitmap()
}

/** Quanto sfuma la pagina: in cima e in fondo, e di fianco, prima dei tasti. */
private val SHADE = 20.dp
internal val SIDE_SHADE = 60.dp

/** Quanto è scuro quello che la voce salta. */
private const val SKIPPED = 0.3f

/** Quanto si aggiunge dove legge: insieme fanno il 62 per cento, il meno che si legge bene. */
private const val READ = 0.457f

private const val BEAM_REACH = 0.36f
private const val BEAM_MARGIN = 0.1f
