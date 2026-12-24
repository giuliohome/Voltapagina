package com.giuliohome.voltapagina.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.giuliohome.voltapagina.Gaze
import com.giuliohome.voltapagina.Hint
import com.giuliohome.voltapagina.R

/** Che cosa fare, detto in due o tre parole che si leggono anche con il telefono sopra il libro. */
private data class Words(@StringRes val title: Int, @StringRes val note: Int)

private fun wordsFor(gaze: Gaze): Words = when (gaze) {
    is Gaze.Looking -> when (gaze.hint) {
        Hint.AIM -> Words(R.string.hint_aim, R.string.hint_aim_note)
        Hint.HOLD -> Words(R.string.hint_hold, R.string.hint_hold_note)
        Hint.FARTHER -> Words(R.string.hint_farther, R.string.hint_farther_note)
        Hint.CLOSER -> Words(R.string.hint_closer, R.string.hint_closer_note)
        Hint.LIGHT -> Words(R.string.hint_light, R.string.hint_light_note)
        Hint.TURN -> Words(R.string.hint_turn, R.string.hint_turn_note)
    }
    Gaze.Catching -> Words(R.string.catching, R.string.catching_note)
    Gaze.Asleep -> Words(R.string.asleep, R.string.asleep_note)
    Gaze.Closed -> Words(R.string.hint_aim, R.string.hint_aim_note)
}

/** Il buio intorno alla finestra. L'immagine della fotocamera la disegna [Viewfinder], che sta sopra. */
@Composable
fun RoomView(
    /** L'ultima cosa che ha fatto l'occhio prima di chiudersi. */
    gaze: Gaze,
    isWorking: Boolean,
    stage: Stage,
    onWake: () -> Unit,
    onReadAgain: () -> Unit,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxSize()) {
    val room = MaterialTheme.bookColors.room
    Spacer(Modifier.at(stage.window).background(room.window, WindowShape))
    AnimatedContent(
        if (isWorking || gaze == Gaze.Asleep) wordsFor(gaze) else Words(R.string.no_camera, R.string.no_camera_note),
        Modifier.at(stage.words).semantics { liveRegion = LiveRegionMode.Polite },
        transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
        contentAlignment = if (stage.isWide) Alignment.CenterStart else Alignment.TopStart,
        label = "parole",
    ) { words ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BigWords(stringResource(words.title), room.ink, Modifier.weight(1f, fill = false))
            // Se accanto al tasto non ci sta, la spiegazione va sotto.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                // Il tasto sta a sinistra: a destra, un attimo prima, c'era quello per andare avanti.
                when (words.title) {
                    R.string.asleep -> WordButton(stringResource(R.string.wake), room.ink, room.ground, onWake)
                    R.string.hint_turn -> WordButton(stringResource(R.string.read_again), room.window, room.ink, onReadAgain)
                }
                Text(stringResource(words.note), color = room.note, style = Near.text)
            }
        }
    }
}
