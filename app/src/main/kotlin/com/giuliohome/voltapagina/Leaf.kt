package com.giuliohome.voltapagina

import com.giuliohome.voltapagina.eye.Print
import com.giuliohome.voltapagina.page.Layout
import com.giuliohome.voltapagina.page.Page
import com.giuliohome.voltapagina.page.asSpoken
import com.giuliohome.voltapagina.speech.Narration
import com.giuliohome.voltapagina.speech.Phrase

/** Una pagina trovata dalla fotocamera, con quello che serve per farla sentire e per farla vedere. */
data class Leaf(
    val id: Int,
    val page: Page,
    val layout: Layout,
    val print: Print,
    val language: String,
    /** Di quanti quarti di giro, in senso orario, è girata rispetto allo schermo. */
    val turn: Int = 0,
)

/**
 * Le lettere di questa pagina che si sentono adesso. Mentre l'occhio legge, la voce e la pagina arrivano allo schermo per strade
 * diverse: la voce può essere già a una riga che qui ancora non c'è. Allora è null, per un istante.
 */
internal fun Leaf.sentenceIn(narration: Narration): IntRange? =
    narration.phrase?.takeIf { it.page == id && it.letters.last < page.text.length }?.letters

/** Come va detta la frase numero [index]. */
internal fun Leaf.phrase(index: Int): Phrase {
    val letters = page.sentences[index]
    val spoken = page.text.subSequence(letters).asSpoken()
    // Se la pagina finisce a metà di una frase la voce resta sospesa, e non scende come a un punto.
    val isUnfinished = page.isComplete && index == page.sentences.lastIndex && spoken.last().isLetterOrDigit()
    val after = page.text.drop(letters.last + 1).firstOrNull { it != ' ' }
    return Phrase(id, letters, if (isUnfinished) "$spoken," else spoken, language, endsParagraph = after == '\n')
}
