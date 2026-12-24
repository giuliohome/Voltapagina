package com.giuliohome.voltapagina.ui

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

// ── Velocità e tono ─────────────────────────────────────────────────────
// La barra va dalla metà al doppio, e «Normale» sta in mezzo: a orecchio la distanza è la stessa dalle due parti.

internal fun barOf(ratio: Float): Float = log2(ratio)

/** A passi di un ventesimo. Vicino al centro il valore ci cade dentro, così si ritrova senza guardare. */
internal fun ratioAt(bar: Float): Float = if (abs(bar) < 0.06f) 1f else (2f.pow(bar) * 20).roundToInt() / 20f

// ── Testi ───────────────────────────────────────────────────────────────

/** Il nome della lingua [code], detto in [locale]. */
internal fun languageName(code: String, locale: Locale): String = Locale.forLanguageTag(code).getDisplayLanguage(locale)

/** Con la maiuscola: in un elenco sta da solo. */
internal fun String.asTitle(locale: Locale): String = replaceFirstChar { it.titlecase(locale) }

/** Un testo andato a capo per uno schermo largo: ogni paragrafo torna una riga sola, che va a capo dove serve qui. */
internal fun String.rewrapped(): String =
    split(BLANK_LINES).joinToString("\n\n") { paragraph -> paragraph.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") }.trim()

private val BLANK_LINES = Regex("""\n\s*\n""")
