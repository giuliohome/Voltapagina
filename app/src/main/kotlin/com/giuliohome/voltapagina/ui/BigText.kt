package com.giuliohome.voltapagina.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.giuliohome.voltapagina.Leaf
import com.giuliohome.voltapagina.sentenceIn
import com.giuliohome.voltapagina.speech.Narration
import kotlin.math.roundToInt

/** Il testo della pagina in grande, per chi non riesce a leggere quella stampata. Scorre da solo con la voce. */
@Composable
fun BigText(leaf: Leaf, narration: Narration, onTap: (letter: Int) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val colors = MaterialTheme.bookColors
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 1)
    // In uno schermo largo le righe hanno bisogno di più aria.
    val space = if (maxWidth < 600.dp) 20.dp else 48.dp
    val margin = with(density) { space.roundToPx() }
    val book = remember(leaf.page.text, constraints.maxWidth, density) {
        measurer.measure(AnnotatedString(leaf.page.text), Near.book, constraints = Constraints(maxWidth = constraints.maxWidth - 2 * margin))
    }
    val sentence = leaf.sentenceIn(narration)
    val word = narration.word?.takeIf { sentence != null && it.last < leaf.page.text.length }

    // La riga che si sente sta sempre alla stessa altezza.
    val scroll = rememberScrollState()
    val line = (word ?: sentence)?.let { book.getLineForOffset(it.first.coerceIn(0, leaf.page.text.length)) } ?: 0
    LaunchedEffect(line, book) {
        val top = book.getLineTop(line.coerceAtMost(book.lineCount - 1)) + margin
        scroll.animateScrollTo((top - 0.36f * constraints.maxHeight).roundToInt().coerceAtLeast(0), tween(500, easing = FastOutSlowInEasing))
    }

    val heard = remember(book, sentence) { sentence?.let { book.getPathForRange(it.first, minOf(it.last + 1, leaf.page.text.length)) } }
    val beam = rememberBeam(book, word)
    val lit = remember { Path() }
    val tapped by rememberUpdatedState(onTap)
    Spacer(
        Modifier
            .drawWithContent {
                drawContent()
                drawShades(size.toRect(), colors.paper.ground)
            }
            .verticalScroll(scroll)
            .padding(space)
            .size(with(density) { book.size.width.toDp() }, with(density) { book.size.height.toDp() })
            .semantics {
                text = AnnotatedString(sentence?.let(leaf.page.text::substring).orEmpty())
                // Se non trova niente da fare TalkBack tocca il centro della pagina, e la voce salterebbe lì.
                onClick { sentence?.let { tapped(it.first) }; true }
            }
            .pointerInput(book) {
                detectTapGestures { finger -> tapped(book.getOffsetForPosition(finger)) }
            }
            .drawBehind {
                drawText(book, colors.paper.ink, alpha = 0.62f)
                if (heard != null) clipPath(heard) { drawText(book, colors.paper.ink) }
                if (word != null) {
                    // Il colore cambia dove arriva la luce, non dove finisce la parola.
                    lit.rewind()
                    lit.addRoundRect(RoundRect(beam.value, CornerRadius(beam.value.height * 0.22f)))
                    drawPath(lit, colors.voice.beam)
                    clipPath(lit) { drawText(book, colors.voice.onBeam) }
                }
            },
    )
}

/** Il fascio scivola da una parola alla successiva. Quando va a capo si riaccende dall'altra parte. */
@Composable
private fun rememberBeam(book: TextLayoutResult, word: IntRange?): Animatable<Rect, *> {
    val beam = remember(book.layoutInput.constraints) { Animatable(Rect.Zero, Rect.VectorConverter) }
    val target = remember(book, word) { word?.let(book::boxOf) }
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        if (beam.value.top != target.top || beam.value.isEmpty) beam.snapTo(target.copy(right = target.left + target.height / 2))
        beam.animateTo(target, tween(160, easing = FastOutSlowInEasing))
    }
    return beam
}

/** Quanto è alto il fascio lo decidono le lettere, non la riga: così sta giusto con qualunque carattere. */
private fun TextLayoutResult.boxOf(word: IntRange): Rect {
    val line = getLineForOffset(word.first)
    val first = getBoundingBox(word.first)
    // Una parola spezzata su due righe si illumina nella prima.
    val last = getBoundingBox(minOf(word.last, getLineEnd(line, visibleEnd = true) - 1).coerceAtLeast(word.first))
    val letters = with(layoutInput.density) { layoutInput.style.fontSize.toPx() }
    val base = getLineBaseline(line)
    return Rect(first.left - 0.11f * letters, base - 0.86f * letters, last.right + 0.11f * letters, base + 0.21f * letters)
}
