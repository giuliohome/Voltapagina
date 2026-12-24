package com.giuliohome.voltapagina.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.giuliohome.voltapagina.R

// ── Lo spazio ───────────────────────────────────────────────────────────

/** L'ultimo valore che c'era: serve a quello che sta uscendo, quando il suo contenuto non c'è già più. */
@Composable
fun <T : Any> rememberLast(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}

/** Solo i lati di questo spazio. Con il telefono di traverso lì ci sono la fotocamera e i tasti di Android. */
@Composable
fun PaddingValues.sides(): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(start = calculateStartPadding(direction), end = calculateEndPadding(direction))
}

/** Lo mette nel posto [place] dello schermo. */
fun Modifier.at(place: DpRect): Modifier = offset(place.left, place.top).size(place.width, place.height)

// ── Le parole ───────────────────────────────────────────────────────────

/** Parole grandi quanto lo spazio che c'è, scegliendo fra le misure [sizes]. */
@Composable
fun BigWords(words: String, color: Color, modifier: Modifier = Modifier, sizes: List<Dp> = HugeSizes) = BoxWithConstraints(modifier, Alignment.CenterStart) {
    val measurer = rememberTextMeasurer(sizes.size)
    val density = LocalDensity.current
    val layout = remember(words, constraints, density, sizes) {
        measurer.measureBig(words, Far.huge, sizes, constraints.maxWidth, constraints.maxHeight, density)
    }
    Spacer(
        Modifier
            .size(with(density) { layout.size.width.toDp() }, with(density) { layout.size.height.toDp() })
            .semantics {
                text = AnnotatedString(words)
                heading()
            }
            .drawBehind { drawText(layout, color) },
    )
}

private val HugeSizes = listOf(136.dp, 124.dp, 112.dp, 100.dp, 90.dp, 80.dp, 72.dp, 64.dp, 56.dp, 48.dp, 40.dp, 32.dp)

/**
 * Scrive [message] più grande che può nello spazio che c'è, senza spezzare le parole. Se così una riga resta mezza vuota,
 * si accontenta di una misura appena più piccola.
 */
private fun TextMeasurer.measureBig(message: String, style: TextStyle, sizes: List<Dp>, width: Int, height: Int, density: Density): TextLayoutResult {
    fun at(size: Dp): TextLayoutResult = with(density) {
        val scale = size.toSp().value / style.fontSize.value
        measure(AnnotatedString(message), style.copy(fontSize = size.toSp(), lineHeight = style.lineHeight * scale), constraints = Constraints(maxWidth = width))
    }
    // Rifare una misura già presa non costa niente: il misuratore le ricorda.
    val fitting = sizes.asSequence().map(::at).filter { it.size.height <= height && it.longestWord <= width }
    return fitting.firstOrNull { !it.hasHoles } ?: fitting.firstOrNull() ?: at(sizes.last())
}

private val TextLayoutResult.longestWord get() = multiParagraph.intrinsics.minIntrinsicWidth

/** Una riga quasi vuota, che non finisce lì perché finisce il discorso. */
private val TextLayoutResult.hasHoles: Boolean
    get() = (0..<lineCount - 1).any { line -> getLineRight(line) - getLineLeft(line) < size.width * 0.4f }

/** Un testo che deve stare su una riga: se non ci sta si stringe, invece di spezzarsi. */
@Composable
fun OneLine(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) = Text(
    text,
    modifier,
    color,
    autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.3f, maxFontSize = style.fontSize, stepSize = 1.sp),
    overflow = TextOverflow.Ellipsis,
    maxLines = 1,
    style = style,
)

// ── Quello che si tocca ─────────────────────────────────────────────────

/** Quello che si tocca non è mai più piccolo di così. */
val Touch = 48.dp

/** Un segno da toccare. [label] lo legge TalkBack. */
@Composable
fun IconTap(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Box(
        modifier
            .size(Touch)
            .clip(CircleShape)
            .clickable(null, ripple(color = tint), role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), label, Modifier.size(28.dp), tint)
    }
}

/** Un tasto con una parola, tondo ai lati. */
@Composable
fun WordButton(text: String, ground: Color, ink: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 64.dp)
            .clip(CircleShape)
            .background(ground)
            .clickable(null, ripple(color = ink), role = Role.Button, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 8.dp),
        Alignment.Center,
    ) {
        OneLine(text, Far.button, color = ink)
    }
}

// ── Le righe delle impostazioni ─────────────────────────────────────────

/** La riga in cima a una schermata, con la freccia per tornare. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = Touch).padding(start = 6.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTap(R.drawable.ic_back, stringResource(R.string.back), onBack)
        Text(title, Modifier.padding(start = 8.dp).semantics { heading() }, style = Near.title)
    }
}

@Composable
fun LinkRow(title: String, note: String?, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int = R.drawable.ic_chevron) =
    SettingRow(title, note, modifier.clickable(role = Role.Button, onClick = onClick)) { Icon(painterResource(icon), null, Modifier.size(24.dp)) }

@Composable
fun ChoiceRow(title: String, isChosen: Boolean, onChoose: () -> Unit, modifier: Modifier = Modifier) =
    SettingRow(title, null, modifier.selectable(isChosen, role = Role.RadioButton, onClick = onChoose)) {
        if (isChosen) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(24.dp))
    }

@Composable
fun SwitchRow(title: String, note: String?, isOn: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) =
    SettingRow(title, note, modifier.toggleable(isOn, role = Role.Switch, onValueChange = onChange)) {
        val paper = MaterialTheme.bookColors.paper
        Switch(
            isOn,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = paper.ground,
                checkedTrackColor = paper.ink,
                checkedBorderColor = paper.ink,
                uncheckedThumbColor = paper.ink,
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = paper.ink,
            ),
        )
    }

@Composable
private fun SettingRow(title: String, note: String?, modifier: Modifier, after: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 7.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Near.row)
            if (note != null) Text(note, color = MaterialTheme.bookColors.paper.note, style = Near.note)
        }
        after()
    }
}
