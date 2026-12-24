package com.giuliohome.voltapagina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.giuliohome.voltapagina.R
import com.giuliohome.voltapagina.data.Settings
import com.giuliohome.voltapagina.speech.Voice

/** Quello che si può fare dalle impostazioni. */
@Stable
class SettingsActions(
    val change: (Settings.() -> Settings) -> Unit,
    /** Fa sentire la voce in questa lingua. */
    val tryVoice: (language: String) -> Unit,
    val installVoice: () -> Unit,
    val chooseLanguage: () -> Unit,
    val openPrivacy: () -> Unit,
    val openAbout: () -> Unit,
)

/** In cima la voce, con il suo colore. Sotto, su carta, tutto il resto. */
@Composable
fun SettingsScreen(
    settings: Settings,
    voices: List<Voice>?,
    /** In che lingua sono i libri, per quanto se ne sa. */
    language: String,
    actions: SettingsActions,
    /** Lo spazio di Android intorno. Lo sfondo ci passa sotto, il resto no. */
    edges: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = Box(modifier.fillMaxSize()) {
    val colors = MaterialTheme.bookColors
    val top = edges.calculateTopPadding()
    Column(Modifier.fillMaxSize().background(colors.paper.ground).verticalScroll(rememberScrollState())) {
        CompositionLocalProvider(LocalContentColor provides colors.voice.ink) {
            Column(Modifier.background(colors.voice.ground).padding(edges.sides())) {
                TopBar(stringResource(R.string.settings), onBack, Modifier.padding(top = top + 8.dp, bottom = 4.dp))
                VoiceBlock(
                    settings.tone,
                    voices?.filter { it.language == language }?.map { it.name },
                    language,
                    onChange = { tone ->
                        actions.change { copy(tone = tone) }
                        actions.tryVoice(language)
                    },
                    onTry = { actions.tryVoice(language) },
                    onInstall = actions.installVoice,
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides colors.paper.ink) { Choices(settings, actions, Modifier.padding(edges.sides())) }
        Spacer(Modifier.height(edges.calculateBottomPadding() + 12.dp))
    }
    // Scorrendo, sotto l'ora non deve passare niente.
    Spacer(Modifier.fillMaxWidth().height(top).background(colors.voice.ground))
}

@Composable
private fun Choices(settings: Settings, actions: SettingsActions, modifier: Modifier) {
    val context = LocalContext.current
    val locale = appLocale()
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    Column(modifier.padding(top = 8.dp)) {
        LinkRow(
            stringResource(R.string.book_language),
            settings.language?.let { languageName(it, locale).asTitle(locale) } ?: stringResource(R.string.book_language_auto),
            actions.chooseLanguage,
        )
        SwitchRow(
            stringResource(R.string.big_text),
            stringResource(R.string.big_text_note),
            settings.showsText,
            onChange = { actions.change { copy(showsText = it) } },
        )
        SwitchRow(
            stringResource(R.string.notes),
            stringResource(R.string.notes_note),
            settings.readsNotes,
            onChange = { actions.change { copy(readsNotes = it) } },
        )
        SwitchRow(
            stringResource(R.string.hints),
            stringResource(R.string.hints_note),
            settings.givesHints,
            onChange = { actions.change { copy(givesHints = it) } },
        )
        LinkRow(stringResource(R.string.privacy), stringResource(R.string.privacy_note), actions.openPrivacy)
        LinkRow(stringResource(R.string.about), stringResource(R.string.about_note, version), actions.openAbout)
    }
}
