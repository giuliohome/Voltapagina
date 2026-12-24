package com.giuliohome.voltapagina.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.giuliohome.voltapagina.R

/** Prima di chiedere la fotocamera: a che cosa serve, e che cosa non succede. */
@Composable
fun WelcomeScreen(
    /** Android ha detto di no, e forse non lascia più chiedere: allora si passa dalle sue impostazioni. */
    isDenied: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.bookColors
    SystemBars(colors.room.ground, colors.room.ground)
    Box(Modifier.fillMaxSize().background(colors.room.ground).windowInsetsPadding(WindowInsets.safeDrawing), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(104.dp).clip(MaterialTheme.shapes.extraLarge).background(colors.voice.beam), Alignment.Center) {
                // Il disegno dell'icona ha intorno un bordo largo, che Android taglia: qui si fa lo stesso.
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(156.dp))
            }
            Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, colors.room.ink, style = Far.huge.copy(fontSize = Far.huge.fontSize * 0.72f, lineHeight = Far.huge.lineHeight * 0.72f))
            Text(stringResource(R.string.welcome_what), color = colors.room.ink, style = Near.text)
            Text(stringResource(R.string.welcome_local), color = colors.room.note, style = Near.text)
            if (isDenied) Text(stringResource(R.string.welcome_denied), color = colors.room.ink, style = Near.text)
            WordButton(stringResource(R.string.welcome_allow), colors.voice.beam, colors.voice.onBeam, onAllow, Modifier.padding(top = 12.dp).fillMaxWidth())
            if (isDenied) WordButton(stringResource(R.string.welcome_settings), colors.room.window, colors.room.ink, onOpenSettings, Modifier.fillMaxWidth())
        }
    }
}
