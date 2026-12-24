package com.giuliohome.voltapagina.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.giuliohome.voltapagina.R

/**
 * Il vermiglio è la voce: sta sotto la parola che si sente, nel segnalibro che scende, sul tasto che la ferma. Mentre l'app
 * cerca una pagina la stanza è buia, e di acceso c'è solo la finestra sul libro. Per questo non segue i colori di Android.
 *
 * Il colore non è mai l'unico segnale: che cosa fare lo dice sempre anche una parola. I contrasti sono verificati nei due temi.
 */
@Immutable
data class BookColors(
    val room: RoomColors,
    val paper: PaperColors,
    val voice: VoiceColors,
)

/** Mentre cerca una pagina. */
@Immutable
data class RoomColors(
    val ground: Color,
    val ink: Color,
    val note: Color,
    /** Il posto della finestra quando la fotocamera è spenta. */
    val window: Color,
)

/** La pagina ristampata, e il foglio delle impostazioni. */
@Immutable
data class PaperColors(
    val ground: Color,
    val ink: Color,
    val note: Color,
)

/** Tutto quello che parla. */
@Immutable
data class VoiceColors(
    val beam: Color,
    val onBeam: Color,
    /** Il blocco della voce, nelle impostazioni. */
    val ground: Color,
    val ink: Color,
    val note: Color,
    /** Quello scelto, su questo sfondo. */
    val chosen: Color,
    val onChosen: Color,
    /** La parte vuota delle barre. */
    val track: Color,
)

private val Bark = Color(0xFF2B1D14)
private val Cream = Color(0xFFFBF3E4)
private val Milk = Color(0xFFFFF8EC)
private val Vermilion = Color(0xFFCF3520)
private val Coral = Color(0xFFFF6F52)

private val LightColors = BookColors(
    room = RoomColors(ground = Bark, ink = Color(0xFFFBEFD9), note = Color(0xFFC7AC94), window = Color(0xFF3B2A1F)),
    paper = PaperColors(ground = Cream, ink = Bark, note = Color(0xFF6B4E3D)),
    voice = VoiceColors(
        beam = Vermilion, onBeam = Milk,
        ground = Vermilion, ink = Milk, note = Milk, chosen = Milk, onChosen = Color(0xFF8E1F10), track = Color(0xFFAF2714),
    ),
)

private val DarkColors = BookColors(
    room = RoomColors(ground = Color(0xFF0D0906), ink = Color(0xFFF0E2CC), note = Color(0xFFA98F7A), window = Color(0xFF1E1610)),
    paper = PaperColors(ground = Color(0xFF17110D), ink = Color(0xFFF0E2CC), note = Color(0xFFBFA58E)),
    voice = VoiceColors(
        beam = Coral, onBeam = Color(0xFF2B0D05),
        ground = Color(0xFF4A150B), ink = Color(0xFFFFD9CC), note = Color(0xFFFFD9CC), chosen = Coral, onChosen = Color(0xFF2B0D05), track = Color(0xFF6E2415),
    ),
)

// Lo sfondo della stanza è anche in res/values*/colors.xml: è il colore della finestra prima di Compose.

// ── I caratteri ─────────────────────────────────────────────────────────

private val BigShoulders = FontFamily(
    Font(R.font.big_shoulders_regular, FontWeight.Normal),
    Font(R.font.big_shoulders_bold, FontWeight.Bold),
)

private val NationalPark = FontFamily(
    Font(R.font.national_park_regular, FontWeight.Normal),
    Font(R.font.national_park_bold, FontWeight.Bold),
)

/** Quello che si legge da lontano, con il telefono sopra il libro. È stretto, così può essere grande. */
object Far {
    val title = style(40, 44)
    val button = style(34, 40)
    val voice = style(32, 44)

    /** Le parole più grandi: la loro misura la decide lo spazio, non le impostazioni del testo. */
    val huge = style(100, 96)

    private fun style(size: Int, line: Int) = TextStyle(
        fontFamily = BigShoulders,
        fontWeight = FontWeight.Bold,
        fontSize = size.sp,
        lineHeight = line.sp,
        lineHeightStyle = EvenLines,
        lineBreak = LineBreak.Heading,
    )
}

/** Quello che si legge con il telefono in mano. */
object Near {
    val title = style(22, 28, FontWeight.Bold)
    val row = style(20, 26, FontWeight.Bold)
    val text = style(20, 28, FontWeight.Normal)
    val button = style(18, 22, FontWeight.Bold)
    val note = style(17, 23, FontWeight.Normal)

    /** Il testo del libro in grande, per chi non riesce a leggere la pagina. */
    val book = style(34, 48, FontWeight.Bold).copy(lineBreak = LineBreak.Paragraph)

    private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
        fontFamily = NationalPark,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        lineHeightStyle = EvenLines,
    )
}

/** Anche la prima e l'ultima riga sono alte come le altre: la luce sotto la parola deve cadere sempre allo stesso punto. */
private val EvenLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private val BookShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val LocalBookColors = staticCompositionLocalOf { LightColors }

val MaterialTheme.bookColors: BookColors
    @Composable
    @ReadOnlyComposable
    get() = LocalBookColors.current

@Composable
fun VoltapaginaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(LocalBookColors provides colors) {
        MaterialTheme(
            // Material scrive da sé una cosa sola: il nome della maniglia di un foglio, quando la si tiene premuta.
            colorScheme = lightColorScheme(inverseSurface = colors.paper.ink, inverseOnSurface = colors.paper.ground),
            motionScheme = MotionScheme.expressive(),
            shapes = BookShapes,
            typography = Typography(bodySmall = Near.note),
            content = content,
        )
    }
}
