package com.giuliohome.voltapagina.ui

import androidx.annotation.RawRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.giuliohome.voltapagina.R
import com.giuliohome.voltapagina.page.KnownLanguages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Un foglio che sale dal basso. [content] riceve come richiuderlo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val paper = MaterialTheme.bookColors.paper
    val state = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val isLight = paper.ground.luminance() > 0.5f
    ModalBottomSheet(
        onDismiss,
        // Sopra il foglio, dietro l'ora, resta il buio.
        Modifier.statusBarsPadding(),
        sheetState = state,
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
        containerColor = paper.ground,
        contentColor = paper.ink,
        dragHandle = { BottomSheetDefaults.DragHandle(color = paper.note) },
        properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = isLight),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp).semantics { heading() }, style = Far.title)
            content { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
        }
    }
}

// ── La lingua dei libri ─────────────────────────────────────────────────

@Composable
fun LanguageSheet(chosen: String?, onChoose: (String?) -> Unit, onDismiss: () -> Unit) = Sheet(stringResource(R.string.book_language), onDismiss) { close ->
    val locale = appLocale()
    Column(Modifier.selectableGroup()) {
        fun choose(language: String?) {
            onChoose(language)
            close()
        }
        ChoiceRow(stringResource(R.string.book_language_auto), chosen == null, { choose(null) })
        for ((name, code) in KnownLanguages.map { languageName(it, locale).asTitle(locale) to it }.sortedBy { it.first }) {
            ChoiceRow(name, chosen == code, { choose(code) })
        }
    }
    Text(stringResource(R.string.book_language_only), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = Near.text)
}

// ── La privacy ──────────────────────────────────────────────────────────

@Composable
fun PrivacySheet(onDismiss: () -> Unit) = Sheet(stringResource(R.string.privacy_title), onDismiss) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.privacy_camera), style = Near.text)
        Text(stringResource(R.string.privacy_local), style = Near.text)
        Text(stringResource(R.string.privacy_memory), style = Near.text)
    }
    Box(
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp).heightIn(min = Touch).clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button) { context.openLink(PRIVACY_POLICY) }.padding(horizontal = 12.dp),
        Alignment.CenterStart,
    ) { Text(stringResource(R.string.privacy_policy), style = Near.button, textDecoration = TextDecoration.Underline) }
}

// ── Com'è fatta ─────────────────────────────────────────────────────────

@Composable
fun AboutSheet(onDismiss: () -> Unit) = Sheet(stringResource(R.string.about), onDismiss) {
    val context = LocalContext.current
    LinkRow(stringResource(R.string.source_code), SOURCE_CODE.removePrefix("https://"), { context.openLink(SOURCE_CODE) }, icon = R.drawable.ic_open)
    for (part in Parts) License(part)
}

/** Una cosa che sta nell'app e che ha fatto qualcun altro. */
private class Part(val name: String, val license: String, @RawRes val text: Int)

private val Parts = listOf(
    Part("PaddleOCR (PP-OCRv6)", "Apache License 2.0", R.raw.license_apache),
    Part("ONNX Runtime", "MIT License", R.raw.license_onnxruntime),
    Part("AndroidX, CameraX, Jetpack Compose", "Apache License 2.0", R.raw.license_apache),
    Part("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache License 2.0", R.raw.license_apache),
    // Quello che ONNX Runtime e CameraX hanno dentro.
    Part("Dawn, Eigen, KleidiAI, libyuv, Protocol Buffers, RE2, XNNPACK…", "BSD, MIT, MPL 2.0, Apache 2.0", R.raw.license_inside),
    Part("Big Shoulders", "SIL Open Font License 1.1", R.raw.license_big_shoulders),
    Part("National Park", "SIL Open Font License 1.1", R.raw.license_national_park),
)

/** Toccandola si apre il testo della licenza. */
@Composable
private fun License(part: Part) {
    val resources = LocalResources.current
    var isOpen by remember { mutableStateOf(false) }
    LinkRow(part.name, part.license, { isOpen = !isOpen }, icon = R.drawable.ic_expand)
    AnimatedVisibility(isOpen) {
        val text by produceState("") {
            value = withContext(Dispatchers.IO) { resources.openRawResource(part.text).bufferedReader().use { it.readText() } }.rewrapped()
        }
        Text(text, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), MaterialTheme.bookColors.paper.note, style = Near.note)
    }
}

private const val SOURCE_CODE = "https://github.com/giuliohome/Voltapagina"
private const val PRIVACY_POLICY = "https://giuliohome.github.io/privacyVoltapagina"
