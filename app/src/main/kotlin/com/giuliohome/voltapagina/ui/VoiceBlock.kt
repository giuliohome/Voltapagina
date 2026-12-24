package com.giuliohome.voltapagina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.giuliohome.voltapagina.R
import com.giuliohome.voltapagina.data.Tone
import com.giuliohome.voltapagina.speech.openingLineIn
import java.text.NumberFormat

/** Come parla la voce. Ogni scelta si sente appena fatta: a parole non si saprebbe spiegare. */
@Composable
fun VoiceBlock(
    tone: Tone,
    /** Quelle che ci sono per [language]. Null finché non si sa. */
    voices: List<String>?,
    /** La lingua dei libri. */
    language: String,
    onChange: (Tone) -> Unit,
    onTry: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val colors = MaterialTheme.bookColors.voice
    val isMissing = voices?.isEmpty() == true
    Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        // L'inizio di un libro, come lo direbbe la voce.
        BigWords(openingLineIn(language), colors.ink, Modifier.weight(1f).height(126.dp), LineSizes)
        TryButton(isMissing, onClick = if (isMissing) onInstall else onTry)
    }
    if (isMissing) {
        val locale = appLocale()
        Text(stringResource(R.string.voice_missing, languageName(language, locale)), Modifier.padding(start = 20.dp, top = 10.dp, end = 20.dp), colors.ink, style = Near.text)
    }
    // Con una voce sola non c'è niente da scegliere.
    if (voices != null && voices.size > 1) {
        VoiceChoices(voices, tone.voices[language]) { name ->
            onChange(tone.copy(voices = if (name == null) tone.voices - language else tone.voices + (language to name)))
        }
    }
    Column(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp)) {
        ToneBar(stringResource(R.string.speed), tone.rate, onChange = { onChange(tone.copy(rate = it)) })
        ToneBar(stringResource(R.string.pitch), tone.pitch, onChange = { onChange(tone.copy(pitch = it)) })
    }
}

private val LineSizes = listOf(56.dp, 50.dp, 44.dp, 38.dp, 32.dp, 27.dp)

@Composable
private fun TryButton(isMissing: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.bookColors.voice
    Column(
        Modifier
            .size(124.dp)
            .clip(CircleShape)
            .background(colors.chosen)
            .clickable(null, ripple(color = colors.onChosen), role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(if (isMissing) R.drawable.ic_voice else R.drawable.ic_play), null, Modifier.size(28.dp), colors.onChosen)
        Text(
            stringResource(if (isMissing) R.string.voice_install else R.string.try_voice),
            Modifier.width(88.dp),
            colors.onChosen,
            // Il disco non cresce con il testo: è il testo che si ferma quando non ci sta più.
            autoSize = with(LocalDensity.current) { TextAutoSize.StepBased(15.dp.toSp(), Near.button.fontSize, 0.5.sp) },
            textAlign = TextAlign.Center,
            maxLines = 2,
            style = Near.button.copy(lineHeight = 1.2.em),
        )
    }
}

@Composable
private fun VoiceChoices(names: List<String>, chosen: String?, onChoose: (String?) -> Unit) {
    val colors = MaterialTheme.bookColors.voice
    val choices = listOf(null) + names
    val known = chosen.takeIf { it in names }
    LazyRow(
        Modifier.padding(top = 8.dp).selectableGroup(),
        // Quella scelta si vede subito, anche se è in fondo.
        rememberLazyListState(choices.indexOf(known)),
        PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(choices) { index, name ->
            val isChosen = name == known
            Text(
                if (name == null) stringResource(R.string.voice_default) else stringResource(R.string.voice_number, index),
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isChosen) colors.chosen else Color.Transparent)
                    .selectable(isChosen, role = Role.RadioButton) { onChoose(name) }
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                if (isChosen) colors.onChosen else colors.note,
                maxLines = 1,
                style = Far.voice,
            )
        }
    }
}

// ── Le barre ────────────────────────────────────────────────────────────

@Composable
private fun ToneBar(name: String, ratio: Float, onChange: (Float) -> Unit) {
    val bar = remember { SliderState(barOf(ratio), trackRange = -1f..1f) }
    LaunchedEffect(ratio) { if (!bar.isDragging) bar.value = barOf(ratio) }
    val haptics = LocalHapticFeedback.current
    val shown = ratioText(ratioAt(bar.value))
    val ink = MaterialTheme.bookColors.voice.ink
    Slider(
        bar,
        onValueChange = { moved ->
            val next = if (ratioAt(moved) == 1f) 0f else moved
            if (next == 0f && bar.value != 0f) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            bar.value = next
        },
        Modifier.semantics {
            contentDescription = name
            stateDescription = shown
        },
        onValueChangeFinished = { onChange(ratioAt(bar.value)) },
        thumb = { Spacer(Modifier.size(width = 6.dp, height = 60.dp).background(ink, CircleShape)) },
        track = { ToneTrack(it, name, shown) },
    )
}

@Composable
private fun ToneTrack(bar: SliderState, name: String, shown: String) {
    val colors = MaterialTheme.bookColors.voice
    val measurer = rememberTextMeasurer()
    val left = remember(name, measurer) { measurer.measure(name, Near.row.copy(fontSize = 19.sp), maxLines = 1) }
    val right = remember(shown, measurer) { measurer.measure(shown, Near.row.copy(fontSize = 19.sp), maxLines = 1) }
    val path = remember { Path() }
    Spacer(
        Modifier.fillMaxWidth().height(52.dp).drawBehind {
            val handle = size.width * bar.coercedValueAsFraction
            val gap = 9.dp.toPx()
            drawBar(path, 0f, handle - gap, colors.chosen, isLeft = true)
            drawBar(path, handle + gap, size.width, colors.track, isLeft = false)
            // Il segno di «Normale». Sotto la maniglia non serve.
            val middle = size.width / 2
            if (handle - gap > middle || handle + gap < middle) {
                drawCircle(if (handle > middle) colors.onChosen else colors.ink, 2.5.dp.toPx(), Offset(middle, size.height - 8.dp.toPx()))
            }
            // Le scritte non si spostano: cambiano colore dove passa la maniglia.
            clipRect(right = handle) { drawLabels(left, right, colors.onChosen) }
            clipRect(left = handle) { drawLabels(left, right, colors.ink) }
        },
    )
}

/** Tonda fuori, quasi dritta dalla parte della maniglia. */
private fun DrawScope.drawBar(path: Path, left: Float, right: Float, color: Color, isLeft: Boolean) {
    if (right <= left) return
    val outer = CornerRadius(minOf(18.dp.toPx(), right - left))
    val inner = CornerRadius(minOf(6.dp.toPx(), right - left))
    val (start, end) = if (isLeft) outer to inner else inner to outer
    path.rewind()
    path.addRoundRect(RoundRect(Rect(left, 0f, right, size.height), start, end, end, start))
    drawPath(path, color)
}

private fun DrawScope.drawLabels(left: TextLayoutResult, right: TextLayoutResult, color: Color) {
    val margin = 20.dp.toPx()
    drawText(left, color, Offset(margin, (size.height - left.size.height) / 2))
    drawText(right, color, Offset(size.width - margin - right.size.width, (size.height - right.size.height) / 2))
}

@Composable
private fun ratioText(ratio: Float): String =
    if (ratio == 1f) stringResource(R.string.normal) else stringResource(R.string.times, NumberFormat.getNumberInstance().format(ratio))
